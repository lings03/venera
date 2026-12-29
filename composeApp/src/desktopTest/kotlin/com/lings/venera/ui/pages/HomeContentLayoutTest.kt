
package com.lings.venera.ui.pages

import androidx.compose.ui.unit.dp
import com.lings.venera.settings.HomeMode
import com.lings.venera.settings.HomeSection
import com.lings.venera.settings.homeMode
import com.lings.venera.settings.withHomeEdits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HomeContentLayoutTest {
    @Test
    fun textShelvesLeaveRoomForTitlesAndBalanceTheFinalRow() {
        assertEquals(1, textShelfColumns(320.dp, 1F, 12))
        assertEquals(2, textShelfColumns(760.dp, 1F, 6))
        assertEquals(1, textShelfColumns(760.dp, 1.6F, 6))
        assertEquals(2, textShelfColumns(1280.dp, 1F, 4))
        assertEquals(3, textShelfColumns(1280.dp, 1F, 12))
    }

    @Test
    fun sectionEditsKeepOtherPreferencesAndUseCoversForUnknownModes() {
        val old = mapOf("continue" to "text", "history" to "future", "other" to "unknown")
        assertEquals(HomeMode.Covers, old.homeMode(HomeSection.History))
        assertEquals(HomeMode.TextOnly, old.homeMode(HomeSection.Continue))
        val changed =
            old.withHomeEdits(
                mapOf(
                    HomeSection.Continue to HomeMode.Covers,
                    HomeSection.Local to HomeMode.Hidden,
                ),
            )
        assertEquals(mapOf("history" to "future", "other" to "unknown", "localComics" to "hidden"), changed)
        assertEquals(HomeMode.Hidden, changed.homeMode(HomeSection.Local))
        assertEquals(HomeMode.Covers, changed.homeMode(HomeSection.Continue))
    }

    @Test
    fun shortcutsAdaptToAvailableWidthAndLargeText() {
        assertEquals(2, homeShortcutColumnCount(258.dp, 1F))
        assertEquals(4, homeShortcutColumnCount(288.dp, 1F))
        assertEquals(4, homeShortcutColumnCount(358.dp, 1F))
        assertEquals(8, homeShortcutColumnCount(900.dp, 1F))
        assertEquals(2, homeShortcutColumnCount(358.dp, 1.6F))
        assertEquals(4, homeShortcutColumnCount(900.dp, 1.6F))
    }

    @Test
    fun readingProgressHandlesMissingOrStalePageCounts() {
        assertNull(homeReadingProgress(0, null))
        assertNull(homeReadingProgress(0, 0))
        assertNull(homeReadingProgress(0, -4))
        assertEquals("1 / 20", homeReadingProgress(0, 20))
        assertEquals("6 / 20", homeReadingProgress(5, 20))
        assertEquals("20 / 20", homeReadingProgress(99, 20))
        assertEquals("1 / 20", homeReadingProgress(-3, 20))
        assertEquals("20 / 20", homeReadingProgress(Int.MAX_VALUE, 20))
    }

    @Test
    fun readingFractionStaysWithinTheProgressBar() {
        assertNull(homeReadingFraction(0, null))
        assertNull(homeReadingFraction(0, 0))
        assertEquals(0.05F, homeReadingFraction(0, 20))
        assertEquals(1F, homeReadingFraction(99, 20))
        assertEquals(0.05F, homeReadingFraction(-3, 20))
    }

    @Test
    fun onboardingAppearsOnlyWhenEveryReadingShelfIsEmpty() {
        for (hasHistory in listOf(false, true)) {
            for (hasLocalComics in listOf(false, true)) {
                for (hasReadLater in listOf(false, true)) {
                    assertEquals(
                        !hasHistory && !hasLocalComics && !hasReadLater,
                        shouldShowHomeGettingStarted(hasHistory, hasLocalComics, hasReadLater),
                    )
                }
            }
        }
    }
}
