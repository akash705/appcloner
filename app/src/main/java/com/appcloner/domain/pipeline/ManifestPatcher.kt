package com.appcloner.domain.pipeline

import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ManifestPatcher @Inject constructor() {

    companion object {
        private const val TAG = "ManifestPatcher"
        private const val RES_XML_TYPE: Short = 0x0003
        private const val RES_STRING_POOL_TYPE: Short = 0x0001
        private const val UTF8_FLAG = 1 shl 8

        // AXML chunk types
        private const val RES_XML_START_ELEMENT_TYPE: Short = 0x0102

        // Res_value data types
        private const val TYPE_REFERENCE: Byte = 0x01
        private const val TYPE_STRING: Byte = 0x03
    }

    fun patchAllApks(
        workDir: File,
        originalPackage: String,
        newPackage: String,
        customLabel: String? = null
    ): List<File> {
        val result = mutableListOf<File>()

        val baseApk = File(workDir, "base.apk")
        if (baseApk.exists()) {
            // Only apply custom label to the base APK
            val patched = patchApk(baseApk, workDir, "patched_base.apk", originalPackage, newPackage, customLabel)
            result.add(patched)
        }

        val splitFiles = workDir.listFiles { f -> f.name.startsWith("split_") && f.name.endsWith(".apk") }
            ?.sorted() ?: emptyList()

        for (splitFile in splitFiles) {
            val patchedName = "patched_${splitFile.name}"
            // Splits don't need label change
            val patched = patchApk(splitFile, workDir, patchedName, originalPackage, newPackage, null)
            result.add(patched)
        }

        Log.d(TAG, "Patched ${result.size} APK(s): ${result.map { it.name }}")
        return result
    }

    private fun patchApk(
        sourceApk: File,
        workDir: File,
        outputName: String,
        originalPackage: String,
        newPackage: String,
        customLabel: String?
    ): File {
        val patchedApk = File(workDir, outputName)

        ZipFile(sourceApk).use { zipIn ->
            ZipOutputStream(FileOutputStream(patchedApk)).use { zipOut ->
                for (entry in zipIn.entries()) {
                    val name = entry.name

                    if (name.startsWith("META-INF/") &&
                        (name.endsWith(".SF") || name.endsWith(".RSA") ||
                            name.endsWith(".DSA") || name.endsWith(".MF"))
                    ) continue

                    if (name == "AndroidManifest.xml") {
                        val newEntry = ZipEntry(name).apply {
                            method = ZipEntry.DEFLATED
                        }
                        zipOut.putNextEntry(newEntry)
                        val data = zipIn.getInputStream(entry).use { it.readBytes() }
                        val patched = patchBinaryManifest(data, originalPackage, newPackage, customLabel)
                        zipOut.write(patched)
                    } else {
                        val newEntry = ZipEntry(entry).apply {
                            compressedSize = -1
                        }
                        zipOut.putNextEntry(newEntry)
                        zipIn.getInputStream(entry).use { input ->
                            val buffer = ByteArray(65536)
                            var bytesRead: Int
                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                zipOut.write(buffer, 0, bytesRead)
                            }
                        }
                    }

                    zipOut.closeEntry()
                }
            }
        }

        return patchedApk
    }

    private fun patchBinaryManifest(
        data: ByteArray,
        originalPackage: String,
        newPackage: String,
        customLabel: String?
    ): ByteArray {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)

        val fileType = buf.getShort(0)
        val fileHeaderSize = buf.getShort(2).toInt() and 0xFFFF

        if (fileType != RES_XML_TYPE) {
            Log.w(TAG, "Not a valid AXML file, returning as-is")
            return data
        }

        val spOffset = fileHeaderSize
        val spType = buf.getShort(spOffset)

        if (spType != RES_STRING_POOL_TYPE) {
            Log.w(TAG, "No string pool at expected offset, returning as-is")
            return data
        }

        val spHeaderSize = buf.getShort(spOffset + 2).toInt() and 0xFFFF
        val spChunkSize = buf.getInt(spOffset + 4)
        val stringCount = buf.getInt(spOffset + 8)
        val styleCount = buf.getInt(spOffset + 12)
        val flags = buf.getInt(spOffset + 16)
        val stringsStart = buf.getInt(spOffset + 20)
        val stylesStart = buf.getInt(spOffset + 24)
        val isUtf8 = (flags and UTF8_FLAG) != 0

        val offsetsStart = spOffset + spHeaderSize
        val stringOffsets = IntArray(stringCount)
        for (i in 0 until stringCount) {
            stringOffsets[i] = buf.getInt(offsetsStart + i * 4)
        }

        val stringDataStart = spOffset + stringsStart

        val strings = mutableListOf<String>()
        val rawStringEntries = mutableListOf<ByteArray>()

        for (i in 0 until stringCount) {
            val strOffset = stringDataStart + stringOffsets[i]
            try {
                if (isUtf8) {
                    val result = readUtf8String(data, strOffset)
                    strings.add(result.first)
                    rawStringEntries.add(result.second)
                } else {
                    val result = readUtf16String(data, strOffset)
                    strings.add(result.first)
                    rawStringEntries.add(result.second)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse string at index $i: ${e.message}")
                strings.add("")
                val entrySize = if (i + 1 < stringCount) stringOffsets[i + 1] - stringOffsets[i]
                else (spOffset + (if (stylesStart > 0) stylesStart else spChunkSize)) - strOffset
                rawStringEntries.add(data.copyOfRange(strOffset, strOffset + entrySize.coerceAtLeast(1)))
            }
        }

        // Replace package name strings
        var changed = false
        for (i in 0 until stringCount) {
            val s = strings[i]
            if (s == originalPackage || s.startsWith("$originalPackage.")) {
                val newStr = s.replaceFirst(originalPackage, newPackage)
                Log.d(TAG, "  Replacing string[$i]: '$s' -> '$newStr'")
                strings[i] = newStr
                rawStringEntries[i] = if (isUtf8) encodeUtf8Entry(newStr) else encodeUtf16Entry(newStr)
                changed = true
            }
        }

        // Add custom label to string pool if provided
        var customLabelIndex = -1
        if (customLabel != null) {
            customLabelIndex = strings.size
            strings.add(customLabel)
            rawStringEntries.add(if (isUtf8) encodeUtf8Entry(customLabel) else encodeUtf16Entry(customLabel))
            changed = true
            Log.d(TAG, "  Added custom label '$customLabel' at string pool index $customLabelIndex")
        }

        if (!changed) {
            Log.d(TAG, "No strings matched '$originalPackage', manifest unchanged")
            return data
        }

        // Find string pool indices for "label" and "application"
        val labelStringIndex = strings.indexOfFirst { it == "label" }
        val applicationStringIndex = strings.indexOfFirst { it == "application" }

        // Rebuild string pool
        val newStringCount = strings.size
        val newStringData = ByteArrayOutputStream()
        val newOffsets = IntArray(newStringCount)
        for (i in 0 until newStringCount) {
            newOffsets[i] = newStringData.size()
            newStringData.write(rawStringEntries[i])
        }

        while (newStringData.size() % 4 != 0) {
            newStringData.write(0)
        }

        val newStringBytes = newStringData.toByteArray()

        // Handle styles
        val styleOffsetsStart = offsetsStart + stringCount * 4
        val styleData: ByteArray
        val styleOffsetArray: IntArray

        if (styleCount > 0 && stylesStart > 0) {
            styleOffsetArray = IntArray(styleCount)
            for (i in 0 until styleCount) {
                styleOffsetArray[i] = buf.getInt(styleOffsetsStart + i * 4)
            }
            val styleDataStart = spOffset + stylesStart
            val styleDataEnd = spOffset + spChunkSize
            styleData = data.copyOfRange(styleDataStart, styleDataEnd)
        } else {
            styleOffsetArray = IntArray(0)
            styleData = ByteArray(0)
        }

        val offsetsSize = (newStringCount + styleCount) * 4
        val newStringsStart = spHeaderSize + offsetsSize
        val newStylesStart = if (styleCount > 0) newStringsStart + newStringBytes.size else 0
        val newSpChunkSize = newStringsStart + newStringBytes.size + styleData.size

        val spBuf = ByteBuffer.allocate(newSpChunkSize).order(ByteOrder.LITTLE_ENDIAN)
        spBuf.putShort(RES_STRING_POOL_TYPE)
        spBuf.putShort(spHeaderSize.toShort())
        spBuf.putInt(newSpChunkSize)
        spBuf.putInt(newStringCount)
        spBuf.putInt(styleCount)
        spBuf.putInt(flags)
        spBuf.putInt(newStringsStart)
        spBuf.putInt(newStylesStart)

        for (offset in newOffsets) spBuf.putInt(offset)
        for (offset in styleOffsetArray) spBuf.putInt(offset)
        spBuf.put(newStringBytes)
        if (styleData.isNotEmpty()) spBuf.put(styleData)

        val newSpBytes = spBuf.array()

        // Get rest of chunks (everything after string pool)
        val restStart = spOffset + spChunkSize
        val restData = data.copyOfRange(restStart, data.size).copyOf() // mutable copy

        // If custom label provided, patch the <application> element's android:label attribute
        if (customLabel != null && customLabelIndex >= 0 &&
            labelStringIndex >= 0 && applicationStringIndex >= 0
        ) {
            patchLabelAttribute(restData, applicationStringIndex, labelStringIndex, customLabelIndex)
        }

        val newFileSize = fileHeaderSize + newSpBytes.size + restData.size

        val result = ByteBuffer.allocate(newFileSize).order(ByteOrder.LITTLE_ENDIAN)
        result.putShort(fileType)
        result.putShort(fileHeaderSize.toShort())
        result.putInt(newFileSize)
        result.put(newSpBytes)
        result.put(restData)

        Log.d(TAG, "Manifest patched: ${data.size} -> ${newFileSize} bytes")
        return result.array()
    }

    /**
     * Scans the chunk data after the string pool to find the <application> element's
     * android:label attribute and changes it from a resource reference to a literal string.
     *
     * AXML element start chunk (type 0x0102) structure:
     * - chunk header: type(2) + headerSize(2) + size(4) = 8 bytes
     * - lineNumber(4) + comment(4) = 8 bytes
     * - ns(4) + name(4) = 8 bytes (element namespace + name)
     * - attrStart(2) + attrSize(2) + attrCount(2) + idIdx(2) + classIdx(2) + styleIdx(2) = 12 bytes
     * - Then attrCount attributes, each 20 bytes:
     *   ns(4) + name(4) + rawValue(4) + typedValue.size(2) + res0(1) + dataType(1) + data(4)
     */
    private fun patchLabelAttribute(
        restData: ByteArray,
        applicationNameIndex: Int,
        labelNameIndex: Int,
        customLabelPoolIndex: Int
    ) {
        val buf = ByteBuffer.wrap(restData).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 0

        while (pos < restData.size - 8) {
            val chunkType = buf.getShort(pos)
            val chunkHeaderSize = buf.getShort(pos + 2).toInt() and 0xFFFF
            val chunkSize = buf.getInt(pos + 4)

            if (chunkSize <= 0 || chunkSize > restData.size - pos) break

            if (chunkType == RES_XML_START_ELEMENT_TYPE) {
                // Parse element start
                // Element name is at offset 20 from chunk start (after header(8) + lineNum(4) + comment(4) + ns(4))
                val elementNameIdx = buf.getInt(pos + 20)

                if (elementNameIdx == applicationNameIndex) {
                    Log.d(TAG, "  Found <application> element at offset $pos")

                    // Attributes start at offset 28 from chunk start
                    val attrStart = buf.getShort(pos + 24).toInt() and 0xFFFF
                    val attrSize = buf.getShort(pos + 26).toInt() and 0xFFFF
                    val attrCount = buf.getShort(pos + 28).toInt() and 0xFFFF

                    // Attributes begin at: chunkStart + chunkHeaderSize + attrStart
                    // But typically chunkHeaderSize = 36 and attrStart = 0, so attrs at pos + 36
                    val attrsOffset = pos + chunkHeaderSize + attrStart

                    for (i in 0 until attrCount) {
                        val attrOffset = attrsOffset + i * attrSize
                        // Each attribute: ns(4) + name(4) + rawValue(4) + size(2) + res0(1) + type(1) + data(4)
                        val attrNameIdx = buf.getInt(attrOffset + 4)

                        if (attrNameIdx == labelNameIndex) {
                            val oldType = restData[attrOffset + 15] // dataType byte
                            Log.d(TAG, "  Found android:label attribute at offset $attrOffset, type=$oldType")

                            // Change rawValue to point to our custom label string
                            buf.putInt(attrOffset + 8, customLabelPoolIndex)

                            // Change typedValue.dataType from REFERENCE(1) to STRING(3)
                            restData[attrOffset + 15] = TYPE_STRING

                            // Change typedValue.data to the string pool index
                            buf.putInt(attrOffset + 16, customLabelPoolIndex)

                            Log.d(TAG, "  Changed label attribute to string pool index $customLabelPoolIndex")
                            return
                        }
                    }
                }
            }

            pos += chunkSize
        }

        Log.w(TAG, "  Could not find <application> android:label attribute to patch")
    }

    private fun readUtf8String(data: ByteArray, offset: Int): Pair<String, ByteArray> {
        var pos = offset
        var charLen = data[pos].toInt() and 0xFF
        pos++
        if (charLen and 0x80 != 0) {
            charLen = ((charLen and 0x7F) shl 8) or (data[pos].toInt() and 0xFF)
            pos++
        }
        var byteLen = data[pos].toInt() and 0xFF
        pos++
        if (byteLen and 0x80 != 0) {
            byteLen = ((byteLen and 0x7F) shl 8) or (data[pos].toInt() and 0xFF)
            pos++
        }
        val str = String(data, pos, byteLen, Charsets.UTF_8)
        val entryEnd = pos + byteLen + 1
        return Pair(str, data.copyOfRange(offset, entryEnd))
    }

    private fun readUtf16String(data: ByteArray, offset: Int): Pair<String, ByteArray> {
        var pos = offset
        var charLen = (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8)
        pos += 2
        if (charLen and 0x8000 != 0) {
            charLen = ((charLen and 0x7FFF) shl 16) or
                ((data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8))
            pos += 2
        }
        val byteLen = charLen * 2
        val str = String(data, pos, byteLen, Charsets.UTF_16LE)
        val entryEnd = pos + byteLen + 2
        return Pair(str, data.copyOfRange(offset, entryEnd))
    }

    private fun encodeUtf8Entry(str: String): ByteArray {
        val utf8Bytes = str.toByteArray(Charsets.UTF_8)
        val charLen = str.length
        val byteLen = utf8Bytes.size
        val out = ByteArrayOutputStream()
        if (charLen > 0x7F) {
            out.write((charLen shr 8) or 0x80)
            out.write(charLen and 0xFF)
        } else {
            out.write(charLen)
        }
        if (byteLen > 0x7F) {
            out.write((byteLen shr 8) or 0x80)
            out.write(byteLen and 0xFF)
        } else {
            out.write(byteLen)
        }
        out.write(utf8Bytes)
        out.write(0)
        return out.toByteArray()
    }

    private fun encodeUtf16Entry(str: String): ByteArray {
        val utf16Bytes = str.toByteArray(Charsets.UTF_16LE)
        val charLen = str.length
        val out = ByteArrayOutputStream()
        if (charLen > 0x7FFF) {
            val high = (charLen shr 16) or 0x8000
            out.write(high and 0xFF)
            out.write((high shr 8) and 0xFF)
            out.write(charLen and 0xFF)
            out.write((charLen shr 8) and 0xFF)
        } else {
            out.write(charLen and 0xFF)
            out.write((charLen shr 8) and 0xFF)
        }
        out.write(utf16Bytes)
        out.write(0)
        out.write(0)
        return out.toByteArray()
    }
}
