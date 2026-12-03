package com.lings.venera.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VersioningTest {
    @Test
    fun comparesNumericAndPreReleaseVersions() {
        assertTrue(compareVersionStrings("1.10.0", "1.9.9") > 0)
        assertTrue(compareVersionStrings("1.0.0", "1.0.0-rc.9") > 0)
        assertTrue(compareVersionStrings("1.0.0-beta.11", "1.0.0-beta.2") > 0)
        assertTrue(compareVersionStrings("1.0.0-alpha", "1.0.0-beta") < 0)
        assertEquals(0, compareVersionStrings("v1.2", "1.2.0+build.7"))
    }
}
