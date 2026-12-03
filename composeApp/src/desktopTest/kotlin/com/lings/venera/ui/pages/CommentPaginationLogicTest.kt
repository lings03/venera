package com.lings.venera.ui.pages

import com.lings.venera.model.Comment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommentPaginationLogicTest {
    @Test
    fun emptyPageAlwaysStopsPagination() {
        assertFalse(shouldLoadNextCommentPage(currentPage = 2, receivedCount = 0, maxPage = null))
        assertFalse(shouldLoadNextCommentPage(currentPage = 2, receivedCount = 0, maxPage = 99))
    }

    @Test
    fun declaredLastPageStopsPagination() {
        assertFalse(shouldLoadNextCommentPage(currentPage = 3, receivedCount = 10, maxPage = 3))
        assertTrue(shouldLoadNextCommentPage(currentPage = 2, receivedCount = 10, maxPage = 3))
    }

    @Test
    fun unknownPageCountContinuesOnlyAfterReceivingContent() {
        assertTrue(shouldLoadNextCommentPage(currentPage = 4, receivedCount = 1, maxPage = null))
    }

    @Test
    fun automaticPaginationWaitsForCompletedRequestAndStopsAtEnd() {
        val ready =
            CommentPaginationRequest(
                page = 1,
                initialized = true,
                nearEnd = true,
                canLoadMore = true,
                loading = false,
                hasError = false,
            )

        assertTrue(ready.shouldLoad)
        assertFalse(ready.copy(loading = true).shouldLoad)
        assertFalse(ready.copy(canLoadMore = false).shouldLoad)
        assertFalse(ready.copy(hasError = true).shouldLoad)
        assertFalse(ready.copy(nearEnd = false).shouldLoad)
        assertFalse(ready.copy(pageVisible = false).shouldLoad)
    }

    @Test
    fun theSamePageCannotBeRequestedTwiceUntilRefresh() {
        val guard = CommentPageRequestGuard()

        assertTrue(guard.tryAcquire(2))
        assertFalse(guard.tryAcquire(2))
        assertTrue(guard.tryAcquire(3))

        guard.reset()
        assertTrue(guard.tryAcquire(2))
    }

    @Test
    fun onlyALaidOutCommentCanTriggerTheNextPage() {
        assertTrue(
            shouldPrefetchComments(
                commentCount = 20,
                lastVisibleIndex = 19,
                lastVisibleKey = "comment:last:19",
            ),
        )
        assertFalse(
            shouldPrefetchComments(
                commentCount = 20,
                lastVisibleIndex = 20,
                lastVisibleKey = "comments-loading-more",
            ),
        )
        assertFalse(
            shouldPrefetchComments(
                commentCount = 40,
                lastVisibleIndex = 19,
                lastVisibleKey = "comment:previous-page:19",
            ),
        )
    }

    @Test
    fun commentIdentityPrefersServerIdAndFallsBackToStableContent() {
        assertEquals(
            "comment-1",
            Comment(userName = "A", content = "text", id = "comment-1").paginationKey(),
        )
        assertEquals(
            Comment(userName = "A", content = "text", time = "today").paginationKey(),
            Comment(userName = "A", content = "text", time = "today").paginationKey(),
        )
    }
}
