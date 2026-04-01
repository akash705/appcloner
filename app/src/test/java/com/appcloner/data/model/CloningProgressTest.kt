package com.appcloner.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloningProgressTest {

    @Test
    fun `progressPercent returns correct values for each step`() {
        assertEquals(10, CloningProgress.Extracting.progressPercent)
        assertEquals(35, CloningProgress.Patching.progressPercent)
        assertEquals(60, CloningProgress.Signing.progressPercent)
        assertEquals(85, CloningProgress.Installing.progressPercent)
        assertEquals(100, CloningProgress.Complete.progressPercent)
        assertEquals(0, CloningProgress.Failed("error").progressPercent)
    }

    @Test
    fun `stepLabel returns descriptive strings`() {
        assertTrue(CloningProgress.Extracting.stepLabel.contains("Extract"))
        assertTrue(CloningProgress.Patching.stepLabel.contains("Patch"))
        assertTrue(CloningProgress.Signing.stepLabel.contains("Sign"))
        assertTrue(CloningProgress.Installing.stepLabel.contains("Install"))
        assertTrue(CloningProgress.Complete.stepLabel.contains("installed"))
    }

    @Test
    fun `Failed stepLabel includes error message`() {
        val error = "File not found"
        val progress = CloningProgress.Failed(error)
        assertTrue(progress.stepLabel.contains(error))
    }

    @Test
    fun `progress values increase monotonically`() {
        val steps = listOf(
            CloningProgress.Extracting,
            CloningProgress.Patching,
            CloningProgress.Signing,
            CloningProgress.Installing,
            CloningProgress.Complete
        )

        for (i in 0 until steps.size - 1) {
            assertTrue(
                "${steps[i]} should have lower progress than ${steps[i + 1]}",
                steps[i].progressPercent < steps[i + 1].progressPercent
            )
        }
    }
}
