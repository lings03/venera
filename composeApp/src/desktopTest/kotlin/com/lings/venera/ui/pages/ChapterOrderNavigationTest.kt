package com.lings.venera.ui.pages

import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters.ChapterGroup
import com.lings.venera.model.LocalComic
import com.lings.venera.model.ReaderPreloadScope
import com.lings.venera.settings.ChapterOrderMode
import com.lings.venera.settings.availableChapterGroups
import com.lings.venera.settings.resolveChapterGroups
import com.lings.venera.settings.sourceChapterGroups
import com.lings.venera.settings.withGroupOrder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChapterOrderNavigationTest {
    @Test
    fun reorderedStableIdsDriveBothNavigationAndPreloadWithoutCrossingGroups() {
        val groups =
            listOf(
                ChapterGroup("A", listOf(ComicChapter("a", "1"), ComicChapter("b", "2"), ComicChapter("c", "3"))),
                ChapterGroup("B", listOf(ComicChapter("d", "4"))),
            )
        val preference = null.withGroupOrder(groups, 0, ChapterOrderMode.Manual, listOf("c", "a", "b"))
        val resolved = resolveChapterGroups(groups, preference).first().chapters.map { it.id to it.title }
        assertEquals("c", readerChapterTarget(resolved, "a", ReaderNavigationDirection.Previous)?.first)
        assertEquals("b", readerChapterTarget(resolved, "a", ReaderNavigationDirection.Next)?.first)
        assertNull(readerChapterTarget(resolved, "b", ReaderNavigationDirection.Next))
        assertEquals(
            listOf(
                ReaderAdjacentChapterPrefetchTarget("c", ReaderNavigationDirection.Previous),
                ReaderAdjacentChapterPrefetchTarget("b", ReaderNavigationDirection.Next),
            ),
            readerAdjacentChapterPrefetchTargets(resolved, "a", ReaderPreloadScope.PreviousAndNextChapters),
        )
        assertEquals(0, groups.flatMap { it.chapters }.indexOfFirst { it.id == "a" })
    }

    @Test
    fun localNavigationAndPreloadContinueAcrossSortedGroupsAndSkipMissingDownloads() {
        val comic =
            LocalComic(
                comicId = "comic",
                title = "Title",
                subtitle = "",
                tags = emptyList(),
                directory = "comic",
                cover = "",
                comicType = 1,
                downloadedChapters = listOf("a", "b", "c", "d"),
                createdAt = 0,
                chapters =
                    JsonObject(
                        linkedMapOf(
                            "A" to JsonObject(linkedMapOf("a" to JsonPrimitive("1"), "b" to JsonPrimitive("2"))),
                            "missing" to JsonPrimitive("Not downloaded"),
                            "B" to JsonObject(linkedMapOf("c" to JsonPrimitive("3"), "d" to JsonPrimitive("4"))),
                        ),
                    ),
            )
        val groups = comic.sourceChapterGroups()
        val preference =
            null
                .withGroupOrder(groups, 0, ChapterOrderMode.Manual, listOf("b", "a"))
                .withGroupOrder(groups, 2, ChapterOrderMode.Manual, listOf("d", "c"))
        val entries =
            comic.availableChapterGroups(preference).flatMap { group ->
                group.chapters.map { it.id to it.title }
            }
        assertEquals(listOf("b", "a", "d", "c"), entries.map { it.first })
        assertEquals("d", readerChapterTarget(entries, "a", ReaderNavigationDirection.Next)?.first)
        assertEquals("a", readerChapterTarget(entries, "d", ReaderNavigationDirection.Previous)?.first)
        assertEquals(
            listOf(
                ReaderAdjacentChapterPrefetchTarget("b", ReaderNavigationDirection.Previous),
                ReaderAdjacentChapterPrefetchTarget("d", ReaderNavigationDirection.Next),
            ),
            readerAdjacentChapterPrefetchTargets(entries, "a", ReaderPreloadScope.PreviousAndNextChapters),
        )
    }
}
