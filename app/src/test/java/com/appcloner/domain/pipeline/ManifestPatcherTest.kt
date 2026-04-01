package com.appcloner.domain.pipeline

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ManifestPatcherTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var patcher: ManifestPatcher

    @Before
    fun setup() {
        patcher = ManifestPatcher()
    }

    @Test
    fun `patchApk replaces UTF-8 package name in manifest`() {
        val workDir = tempFolder.newFolder("work")
        val originalPackage = "com.original.testapp"
        val newPackage = "com.cloned.myapp"

        // Create a fake APK (zip) with a manifest containing the package name
        createFakeApk(workDir, originalPackage)

        val result = patcher.patchApk(workDir, originalPackage, newPackage)

        assertTrue("Patched APK should exist", result.exists())
        assertTrue("Patched APK should be non-empty", result.length() > 0)

        // Read the manifest from the patched APK and verify replacement
        val patchedManifest = readManifestFromApk(result)
        val manifestStr = String(patchedManifest, Charsets.UTF_8)

        assertTrue(
            "Patched manifest should contain new package name",
            manifestStr.contains(newPackage)
        )
        assertTrue(
            "Patched manifest should NOT contain original package name",
            !manifestStr.contains(originalPackage)
        )
    }

    @Test
    fun `patchApk replaces UTF-16LE package name in manifest`() {
        val workDir = tempFolder.newFolder("work")
        val originalPackage = "com.example.app"
        val newPackage = "com.example.app.clone1"

        // Create a fake APK with UTF-16LE encoded package name in manifest
        createFakeApkWithUtf16Manifest(workDir, originalPackage)

        val result = patcher.patchApk(workDir, originalPackage, newPackage)

        assertTrue("Patched APK should exist", result.exists())

        val patchedManifest = readManifestFromApk(result)

        // Check UTF-16LE encoded new package exists
        val newPackageUtf16 = newPackage.toByteArray(Charsets.UTF_16LE)
        assertTrue(
            "Patched manifest should contain new package in UTF-16LE",
            containsBytes(patchedManifest, newPackageUtf16)
        )
    }

    @Test
    fun `patchApk strips META-INF signature files`() {
        val workDir = tempFolder.newFolder("work")
        val originalPackage = "com.example.signed"
        val newPackage = "com.example.signed.clone1"

        createFakeApkWithSignatures(workDir, originalPackage)

        val result = patcher.patchApk(workDir, originalPackage, newPackage)

        // Verify signature files were removed
        ZipFile(result).use { zip ->
            val entries = zip.entries().toList().map { it.name }
            assertTrue("Should not contain .SF file", entries.none { it.endsWith(".SF") })
            assertTrue("Should not contain .RSA file", entries.none { it.endsWith(".RSA") })
            assertTrue("Should not contain .MF file", entries.none { it.endsWith(".MF") })
            // Non-signature files should still be present
            assertTrue("Should contain AndroidManifest.xml", entries.contains("AndroidManifest.xml"))
            assertTrue("Should contain classes.dex", entries.contains("classes.dex"))
        }
    }

    @Test
    fun `patchApk preserves non-manifest entries unchanged`() {
        val workDir = tempFolder.newFolder("work")
        val originalPackage = "com.example.preserve"
        val newPackage = "com.example.preserve.clone1"

        val dexContent = byteArrayOf(0x64, 0x65, 0x78, 0x0a) // "dex\n"
        createFakeApk(workDir, originalPackage, extraEntries = mapOf("classes.dex" to dexContent))

        val result = patcher.patchApk(workDir, originalPackage, newPackage)

        ZipFile(result).use { zip ->
            val dexEntry = zip.getEntry("classes.dex")
            val patchedDex = zip.getInputStream(dexEntry).readBytes()
            assertArrayEquals("classes.dex should be unchanged", dexContent, patchedDex)
        }
    }

    @Test
    fun `patchApk handles shorter replacement package name`() {
        val workDir = tempFolder.newFolder("work")
        val originalPackage = "com.example.longpackagename"
        val newPackage = "com.ex.short.clone1"

        createFakeApk(workDir, originalPackage)

        val result = patcher.patchApk(workDir, originalPackage, newPackage)

        assertTrue("Patched APK should exist", result.exists())

        val patchedManifest = readManifestFromApk(result)
        val manifestStr = String(patchedManifest, Charsets.UTF_8)

        assertTrue("Should contain new package", manifestStr.contains(newPackage))
        assertTrue("Should not contain original package", !manifestStr.contains(originalPackage))
    }

    @Test
    fun `patchApk handles multiple occurrences of package name`() {
        val workDir = tempFolder.newFolder("work")
        val originalPackage = "com.original.multi"
        val newPackage = "com.cloned.replaced"

        // Manifest with package name appearing multiple times (e.g., in authorities)
        val manifestContent = """
            package="$originalPackage"
            authorities="$originalPackage.provider"
            name="$originalPackage.MainActivity"
        """.trimIndent().toByteArray(Charsets.UTF_8)

        createFakeApk(workDir, originalPackage, manifestContent = manifestContent)

        val result = patcher.patchApk(workDir, originalPackage, newPackage)

        val patchedManifest = readManifestFromApk(result)
        val manifestStr = String(patchedManifest, Charsets.UTF_8)

        // Count occurrences — all should be replaced
        val originalCount = Regex(Regex.escape(originalPackage)).findAll(manifestStr).count()
        val newCount = Regex(Regex.escape(newPackage)).findAll(manifestStr).count()

        assertEquals("Original package name should appear 0 times", 0, originalCount)
        assertEquals("New package name should appear 3 times", 3, newCount)
    }

    // --- Helper methods ---

    private fun createFakeApk(
        workDir: File,
        packageName: String,
        manifestContent: ByteArray? = null,
        extraEntries: Map<String, ByteArray> = emptyMap()
    ) {
        val apkFile = File(workDir, "base.apk")
        val manifest = manifestContent
            ?: """package="$packageName" label="TestApp"""".toByteArray(Charsets.UTF_8)

        ZipOutputStream(FileOutputStream(apkFile)).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(manifest)
            zip.closeEntry()

            if ("classes.dex" !in extraEntries) {
                zip.putNextEntry(ZipEntry("classes.dex"))
                zip.write(byteArrayOf(0x64, 0x65, 0x78))
                zip.closeEntry()
            }

            for ((name, content) in extraEntries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
    }

    private fun createFakeApkWithUtf16Manifest(workDir: File, packageName: String) {
        val apkFile = File(workDir, "base.apk")
        // Simulate binary XML with UTF-16LE encoded package name
        val prefix = "AXML_HEADER".toByteArray(Charsets.UTF_8)
        val packageUtf16 = packageName.toByteArray(Charsets.UTF_16LE)
        val suffix = "END_MANIFEST".toByteArray(Charsets.UTF_8)

        val manifest = prefix + packageUtf16 + suffix

        ZipOutputStream(FileOutputStream(apkFile)).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(manifest)
            zip.closeEntry()
        }
    }

    private fun createFakeApkWithSignatures(workDir: File, packageName: String) {
        val apkFile = File(workDir, "base.apk")
        ZipOutputStream(FileOutputStream(apkFile)).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write("""package="$packageName"""".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(byteArrayOf(0x64, 0x65, 0x78))
            zip.closeEntry()

            // Add signature files that should be stripped
            zip.putNextEntry(ZipEntry("META-INF/CERT.SF"))
            zip.write("signature".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("META-INF/CERT.RSA"))
            zip.write("cert".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
            zip.write("manifest".toByteArray())
            zip.closeEntry()
        }
    }

    private fun readManifestFromApk(apkFile: File): ByteArray {
        ZipFile(apkFile).use { zip ->
            val entry = zip.getEntry("AndroidManifest.xml")
            return zip.getInputStream(entry).readBytes()
        }
    }

    private fun containsBytes(data: ByteArray, pattern: ByteArray): Boolean {
        outer@ for (i in 0..data.size - pattern.size) {
            for (j in pattern.indices) {
                if (data[i + j] != pattern[j]) continue@outer
            }
            return true
        }
        return false
    }
}
