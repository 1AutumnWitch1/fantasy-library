package com.fantasylibrary.android

import com.fantasylibrary.android.ui.screens.config.ReleaseChecker
import com.fantasylibrary.android.ui.screens.personal.AvatarPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCenterTest {
    @Test
    fun cropRemainsCoveredWhenDraggingAndZoomingAtTheEdges() {
        for ((width, height) in listOf(400 to 1200, 1280 to 720, 512 to 512)) {
            val zoomed = AvatarPlacement().transform(width, height, 4f, 20f, -20f, .3f, .3f)
            val fit = zoomed.transform(width, height, .01f, -20f, 20f)
            assertEquals(1f, fit.zoom, 0f)
            for (placement in listOf(zoomed, fit)) {
                val frame = placement.frame(width, height)
                assertTrue(frame.left <= .0001f && frame.top <= .0001f)
                assertTrue(frame.left + frame.width >= .9999f && frame.top + frame.height >= .9999f)
            }
        }
    }

    @Test
    fun publishedVersionsAreComparedNumerically() {
        assertEquals(1, ReleaseChecker.compareVersions("v0.10.0", "0.9.0-test-debug"))
        assertEquals(1, ReleaseChecker.compareVersions("v0.1.0", "0.1.0-test-debug"))
        assertEquals(0, ReleaseChecker.compareVersions("android-v0.1.0", "0.1.0"))
        assertEquals(-1, ReleaseChecker.compareVersions("v0.1.0", "0.2.0"))
        assertNull(ReleaseChecker.compareVersions("snapshot", "0.1.0"))
    }
}
