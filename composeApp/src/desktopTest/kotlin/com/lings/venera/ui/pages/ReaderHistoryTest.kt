package com.lings.venera.ui.pages

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

class ReaderHistoryTest {
    @Test
    fun chapterChangeFlushesPendingProgressToItsOriginalChapter() =
        runBlocking {
            val writes = mutableListOf<Pair<String, Int>>()
            var chapter by mutableStateOf("chapter-1")
            lateinit var recordPage: (Int) -> Unit
            ReaderComposition(this).use { reader ->
                reader.setContent {
                    val currentChapter = chapter
                    recordPage =
                        rememberDebouncedPageWriter(currentChapter) { page ->
                            writes += currentChapter to page
                        }
                }
                reader.recompose()
                recordPage(19)

                chapter = "chapter-2"
                reader.recompose()

                assertEquals(listOf("chapter-1" to 19), writes)
                recordPage(0)
                reader.close()

                assertEquals(listOf("chapter-1" to 19, "chapter-2" to 0), writes)
            }
        }

    @Test
    fun rapidChapterChangesAndExitKeepTheLatestPageOfEachChapter() =
        runBlocking {
            val writes = mutableListOf<Pair<String, Int>>()
            var chapter by mutableStateOf("chapter-1")
            lateinit var recordPage: (Int) -> Unit
            ReaderComposition(this).use { reader ->
                reader.setContent {
                    val currentChapter = chapter
                    recordPage =
                        rememberDebouncedPageWriter(currentChapter) { page ->
                            writes += currentChapter to page
                        }
                }
                reader.recompose()
                recordPage(19)
                chapter = "chapter-2"
                reader.recompose()
                recordPage(0)
                recordPage(6)
                chapter = "chapter-1"
                reader.recompose()
                recordPage(19)
                recordPage(18)
                reader.close()

                assertEquals(
                    listOf("chapter-1" to 19, "chapter-2" to 6, "chapter-1" to 18),
                    writes,
                )
            }
        }

    @Test
    fun pendingProgressUsesUpdatedMetadataWithinTheSameChapter() =
        runBlocking {
            val writes = mutableListOf<Pair<Int, Int>>()
            var pageCount by mutableIntStateOf(0)
            lateinit var recordPage: (Int) -> Unit
            ReaderComposition(this).use { reader ->
                reader.setContent {
                    val loadedPageCount = pageCount
                    recordPage =
                        rememberDebouncedPageWriter("chapter-1") { page ->
                            writes += page to loadedPageCount
                        }
                }
                reader.recompose()
                recordPage(3)
                pageCount = 20
                reader.recompose()
                reader.close()

                assertEquals(listOf(3 to 20), writes)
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
