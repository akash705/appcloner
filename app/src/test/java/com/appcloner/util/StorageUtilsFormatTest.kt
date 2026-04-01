package com.appcloner.util

import android.content.Context
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class StorageUtilsFormatTest {

    private lateinit var storageUtils: StorageUtils

    @Before
    fun setup() {
        val context: Context = mockk(relaxed = true)
        storageUtils = StorageUtils(context)
    }

    @Test
    fun `formatBytes formats bytes correctly`() {
        assertEquals("0 B", storageUtils.formatBytes(0))
        assertEquals("512 B", storageUtils.formatBytes(512))
        assertEquals("1023 B", storageUtils.formatBytes(1023))
    }

    @Test
    fun `formatBytes formats kilobytes correctly`() {
        assertEquals("1.0 KB", storageUtils.formatBytes(1024))
        assertEquals("1.5 KB", storageUtils.formatBytes(1536))
        assertEquals("1023.0 KB", storageUtils.formatBytes(1023 * 1024))
    }

    @Test
    fun `formatBytes formats megabytes correctly`() {
        assertEquals("1.0 MB", storageUtils.formatBytes(1_048_576))
        assertEquals("50.0 MB", storageUtils.formatBytes(52_428_800))
        assertEquals("100.0 MB", storageUtils.formatBytes(104_857_600))
    }

    @Test
    fun `formatBytes formats gigabytes correctly`() {
        assertEquals("1.0 GB", storageUtils.formatBytes(1_073_741_824))
        assertEquals("2.5 GB", storageUtils.formatBytes(2_684_354_560))
    }

    @Test
    fun `StorageInfo totalBytes sums all components`() {
        val info = StorageInfo(
            apkBytes = 1_000_000,
            dataBytes = 2_000_000,
            cacheBytes = 500_000
        )
        assertEquals(3_500_000, info.totalBytes)
    }

    @Test
    fun `StorageInfo defaults to zero`() {
        val info = StorageInfo()
        assertEquals(0, info.apkBytes)
        assertEquals(0, info.dataBytes)
        assertEquals(0, info.cacheBytes)
        assertEquals(0, info.totalBytes)
    }
}
