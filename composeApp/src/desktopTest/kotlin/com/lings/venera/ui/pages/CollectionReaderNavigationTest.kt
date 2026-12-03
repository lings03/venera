package com.lings.venera.ui.pages

import com.lings.venera.core.AppResult
import com.lings.venera.model.ComicChapter
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.ReaderPreloadScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CollectionReaderNavigationTest {
    private val first = listOf("a1" to "A 1", "a2" to "A 2")
    private val second = listOf("b1" to "B 1", "b2" to "B 2")

    @Test
    fun continuousCollectionsCrossMemberGroupsBothWays() {
        val chapters = readerNavigationChapters(listOf(first, second), "a2", true)
        assertEquals("b1", readerChapterTarget(chapters, "a2", ReaderNavigationDirection.Next)?.first)
        assertEquals("a2", readerChapterTarget(chapters, "b1", ReaderNavigationDirection.Previous)?.first)
        assertNull(readerChapterTarget(chapters, "a1", ReaderNavigationDirection.Previous))
        assertNull(readerChapterTarget(chapters, "b2", ReaderNavigationDirection.Next))
        assertEquals(
            listOf(
                "a1",
                "b1",
            ),
            readerAdjacentChapterPrefetchTargets(chapters, "a2", ReaderPreloadScope.PreviousAndNextChapters).map {
                it.chapterId
            },
        )
        assertEquals(first, readerNavigationChapters(listOf(first, second), "a2", false))
    }

    @Test
    fun reorderKeepsStableAnchorAndRemovedOrLegacyHistoryNeverFallsBackToIndex() {
        val ordered = (second + first).map { ComicChapter(it.first, it.second) }
        val history =
            HistoryItem(
                "collection",
                "virtual",
                "Collection",
                "",
                updatedAt = 1,
                chapterId = "a2",
                chapterIndex = 1,
                pageIndex = 9,
            )
        assertEquals("a2", collectionReadingStart(ordered, history).chapterId)
        assertEquals(9, collectionReadingStart(ordered, history).pageIndex)
        assertTrue(collectionReadingStart(ordered.filterNot { it.id == "a2" }, history).unavailableHistory)
        assertTrue(collectionReadingStart(ordered, history.copy(chapterId = null)).unavailableHistory)
        assertTrue(collectionReadingStart(emptyList(), null).unavailableHistory)
        assertEquals("b1", collectionReadingStart(ordered, null).chapterId)
        assertNull(readerChapterTarget(second, "a2", ReaderNavigationDirection.Next))
    }

    @Test
    fun revisionChangeRevokesCachedPagesAndRejectsInFlightPreload() =
        runBlocking {
            var revision = 1L
            val started = CompletableDeferred<Unit>()
            val finish = CompletableDeferred<Unit>()
            var loads = 0
            val cache =
                ReaderChapterPageCache(isCurrent = { revision == 1L }) { chapter ->
                    loads++
                    if (chapter == "b1") {
                        started.complete(Unit)
                        finish.await()
                    }
                    AppResult.Success(listOf("original/$chapter/1.jpg"))
                }
            assertIs<AppResult.Success<List<String>>>(cache.load("a1"))
            assertEquals(listOf("original/a1/1.jpg"), cache.cached("a1"))
            val pending = async { cache.load("b1") }
            started.await()
            revision++
            assertNull(cache.cached("a1"))
            assertIs<AppResult.Failure>(cache.load("a1"))
            finish.complete(Unit)
            assertIs<AppResult.Failure>(pending.await())
            assertNull(cache.cached("b1"))
            assertEquals(2, loads)
        }
}
