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

/**
 * Patches the package name in APK binary AndroidManifest.xml files.
 * Handles both base APKs and split APKs.
 */
@Singleton
class ManifestPatcher @Inject constructor() {

    companion object {
        private const val TAG = "ManifestPatcher"
        private const val RES_XML_TYPE: Short = 0x0003
        private const val RES_STRING_POOL_TYPE: Short = 0x0001
        private const val UTF8_FLAG = 1 shl 8
    }

    /**
     * Patches the base APK and all split APKs in the work directory.
     * Returns a list of all patched APK files (base first, then splits).
     */
    fun patchAllApks(workDir: File, originalPackage: String, newPackage: String): List<File> {
        val result = mutableListOf<File>()

        // Patch base APK
        val baseApk = File(workDir, "base.apk")
        if (baseApk.exists()) {
            val patched = patchApk(baseApk, workDir, "patched_base.apk", originalPackage, newPackage)
            result.add(patched)
        }

        // Patch split APKs
        val splitFiles = workDir.listFiles { f -> f.name.startsWith("split_") && f.name.endsWith(".apk") }
            ?.sorted() ?: emptyList()

        for (splitFile in splitFiles) {
            val patchedName = "patched_${splitFile.name}"
            val patched = patchApk(splitFile, workDir, patchedName, originalPackage, newPackage)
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
        newPackage: String
    ): File {
        val patchedApk = File(workDir, outputName)

        ZipFile(sourceApk).use { zipIn ->
            ZipOutputStream(FileOutputStream(patchedApk)).use { zipOut ->
                for (entry in zipIn.entries()) {
                    val name = entry.name

                    // Skip old signatures
                    if (name.startsWith("META-INF/") &&
                        (name.endsWith(".SF") || name.endsWith(".RSA") ||
                            name.endsWith(".DSA") || name.endsWith(".MF"))
                    ) continue

                    if (name == "AndroidManifest.xml") {
                        // Manifest is small (~1-5KB), safe to read into memory and patch
                        val newEntry = ZipEntry(name).apply {
                            method = ZipEntry.DEFLATED
                        }
                        zipOut.putNextEntry(newEntry)
                        val data = zipIn.getInputStream(entry).use { it.readBytes() }
                        val patched = patchBinaryManifest(data, originalPackage, newPackage)
                        zipOut.write(patched)
                    } else {
                        // Preserve original compression method — native .so files MUST stay STORED
                        val newEntry = ZipEntry(entry).apply {
                            // ZipEntry copy constructor preserves method, crc, sizes
                            compressedSize = -1 // reset so ZipOutputStream recalculates if needed
                        }
                        zipOut.putNextEntry(newEntry)
                        // Stream without loading into memory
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
        newPackage: String
    ): ByteArray {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)

        // --- File header ---
        val fileType = buf.getShort(0)
        val fileHeaderSize = buf.getShort(2).toInt() and 0xFFFF

        if (fileType != RES_XML_TYPE) {
            Log.w(TAG, "Not a valid AXML file (type=${fileType}), returning as-is")
            return data
        }

        // --- String pool chunk ---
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

        // Read string offsets
        val offsetsStart = spOffset + spHeaderSize
        val stringOffsets = IntArray(stringCount)
        for (i in 0 until stringCount) {
            stringOffsets[i] = buf.getInt(offsetsStart + i * 4)
        }

        // Absolute start of string data
        val stringDataStart = spOffset + stringsStart

        // Read all strings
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
                // If we can't parse a string, keep the raw bytes
                Log.w(TAG, "Failed to parse string at index $i: ${e.message}")
                strings.add("")
                // Estimate entry size from next offset
                val nextOffset = if (i + 1 < stringCount) stringOffsets[i + 1]
                    else (spOffset + spChunkSize - stringDataStart - stringOffsets[i])
                val entrySize = if (i + 1 < stringCount) stringOffsets[i + 1] - stringOffsets[i]
                    else (spOffset + (if (stylesStart > 0) stylesStart else spChunkSize)) - strOffset
                rawStringEntries.add(data.copyOfRange(strOffset, strOffset + entrySize.coerceAtLeast(1)))
            }
        }

        // Replace matching strings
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

        if (!changed) {
            Log.d(TAG, "No strings matched '$originalPackage', manifest unchanged")
            return data
        }

        // Rebuild string pool data
        val newStringData = ByteArrayOutputStream()
        val newOffsets = IntArray(stringCount)
        for (i in 0 until stringCount) {
            newOffsets[i] = newStringData.size()
            newStringData.write(rawStringEntries[i])
        }

        // Align to 4 bytes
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

        // New chunk sizes
        val offsetsSize = (stringCount + styleCount) * 4
        val newStringsStart = spHeaderSize + offsetsSize
        val newStylesStart = if (styleCount > 0) newStringsStart + newStringBytes.size else 0
        val newSpChunkSize = newStringsStart + newStringBytes.size + styleData.size

        // Build new string pool
        val spBuf = ByteBuffer.allocate(newSpChunkSize).order(ByteOrder.LITTLE_ENDIAN)
        spBuf.putShort(RES_STRING_POOL_TYPE)
        spBuf.putShort(spHeaderSize.toShort())
        spBuf.putInt(newSpChunkSize)
        spBuf.putInt(stringCount)
        spBuf.putInt(styleCount)
        spBuf.putInt(flags)
        spBuf.putInt(newStringsStart)
        spBuf.putInt(newStylesStart)

        for (offset in newOffsets) spBuf.putInt(offset)
        for (offset in styleOffsetArray) spBuf.putInt(offset)
        spBuf.put(newStringBytes)
        if (styleData.isNotEmpty()) spBuf.put(styleData)

        val newSpBytes = spBuf.array()

        // Reassemble: file header + new string pool + remaining chunks
        val restStart = spOffset + spChunkSize
        val restData = data.copyOfRange(restStart, data.size)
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
