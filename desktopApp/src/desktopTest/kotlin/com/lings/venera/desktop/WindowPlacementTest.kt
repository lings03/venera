package com.lings.venera.desktop

import java.awt.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals

class WindowPlacementTest {
    private val primary = Rectangle(0, 32, 1440, 812)
    private val left = Rectangle(-1920, 25, 1920, 1000)

    @Test
    fun preservesLogicalCoordinatesOnSecondaryMonitors() {
        val saved = SavedWindowPlacement(-1620, 80, 1080, 760, false)
        assertEquals(saved, fitWindowPlacement(saved, listOf(primary, left)))
    }

    @Test
    fun removingAMonitorRecentresTheWindowAndPreservesMaximizedState() {
        val saved = SavedWindowPlacement(-1620, 80, 1080, 760, true)
        assertEquals(saved.copy(x = 180, y = 58), fitWindowPlacement(saved, listOf(primary)))
    }

    @Test
    fun oversizedWindowsAndBarelyVisibleCornersDoNotStrandTheTitleBar() {
        val saved = SavedWindowPlacement(1439, -400, 2400, 1740, false)
        assertEquals(primary, fitWindowPlacement(saved, listOf(primary))?.bounds)
        val compact = Rectangle(0, 32, 1024, 650)
        assertEquals(compact, fitWindowPlacement(null, listOf(compact))?.bounds)
        val scaled = Rectangle(0, 24, 1093, 574)
        assertEquals(574, fitWindowPlacement(null, listOf(scaled))?.height)
    }
}
