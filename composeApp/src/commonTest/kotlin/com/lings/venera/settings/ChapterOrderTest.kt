package com.lings.venera.settings

import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters.ChapterGroup
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.LocalComic
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChapterOrderTest {
    private val source = listOf(group("", "a" to "Chapter 1", "c" to "Chapter 10", "b" to "Chapter 2"))

    @Test
    fun manualOrderReconcilesByIdWithoutMutatingSource() {
        val preference = order(source, listOf("b", "a", "a", "missing", "c"))
        assertEquals(listOf("b", "a", "c"), ids(resolveChapterGroups(source, preference)))
        assertEquals(listOf("a", "c", "b"), ids(source))
        val refreshed = listOf(group("", "new" to "New", "a" to "Renamed", "b" to "Renamed too"))
        assertEquals(listOf("b", "a", "new"), ids(resolveChapterGroups(refreshed, preference)))
    }

    @Test
    fun naturalSortHandlesDecimalsLeadingZerosHugeNumbersChineseAndStableTies() {
        val chapters =
            listOf(group("", "10" to "第10话", "02" to "第02话", "2.5" to "第2.5话", "2" to "第2话", "2.0" to "第2.0话"))
        val ascending = null.withGroupOrder(chapters, 0, ChapterOrderMode.NaturalAscending)
        val descending = null.withGroupOrder(chapters, 0, ChapterOrderMode.NaturalDescending)
        assertEquals(listOf("02", "2", "2.0", "2.5", "10"), ids(resolveChapterGroups(chapters, ascending)))
        assertEquals(listOf("10", "2.5", "02", "2", "2.0"), ids(resolveChapterGroups(chapters, descending)))
        assertEquals(0, naturalChapterCompare("Chapter 0002.000", "chapter 2"))
        assertEquals(-1, naturalChapterCompare("99999999999999999999999", "100000000000000000000000").sign())
        assertEquals(-1, naturalChapterCompare("第2.09话", "第2.1话").sign())
        val specials = listOf(group("", "x" to "番外", "y" to "番外", "z" to "序章", "n" to "第2话"))
        val specialOrder = null.withGroupOrder(specials, 0, ChapterOrderMode.NaturalDescending)
        val ordered = ids(resolveChapterGroups(specials, specialOrder))
        assertEquals(listOf("x", "y"), ordered.filter { it == "x" || it == "y" })
    }

    @Test
    fun numericModeIncludesNewChaptersInTheirNaturalPosition() {
        val preference = null.withGroupOrder(source, 0, ChapterOrderMode.NaturalAscending)
        val refreshed =
            listOf(source.single().copy(chapters = source.single().chapters + ComicChapter("d", "Chapter 3")))
        assertEquals(listOf("a", "b", "d", "c"), ids(resolveChapterGroups(refreshed, preference)))
    }

    @Test
    fun uniqueGroupsNeverMixAndKeepTheirIdentityWhenOtherGroupsChange() {
        val groups = listOf(group("A", "a" to "A1", "b" to "A2"), group("B", "a" to "B1", "b" to "B2"))
        val preference = order(groups, listOf("b", "a"))
        assertEquals(
            listOf(listOf("b", "a"), listOf("a", "b")),
            resolveChapterGroups(groups, preference).map {
                it.chapters.map(ComicChapter::id)
            },
        )
        assertEquals(listOf("a", "b", "b", "a"), ids(resolveChapterGroups(groups.reversed(), preference)))
        val inserted = listOf(group("new", "x" to "X")) + groups
        assertEquals(listOf("x", "b", "a", "a", "b"), ids(resolveChapterGroups(inserted, preference)))
        val edited = preference.withGroupOrder(inserted, 0, ChapterOrderMode.NaturalAscending)
        assertEquals(listOf("x", "b", "a", "a", "b"), ids(resolveChapterGroups(inserted, edited)))
        assertEquals(listOf("b", "a"), ids(resolveChapterGroups(groups.take(1), preference)))
    }

    @Test
    fun repeatedAndEmptyTitlesCannotReuseAnOrderForAnotherGroup() {
        listOf("same", "").forEach { title ->
            val groups = listOf(group(title, "a" to "A", "b" to "B"), group(title, "a" to "C", "b" to "D"))
            val preference = order(groups, listOf("b", "a"))
            assertEquals(
                listOf("b", "a"),
                resolveChapterGroups(groups, preference).first().chapters.map(ComicChapter::id),
            )
            assertEquals(groups.reversed(), resolveChapterGroups(groups.reversed(), preference))
            val added = listOf(group(title, "a" to "E", "b" to "F")) + groups
            assertEquals(added, resolveChapterGroups(added, preference))
        }
    }

    @Test
    fun keysDoNotCollideAndResetOnlyRemovesTheSelectedComic() {
        assertNotEquals(chapterOrderKey("a:b", "c"), chapterOrderKey("a", "b:c"))
        assertNotEquals(chapterOrderKey("a\"],x", "b"), chapterOrderKey("a", "\"],x:b"))
        val preference = order(source, listOf("b", "a", "c"))
        val settings =
            AppSettings()
                .withChapterOrder(
                    "comic",
                    "source",
                    preference,
                ).withChapterOrder("other", "source", preference)
        val reset = settings.withChapterOrder("comic", "source", ChapterOrderPreference())
        assertNull(reset.chapterOrderFor("comic", "source"))
        assertEquals(preference, reset.chapterOrderFor("other", "source"))
    }

    @Test
    fun defaultResetAndUnknownModesPreserveLegacyDisplayOnlyReversal() {
        val preference = order(source, listOf("b", "a", "c"))
        assertEquals(
            listOf("b", "a", "c"),
            ids(resolveChapterGroups(source, preference, reverseDefaultForDisplay = true)),
        )
        val reset = preference.withGroupOrder(source, 0, ChapterOrderMode.Default)
        assertEquals(listOf("a", "c", "b"), ids(resolveChapterGroups(source, reset)))
        assertEquals(listOf("b", "c", "a"), ids(resolveChapterGroups(source, reset, reverseDefaultForDisplay = true)))
        val unknown = preference.copy(groups = preference.groups.mapValues { it.value.copy(mode = "future") })
        assertEquals(source, resolveChapterGroups(source, unknown))
    }

    @Test
    fun downloadAndLocalReadingUseSameIdsAndOrderWhileMissingFilesAreExcluded() {
        val groups = listOf(group("A", "a" to "1", "b" to "2", "c" to "3"), group("B", "d" to "4"))
        val preference = order(groups, listOf("c", "b", "a"))
        val comic =
            LocalComic(
                comicId = "comic",
                title = "Title",
                subtitle = "",
                tags = emptyList(),
                directory = "comic",
                cover = "",
                comicType = 1,
                downloadedChapters = listOf("a", "c", "d"),
                createdAt = 0,
                sourceKey = "source",
                chapters =
                    JsonObject(
                        groups.associate {
                            it.title to
                                JsonObject(it.chapters.associate { it.id to JsonPrimitive(it.title) })
                        },
                    ),
            )
        val selected = setOf("a", "c", "d", "removed")
        assertEquals(listOf("c", "a", "d"), orderedDownloadChapterIds(groups, preference, selected))
        assertEquals(listOf("c", "a", "d"), ids(comic.availableChapterGroups(preference)))
        assertEquals(listOf("A", "B"), comic.availableChapterGroups(preference).map(ChapterGroup::title))
        assertEquals(listOf("a", "b", "c", "d"), ids(comic.sourceChapterGroups()))
        assertEquals(emptyList(), orderedDownloadChapterIds(groups, preference, setOf("removed")))
    }

    @Test
    fun resumeUsesStableIdsThenLegacyOriginalIndexAndOnlyStartsFreshWithoutHistory() {
        val preference = order(source, listOf("b", "a", "c"))
        val history = HistoryItem("comic", "source", "Title", "", updatedAt = 0, chapterIndex = 1, pageIndex = 7)
        assertEquals(ChapterReadingStart("b", 0), chapterReadingStart(source, preference, null))
        assertEquals(ChapterReadingStart("c", 7), chapterReadingStart(source, preference, history))
        assertEquals(
            ChapterReadingStart("a", 7),
            chapterReadingStart(source, preference, history.copy(chapterId = "a")),
        )
        val removed = chapterReadingStart(source, preference, history.copy(chapterId = "removed"))
        assertTrue(removed.unavailableHistory)
        assertEquals(0, removed.pageIndex)
        assertNull(removed.chapterId)
        val notDownloaded = chapterReadingStart(source, preference, history.copy(chapterId = "a"), setOf("b", "c"))
        assertTrue(notDownloaded.unavailableHistory)
        assertEquals(0, notDownloaded.pageIndex)
        assertEquals(ChapterReadingStart("c", 0), chapterReadingStart(source, preference, null, setOf("c")))
        assertEquals(ChapterReadingStart(), chapterReadingStart(emptyList(), null, null))
        assertTrue(chapterReadingStart(source, preference, null, setOf("removed")).unavailableHistory)
    }

    @Test
    fun localResumeKeepsLegacyRawJsonIndexAndDefaultGroupOrder() {
        val comic =
            LocalComic(
                comicId = "comic",
                title = "Title",
                subtitle = "",
                tags = emptyList(),
                directory = "comic",
                cover = "",
                comicType = 1,
                downloadedChapters = listOf("a", "c"),
                createdAt = 0,
                sourceKey = "source",
                chapters =
                    JsonObject(
                        linkedMapOf(
                            "group" to JsonObject(linkedMapOf("a" to JsonPrimitive("1"), "b" to JsonPrimitive("2"))),
                            "c" to JsonPrimitive("3"),
                        ),
                    ),
            )
        val groups = comic.sourceChapterGroups()
        val preference = null.withGroupOrder(groups, 0, ChapterOrderMode.Manual, listOf("b", "a"))
        assertEquals(ChapterReadingStart("a", 0), comic.chapterReadingStart(preference, null))
        assertEquals(listOf("a", "b", "c"), ids(groups))
        val legacy = HistoryItem("comic", "source", "Title", "", updatedAt = 0, chapterIndex = 0, pageIndex = 4)
        assertEquals(ChapterReadingStart("a", 4), comic.chapterReadingStart(preference, legacy))
        assertTrue(comic.chapterReadingStart(preference, legacy.copy(chapterId = "b")).unavailableHistory)
    }

    @Test
    fun mixedLocalGroupsAndFlatRunsKeepRawDefaultOrder() {
        val comic =
            LocalComic(
                comicId = "comic",
                title = "Title",
                subtitle = "",
                tags = emptyList(),
                directory = "comic",
                cover = "",
                comicType = 1,
                downloadedChapters = emptyList(),
                createdAt = 0,
                chapters =
                    JsonObject(
                        linkedMapOf(
                            "first" to JsonPrimitive("First"),
                            "A" to JsonObject(linkedMapOf("a" to JsonPrimitive("A"))),
                            "middle" to JsonPrimitive("Middle"),
                            "middle2" to JsonPrimitive("Middle 2"),
                            "B" to JsonObject(linkedMapOf("b" to JsonPrimitive("B"))),
                            "last" to JsonPrimitive("Last"),
                        ),
                    ),
            )
        val expected = listOf("first", "a", "middle", "middle2", "b", "last")
        assertEquals(expected, ids(comic.availableChapterGroups(null)))
        assertEquals(listOf("", "A", "", "B", ""), comic.sourceChapterGroups().map(ChapterGroup::title))
        val simple =
            comic.copy(
                chapters =
                    JsonObject(
                        linkedMapOf(
                            "正篇" to JsonObject(mapOf("a" to JsonPrimitive("A"))),
                            "b" to JsonPrimitive("B"),
                        ),
                    ),
            )
        assertEquals(listOf("a", "b"), ids(simple.availableChapterGroups(null)))
    }

    private fun order(groups: List<ChapterGroup>, ids: List<String>) =
        null.withGroupOrder(
            groups,
            0,
            ChapterOrderMode.Manual,
            ids,
        )

    private fun group(title: String, vararg chapters: Pair<String, String>) =
        ChapterGroup(
            title,
            chapters.map {
                ComicChapter(it.first, it.second)
            },
        )

    private fun ids(groups: List<ChapterGroup>) = groups.flatMap { it.chapters }.map(ComicChapter::id)

    private fun Int.sign() = compareTo(0)
}
