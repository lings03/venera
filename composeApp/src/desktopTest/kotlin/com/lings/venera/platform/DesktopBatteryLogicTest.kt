package com.lings.venera.platform

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopBatteryLogicTest {
    @Test
    fun ignoresTheDefaultPowerSourceReportedWhenWindowsHasNoBattery() {
        assertFalse(hasDesktopBattery(maxCapacity = 1, designCapacity = 1))
        assertTrue(hasDesktopBattery(maxCapacity = 50_000, designCapacity = 55_000))
        assertTrue(hasDesktopBattery(maxCapacity = 100, designCapacity = 0))
    }
}
