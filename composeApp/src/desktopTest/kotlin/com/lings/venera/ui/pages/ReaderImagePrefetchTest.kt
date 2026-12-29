package com.lings.venera.ui.pages

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReaderImagePrefetchTest {
    @Test
    fun stagedPlansOnlyScheduleNewImagesAsTheReaderMoves() {
        listOf(6, 16).forEach(::checkMovingWindow)
    }

    private fun checkMovingWindow(count: Int) =
        withScope { scope ->
            val loaded = mutableListOf<ReaderPrefetchImageTarget>()
            val coordinator =
                ReaderImagePrefetchCoordinator(scope, { 0L }) {
                    loaded += it
                    true
                }
            val previous = List(count) { target("previous", it) }
            val next = List(count) { target("next", it) }
            repeat(100) { page ->
                val visible = setOf(ReaderPrefetchImageKey("current", page))
                val current =
                    readerPrefetchTargets(200, listOf(page), count, ReaderNavigationDirection.Next)
                        .map { target("current", it) }
                coordinator.update(true, visible, current, pruneOtherChapters = false)
                coordinator.update(true, visible, current + previous, pruneOtherChapters = false)
                coordinator.update(true, visible, current + previous + next)
            }
            // The first plan loads three windows, then each step adds just one.
            assertEquals(3 * count + 99, loaded.size)
            assertEquals(loaded.size, loaded.distinct().size)
        }

    @Test
    fun failureExpiryChangedUrlAndDisableAllowAnotherAttempt() =
        withScope { scope ->
            var now = 10L
            val loaded = mutableListOf<String>()
            val coordinator =
                ReaderImagePrefetchCoordinator(scope, { now }) {
                    loaded += it.imageKey
                    loaded.size > 1
                }
            val page = target("chapter", 3)
            val replacement = page.copy(imageKey = "replacement")
            repeat(3) { coordinator.update(true, emptySet(), listOf(page)) }
            assertEquals(listOf("3", "3"), loaded)
            coordinator.update(true, emptySet(), listOf(replacement))
            now += 120_001L
            coordinator.update(true, emptySet(), listOf(replacement))
            coordinator.update(false, emptySet(), emptyList())
            coordinator.update(true, emptySet(), listOf(replacement))
            assertEquals(listOf("3", "3", "replacement", "replacement", "replacement"), loaded)
        }

    @Test
    fun promotionKeepsActiveWorkWhileLeavingTheWindowCancelsIt() =
        withScope { scope ->
            val gate = CompletableDeferred<Unit>()
            var started = 0
            var stopped = false
            val coordinator =
                ReaderImagePrefetchCoordinator(scope) {
                    started++
                    try {
                        gate.await()
                        true
                    } finally {
                        stopped = true
                    }
                }
            val page = target("chapter", 5)
            repeat(2) { coordinator.update(true, emptySet(), listOf(page)) }
            coordinator.update(true, setOf(page.key), emptyList())
            assertEquals(1, started)
            assertFalse(stopped)
            coordinator.update(true, setOf(page.key.copy(page = 20)), emptyList(), pruneOtherChapters = false)
            assertTrue(stopped)
            coordinator.update(true, emptySet(), listOf(page))
            assertEquals(2, started)
            gate.complete(Unit)
        }

    private fun target(chapter: String, page: Int) =
        ReaderPrefetchImageTarget(ReaderPrefetchImageKey(chapter, page), "$page")

    private fun withScope(block: (CoroutineScope) -> Unit) {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            block(scope)
        } finally {
            scope.cancel()
        }
    }
}
