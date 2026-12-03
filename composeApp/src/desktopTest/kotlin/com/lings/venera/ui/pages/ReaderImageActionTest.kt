package com.lings.venera.ui.pages

import kotlin.test.Test
import kotlin.test.assertEquals

class ReaderImageActionTest {
    @Test
    fun actionOffersEveryVisibleImageWithoutUsingTheHistoryProgressPageAsTheOnlyChoice() {
        assertEquals(listOf(18, 19), readerImageActionPages(listOf(19, 18), currentPage = 19, pageCount = 30))
        assertEquals(listOf(4, 5, 6), readerImageActionPages(listOf(4, 5, 6), currentPage = 5, pageCount = 30))
        assertEquals(listOf(0), readerImageActionPages(listOf(0), currentPage = 0, pageCount = 30))
        assertEquals(listOf(2), readerImageActionPages(emptyList(), currentPage = 2, pageCount = 30))
        assertEquals(listOf(2), readerImageActionPages(listOf(-1, 2, 2, 30), currentPage = 2, pageCount = 30))
        assertEquals(emptyList(), readerImageActionPages(emptyList(), currentPage = 0, pageCount = 0))
    }
}
