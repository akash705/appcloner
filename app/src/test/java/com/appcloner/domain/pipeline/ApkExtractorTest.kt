package com.appcloner.domain.pipeline

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ApkExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var extractor: ApkExtractor
    private lateinit var context: Context
    private lateinit var cacheDir: File

    @Before
    fun setup() {
        cacheDir = tempFolder.newFolder("cache")
        context = mockk()
        every { context.cacheDir } returns cacheDir
        extractor = ApkExtractor(context)
    }

    @Test
    fun `extractApk copies base APK to working directory`() {
        // Create a fake source APK
        val sourceApk = tempFolder.newFile("source.apk")
        val content = "fake apk content for testing".toByteArray()
        sourceApk.writeBytes(content)

        val workDir = extractor.extractApk(sourceApk.absolutePath, null)

        assertTrue("Work directory should exist", workDir.exists())
        assertTrue("Work directory should be in cacheDir", workDir.absolutePath.startsWith(cacheDir.absolutePath))

        val baseApk = File(workDir, "base.apk")
        assertTrue("base.apk should exist in work dir", baseApk.exists())
        assertEquals("base.apk should have same content", content.size.toLong(), baseApk.length())
        assertTrue("Content should match", content.contentEquals(baseApk.readBytes()))
    }

    @Test
    fun `extractApk copies split APKs when present`() {
        val sourceApk = tempFolder.newFile("base.apk")
        sourceApk.writeBytes("base content".toByteArray())

        val split1 = tempFolder.newFile("split_config.arm64.apk")
        split1.writeBytes("split1 content".toByteArray())

        val split2 = tempFolder.newFile("split_config.en.apk")
        split2.writeBytes("split2 content".toByteArray())

        val splits = arrayOf(split1.absolutePath, split2.absolutePath)
        val workDir = extractor.extractApk(sourceApk.absolutePath, splits)

        assertTrue(File(workDir, "base.apk").exists())
        assertTrue(File(workDir, "split_0.apk").exists())
        assertTrue(File(workDir, "split_1.apk").exists())

        assertEquals("split1 content", File(workDir, "split_0.apk").readText())
        assertEquals("split2 content", File(workDir, "split_1.apk").readText())
    }

    @Test
    fun `extractApk creates unique work directories`() {
        val sourceApk = tempFolder.newFile("source.apk")
        sourceApk.writeBytes("content".toByteArray())

        val workDir1 = extractor.extractApk(sourceApk.absolutePath, null)
        val workDir2 = extractor.extractApk(sourceApk.absolutePath, null)

        assertTrue("Work dirs should be different", workDir1.absolutePath != workDir2.absolutePath)
    }

    @Test
    fun `cleanup removes working directory`() {
        val sourceApk = tempFolder.newFile("source.apk")
        sourceApk.writeBytes("content".toByteArray())

        val workDir = extractor.extractApk(sourceApk.absolutePath, null)
        assertTrue(workDir.exists())

        extractor.cleanup(workDir)
        assertTrue("Work dir should be deleted after cleanup", !workDir.exists())
    }

    @Test
    fun `extractApk handles large files with buffered copy`() {
        val sourceApk = tempFolder.newFile("large.apk")
        // Create a 500KB file to test buffered reading
        val largeContent = ByteArray(500_000) { (it % 256).toByte() }
        sourceApk.writeBytes(largeContent)

        val workDir = extractor.extractApk(sourceApk.absolutePath, null)

        val copiedApk = File(workDir, "base.apk")
        assertEquals(largeContent.size.toLong(), copiedApk.length())
        assertTrue("Large file content should match", largeContent.contentEquals(copiedApk.readBytes()))
    }
}
