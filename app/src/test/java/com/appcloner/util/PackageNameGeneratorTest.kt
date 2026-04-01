package com.appcloner.util

import android.content.Context
import android.content.pm.PackageManager
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class PackageNameGeneratorTest {

    private lateinit var generator: PackageNameGenerator
    private lateinit var context: Context
    private lateinit var packageManager: PackageManager

    @Before
    fun setup() {
        context = mockk()
        packageManager = mockk()
        every { context.packageManager } returns packageManager
        generator = PackageNameGenerator(context)
    }

    @Test
    fun `generates clone1 when no existing clones`() {
        // No clones in DB
        val existing = emptySet<String>()
        // No packages installed with clone names
        every { packageManager.getPackageInfo("com.example.app.clone1", 0) } throws
            PackageManager.NameNotFoundException()

        val result = generator.generateClonePackageName("com.example.app", existing)

        assertEquals("com.example.app.clone1", result)
    }

    @Test
    fun `skips clone1 when already exists in DB`() {
        val existing = setOf("com.example.app.clone1")
        every { packageManager.getPackageInfo("com.example.app.clone2", 0) } throws
            PackageManager.NameNotFoundException()

        val result = generator.generateClonePackageName("com.example.app", existing)

        assertEquals("com.example.app.clone2", result)
    }

    @Test
    fun `skips to clone3 when clone1 and clone2 exist`() {
        val existing = setOf("com.example.app.clone1", "com.example.app.clone2")
        every { packageManager.getPackageInfo("com.example.app.clone3", 0) } throws
            PackageManager.NameNotFoundException()

        val result = generator.generateClonePackageName("com.example.app", existing)

        assertEquals("com.example.app.clone3", result)
    }

    @Test
    fun `fills gap when clone1 is deleted but clone2 exists`() {
        // clone1 was deleted, clone2 still exists
        val existing = setOf("com.example.app.clone2")
        every { packageManager.getPackageInfo("com.example.app.clone1", 0) } throws
            PackageManager.NameNotFoundException()

        val result = generator.generateClonePackageName("com.example.app", existing)

        assertEquals("com.example.app.clone1", result)
    }

    @Test
    fun `skips name that exists on device but not in DB`() {
        val existing = emptySet<String>()
        // clone1 is installed by another app (not in our DB)
        every { packageManager.getPackageInfo("com.example.app.clone1", 0) } returns mockk()
        every { packageManager.getPackageInfo("com.example.app.clone2", 0) } throws
            PackageManager.NameNotFoundException()

        val result = generator.generateClonePackageName("com.example.app", existing)

        assertEquals("com.example.app.clone2", result)
    }

    @Test
    fun `handles different original package names independently`() {
        val existing = setOf("com.whatsapp.clone1")
        every { packageManager.getPackageInfo("com.instagram.clone1", 0) } throws
            PackageManager.NameNotFoundException()

        val result = generator.generateClonePackageName("com.instagram", existing)

        assertEquals("com.instagram.clone1", result)
    }
}
