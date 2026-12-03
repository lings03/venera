package com.lings.venera.ui.pages

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommentRetryLogicTest {
    @Test
    fun failedPageCanRetryWithoutAllowingCompletedPagesToRepeat() {
        val guard = CommentPageRequestGuard()
        assertTrue(guard.tryAcquire(2))
        assertTrue(guard.tryAcquire(3))

        guard.release(3)

        assertFalse(guard.tryAcquire(2))
        assertTrue(guard.tryAcquire(3))
        assertFalse(guard.tryAcquire(3))
    }
}
