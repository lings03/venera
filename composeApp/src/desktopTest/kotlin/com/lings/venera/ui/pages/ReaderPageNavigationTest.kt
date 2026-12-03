package com.lings.venera.ui.pages

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class ReaderPageNavigationTest {
    @Test
    fun observedProgressNeverStartsOrReplaysAScroll() =
        runBlocking {
            var page by mutableIntStateOf(0)
            val requests = mutableListOf<Int>()
            ReaderComposition(this).use { reader ->
                reader.setContent {
                    ReaderPageRequestEffect(page, revision = 0) { requests += it }
                }
                reader.recompose()
                // Natural dragging can cross several pages between observation and recomposition.
                page = 1
                reader.recompose()
                page = 7
                reader.recompose()

                assertEquals(emptyList(), requests)
            }
        }

    @Test
    fun intermediateProgressDoesNotCancelAnExplicitJump() =
        runBlocking {
            var page by mutableIntStateOf(0)
            var revision by mutableIntStateOf(0)
            val requests = mutableListOf<Int>()
            val finished = mutableListOf<Int>()
            val releaseScroll = CompletableDeferred<Unit>()
            var cancelled = false
            ReaderComposition(this).use { reader ->
                reader.setContent {
                    ReaderPageRequestEffect(page, revision) { target ->
                        requests += target
                        try {
                            releaseScroll.await()
                            finished += target
                        } finally {
                            cancelled = !releaseScroll.isCompleted
                        }
                    }
                }
                reader.recompose()
                page = 20
                revision++
                reader.recompose()
                // Model progress notifications/recompositions while a long jump is suspended.
                page = 2
                reader.recompose()
                page = 6
                reader.recompose()

                assertEquals(listOf(20), requests)
                assertFalse(cancelled)
                releaseScroll.complete(Unit)
                reader.recompose()
                assertEquals(listOf(20), finished)
            }
        }

    @Test
    fun aNewExplicitRequestCancelsTheOldJumpAndUsesTheLatestTarget() =
        runBlocking {
            var page by mutableIntStateOf(0)
            var revision by mutableIntStateOf(0)
            val started = mutableListOf<Int>()
            val cancelled = mutableListOf<Int>()
            ReaderComposition(this).use { reader ->
                reader.setContent {
                    ReaderPageRequestEffect(page, revision) { target ->
                        started += target
                        try {
                            awaitCancellation()
                        } finally {
                            cancelled += target
                        }
                    }
                }
                reader.recompose()
                page = 20
                revision++
                reader.recompose()
                page = 4
                revision++
                reader.recompose()

                assertEquals(listOf(20, 4), started)
                assertEquals(listOf(20), cancelled)
            }
        }

    @Test
    fun anInterruptedScrollIsNotRetriedByProgressRecomposition() =
        runBlocking {
            var page by mutableIntStateOf(0)
            var revision by mutableIntStateOf(0)
            val requests = mutableListOf<Int>()
            ReaderComposition(this).use { reader ->
                reader.setContent {
                    ReaderPageRequestEffect(page, revision) { target ->
                        requests += target
                        // LazyListState cancels programmatic scrolling when the user takes over.
                        throw CancellationException("User drag interrupted the scroll")
                    }
                }
                reader.recompose()
                page = 12
                revision++
                reader.recompose()
                page = 3
                reader.recompose()

                assertEquals(listOf(12), requests)
                revision++
                reader.recompose()
                assertEquals(listOf(12, 3), requests)
            }
        }

    @Test
    fun repeatedSamePageRequestsStillRunForHomeSliderAndCommentsExit() =
        runBlocking {
            var revision by mutableIntStateOf(0)
            val requests = mutableListOf<Int>()
            ReaderComposition(this).use { reader ->
                reader.setContent {
                    ReaderPageRequestEffect(page = 0, revision = revision) { requests += it }
                }
                reader.recompose()
                repeat(3) {
                    revision++
                    reader.recompose()
                }

                assertEquals(listOf(0, 0, 0), requests)
            }
        }

    @Test
    fun remountingAReaderDoesNotReplayARequestFromThePreviousModeOrChapter() =
        runBlocking {
            var mode by mutableStateOf("vertical")
            var revision by mutableIntStateOf(0)
            var target by mutableIntStateOf(0)
            val requests = mutableListOf<Pair<String, Int>>()
            ReaderComposition(this).use { reader ->
                reader.setContent {
                    val currentMode = mode
                    key(currentMode) {
                        ReaderPageRequestEffect(target, revision) { requests += currentMode to it }
                    }
                }
                reader.recompose()
                target = 12
                revision++
                reader.recompose()
                mode = "horizontal"
                reader.recompose()
                assertEquals(listOf("vertical" to 12), requests)

                // A new request in the new mode is still handled.
                target = 5
                revision++
                reader.recompose()
                assertEquals(listOf("vertical" to 12, "horizontal" to 5), requests)

                mode = "next-chapter"
                revision = 0
                target = 0
                reader.recompose()
                assertTrue(requests.none { it.first == "next-chapter" })
            }
        }

    @Test
    fun singleCoverDoesNotSkipTheRemainingPagesOfAShortChapter() {
        assertEquals(
            listOf(listOf(0), listOf(1, 2)),
            buildPagedReaderGroups(
                pageCount = 3,
                pageStep = 3,
                showSingleFirst = true,
                includeComments = false,
                includePreviousChapter = false,
                includeNextChapter = false,
            ),
        )
        assertEquals(
            1,
            readerPageTurnTarget(
                pageCount = 3,
                currentPage = 0,
                pageStep = 3,
                showSingleFirst = true,
                continuous = false,
                direction = ReaderNavigationDirection.Next,
            ),
        )
        assertEquals(
            0,
            readerPageTurnTarget(
                pageCount = 3,
                currentPage = 1,
                pageStep = 3,
                showSingleFirst = true,
                continuous = false,
                direction = ReaderNavigationDirection.Previous,
            ),
        )
        // Settled last-screen progress is the final image, rather than the group's first image.
        assertEquals(
            0,
            readerPageTurnTarget(
                pageCount = 3,
                currentPage = 2,
                pageStep = 3,
                showSingleFirst = true,
                continuous = false,
                direction = ReaderNavigationDirection.Previous,
            ),
        )
        assertEquals(
            3,
            readerPageTurnTarget(
                pageCount = 3,
                currentPage = 2,
                pageStep = 3,
                showSingleFirst = true,
                continuous = false,
                direction = ReaderNavigationDirection.Next,
            ),
        )
    }

    @Test
    fun pageTurnsVisitAdjacentGroupsForEveryImageAndPartialLastScreen() {
        for (pageCount in 1..25) {
            for (step in 1..5) {
                for (singleCover in listOf(false, true)) {
                    val groups =
                        buildPagedReaderGroups(
                            pageCount = pageCount,
                            pageStep = step,
                            showSingleFirst = singleCover,
                            includeComments = false,
                            includePreviousChapter = false,
                            includeNextChapter = false,
                        )
                    for ((index, group) in groups.withIndex()) {
                        for (page in group) {
                            for (direction in ReaderNavigationDirection.entries) {
                                val expected =
                                    groups.getOrNull(index + direction.delta)?.first()
                                        ?: if (direction == ReaderNavigationDirection.Previous) -1 else pageCount
                                assertEquals(
                                    expected,
                                    readerPageTurnTarget(pageCount, page, step, singleCover, false, direction),
                                    "count=$pageCount step=$step cover=$singleCover page=$page direction=$direction",
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun chapterAndCommentSentinelsStayOutsideImageGroups() {
        assertEquals(
            listOf(
                listOf(PREVIOUS_CHAPTER_SENTINEL),
                listOf(0),
                listOf(1, 2, 3),
                listOf(4),
                listOf(CHAPTER_COMMENTS_SENTINEL),
                listOf(NEXT_CHAPTER_SENTINEL),
            ),
            buildPagedReaderGroups(
                pageCount = 5,
                pageStep = 3,
                showSingleFirst = true,
                includeComments = true,
                includePreviousChapter = true,
                includeNextChapter = true,
            ),
        )
        assertEquals(
            -1,
            readerPageTurnTarget(
                pageCount = 5,
                currentPage = 0,
                pageStep = 3,
                showSingleFirst = true,
                continuous = false,
                direction = ReaderNavigationDirection.Previous,
            ),
        )
        assertEquals(
            5,
            readerPageTurnTarget(
                pageCount = 5,
                currentPage = 4,
                pageStep = 3,
                showSingleFirst = true,
                continuous = false,
                direction = ReaderNavigationDirection.Next,
            ),
        )
        assertEquals(
            1,
            readerPageTurnTarget(
                pageCount = 5,
                currentPage = 4,
                pageStep = 3,
                showSingleFirst = true,
                continuous = false,
                direction = ReaderNavigationDirection.Previous,
            ),
        )
    }

    @Test
    fun horizontalKeysKeepPhysicalDirectionInBothReadingOrders() {
        for (rightToLeft in listOf(false, true)) {
            val nextSide = if (rightToLeft) ReaderHorizontalSide.Left else ReaderHorizontalSide.Right
            val previousSide = if (rightToLeft) ReaderHorizontalSide.Right else ReaderHorizontalSide.Left
            val nextDirection = readerNavigationDirectionForHorizontalSide(nextSide, rightToLeft)
            val previousDirection = readerNavigationDirectionForHorizontalSide(previousSide, rightToLeft)
            assertEquals(ReaderNavigationDirection.Next, nextDirection)
            assertEquals(ReaderNavigationDirection.Previous, previousDirection)
            assertEquals(
                1,
                readerPageTurnTarget(
                    pageCount = 3,
                    currentPage = 0,
                    pageStep = 3,
                    showSingleFirst = true,
                    continuous = false,
                    direction = nextDirection,
                ),
            )
            assertEquals(
                0,
                readerPageTurnTarget(
                    pageCount = 3,
                    currentPage = 2,
                    pageStep = 3,
                    showSingleFirst = true,
                    continuous = false,
                    direction = previousDirection,
                ),
            )
        }
    }

    @Test
    fun continuousPageTurnsKeepTheirSingleImageStepAfterChangingModes() {
        for (step in 1..5) {
            assertEquals(
                3,
                readerPageTurnTarget(
                    pageCount = 10,
                    currentPage = 2,
                    pageStep = step,
                    showSingleFirst = true,
                    continuous = true,
                    direction = ReaderNavigationDirection.Next,
                ),
            )
            assertEquals(
                1,
                readerPageTurnTarget(
                    pageCount = 10,
                    currentPage = 2,
                    pageStep = step,
                    showSingleFirst = true,
                    continuous = true,
                    direction = ReaderNavigationDirection.Previous,
                ),
            )
        }
        assertEquals(
            -1,
            readerPageTurnTarget(
                pageCount = 10,
                currentPage = 0,
                pageStep = 5,
                showSingleFirst = true,
                continuous = true,
                direction = ReaderNavigationDirection.Previous,
            ),
        )
        assertEquals(
            10,
            readerPageTurnTarget(
                pageCount = 10,
                currentPage = 9,
                pageStep = 5,
                showSingleFirst = true,
                continuous = true,
                direction = ReaderNavigationDirection.Next,
            ),
        )
    }

    @Test
    fun commentsRequestsDoNotReplayAfterExitRotationModeOrAnimationChanges() =
        runBlocking {
            var mount by mutableIntStateOf(0)
            var revision by mutableIntStateOf(0)
            var animation by mutableStateOf(true)
            var commentsVisible = false
            val requests = mutableListOf<Pair<Int, Boolean>>()
            ReaderComposition(this).use { reader ->
                reader.setContent {
                    val currentMount = mount
                    val currentAnimation = animation
                    key(currentMount) {
                        ReaderCommentsRequestEffect(revision) {
                            commentsVisible = true
                            requests += currentMount to currentAnimation
                        }
                    }
                }
                reader.recompose()
                assertFalse(commentsVisible)
                revision++
                reader.recompose()
                assertTrue(commentsVisible)
                commentsVisible = false // Exit to the last image without clearing the request counter.
                animation = false
                reader.recompose()
                assertFalse(commentsVisible)
                repeat(3) {
                    mount++ // Rotation's pageStep key, horizontal/vertical modes, and a new chapter.
                    reader.recompose()
                    assertFalse(commentsVisible)
                }
                assertEquals(listOf(0 to true), requests)
                revision++
                reader.recompose()
                assertTrue(commentsVisible)
                assertEquals(listOf(0 to true, 3 to false), requests)
            }
        }

    private class ReaderComposition(
        scope: CoroutineScope,
    ) : AutoCloseable {
        private val frameClock = BroadcastFrameClock()
        private val recomposer = Recomposer(scope.coroutineContext + frameClock)
        private val composition = Composition(EmptyApplier(), recomposer)

        init {
            scope.launch(frameClock) { recomposer.runRecomposeAndApplyChanges() }
        }

        fun setContent(content: @Composable () -> Unit) {
            composition.setContent(content)
        }

        suspend fun recompose() {
            withTimeout(5_000.milliseconds) {
                do {
                    Snapshot.sendApplyNotifications()
                    yield()
                    frameClock.sendFrame(System.nanoTime())
                    yield()
                } while (recomposer.hasPendingWork)
            }
        }

        override fun close() {
            composition.dispose()
            recomposer.cancel()
        }
    }

    private class EmptyApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit

        override fun insertBottomUp(index: Int, instance: Unit) = Unit

        override fun remove(index: Int, count: Int) = Unit

        override fun move(from: Int, to: Int, count: Int) = Unit

        override fun onClear() = Unit
    }
}
