package com.lings.venera.platform

import android.content.pm.ActivityInfo
import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidPlatformServicesTest {
    @Test
    fun cyclesReaderOrientationFromAutomaticToPortraitLandscapeAndAutomatic() {
        val portrait = nextReaderOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
        val landscape = nextReaderOrientation(portrait)
        val automatic = nextReaderOrientation(landscape)

        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, portrait)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, landscape)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, automatic)
    }
}
