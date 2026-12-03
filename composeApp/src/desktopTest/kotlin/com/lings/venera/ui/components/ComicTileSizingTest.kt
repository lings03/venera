package com.lings.venera.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class ComicTileSizingTest {
    @Test
    fun scaleChangesGridCoverAndCompactCardDimensions() {
        assertEquals(50.0, comicGridMinimumWidth("brief", 0.5))
        assertEquals(150.0, comicGridMinimumWidth("brief", 1.5))
        assertEquals(150.0, comicGridMinimumWidth("detailed", 0.5))
        assertEquals(450.0, comicGridMinimumWidth("detailed", 1.5))
        assertEquals(32.0, comicDetailedCoverWidth(0.5))
        assertEquals(96.0, comicDetailedCoverWidth(1.5))
        assertEquals(54f, comicCardCompactWidth(0.5).value)
        assertEquals(162f, comicCardCompactWidth(1.5).value)
    }
}
