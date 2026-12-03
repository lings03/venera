package com.lings.venera.ui.pages

import com.lings.venera.model.Comic
import com.lings.venera.ui.components.isNearPaginationEnd
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PaginationSafetyLogicTest {
    private fun comic(id: String) = Comic(id = id, sourceKey = "source", title = id, cover = "")

    @Test
    fun requestGuardAllowsEachPageAndCursorOnlyOnce() {
        val guard = PaginationRequestGuard()

        assertTrue(guard.tryAcquire(page = 2, next = "cursor"))
        assertFalse(guard.tryAcquire(page = 2, next = "cursor"))
        assertTrue(guard.tryAcquire(page = 2, next = "next-cursor"))

        guard.reset()
        assertTrue(guard.tryAcquire(page = 2, next = "cursor"))
    }

    @Test
    fun repeatedComicPageIsNotProgress() {
        val existing = listOf(comic("1"), comic("2"))

        assertFalse(hasNovelComics(existing, listOf(comic("1"), comic("2"))))
        assertTrue(hasNovelComics(existing, listOf(comic("2"), comic("3"))))
    }

    @Test
    fun repeatedCursorStopsPagination() {
        assertFalse(
            canContinuePagination(
                targetPage = 2,
                receivedContent = true,
                hasNovelContent = true,
                usesNext = true,
                next = "same",
                previousNext = "same",
                maxPage = null,
            ),
        )
        assertTrue(
            canContinuePagination(
                targetPage = 2,
                receivedContent = true,
                hasNovelContent = true,
                usesNext = true,
                next = "advanced",
                previousNext = "same",
                maxPage = null,
            ),
        )
    }

    @Test
    fun loadingIndicatorDoesNotMovePaginationBoundary() {
        assertTrue(
            isNearPaginationEnd(
                contentItemCount = 10,
                lastVisibleItemIndex = 7,
                prefetchDistance = 4,
            ),
        )
        assertFalse(
            isNearPaginationEnd(
                contentItemCount = 10,
                lastVisibleItemIndex = 5,
                prefetchDistance = 4,
            ),
        )
    }
}
