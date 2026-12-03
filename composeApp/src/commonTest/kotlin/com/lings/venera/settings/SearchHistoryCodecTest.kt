package com.lings.venera.settings

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchHistoryCodecTest {
    private fun obj(
        legacy: List<String>? = null,
        entries: List<SearchHistoryEntry>? = null,
    ) = JsonObject(
        buildMap {
            legacy?.let { put("searchHistory", JsonArray(it.map(::JsonPrimitive))) }
            entries?.let { put("searchHistoryEntries", SearchHistoryCodec.entriesArray(it)) }
        },
    )

    @Test
    fun addDedupesOnKeywordSourceAndOptionsNewestFirst() {
        val a = SearchHistoryEntry("a", "src", listOf("1"), 1)
        val aOther = SearchHistoryEntry("a", "src", listOf("2"), 2)
        val aAll = SearchHistoryEntry("a", null, emptyList(), 3)
        var history = emptyList<SearchHistoryEntry>()
        listOf(a, aOther, aAll).forEach { history = SearchHistoryCodec.add(history, it) }
        assertEquals(listOf(aAll, aOther, a), history)
        val again = a.copy(time = 9)
        history = SearchHistoryCodec.add(history, again)
        assertEquals(listOf(again, aAll, aOther), history)
        assertEquals(listOf("a"), SearchHistoryCodec.keywords(history))
    }

    @Test
    fun historyIsLimitedToFiftyNewestEntries() {
        var history = emptyList<SearchHistoryEntry>()
        repeat(60) { history = SearchHistoryCodec.add(history, SearchHistoryEntry("k$it", time = it.toLong())) }
        assertEquals(50, history.size)
        assertEquals("k59", history.first().keyword)
        assertEquals("k10", history.last().keyword)
    }

    @Test
    fun structuredEntriesRoundTripAndLegacyListStaysReadable() {
        val entries =
            listOf(
                SearchHistoryEntry("x", "src", listOf("[\"a\"]", "b"), 5),
                SearchHistoryEntry("y", null, emptyList(), 4),
            )
        val json = obj(SearchHistoryCodec.keywords(entries), entries)
        assertEquals(entries, SearchHistoryCodec.read(json))
        assertEquals(JsonArray(listOf(JsonPrimitive("x"), JsonPrimitive("y"))), SearchHistoryCodec.legacyArray(entries))
    }

    @Test
    fun legacyOnlyDataBecomesAggregatedEntries() {
        val read = SearchHistoryCodec.read(obj(legacy = listOf("a", "b", "a")))
        assertEquals(listOf(SearchHistoryEntry("a"), SearchHistoryEntry("b")), read)
        assertNull(SearchHistoryCodec.read(JsonObject(emptyMap())))
        assertEquals(emptyList(), SearchHistoryCodec.read(obj(legacy = emptyList())))
    }

    @Test
    fun legacyListEditedByAnOlderBuildWinsOverStaleEntries() {
        val entries =
            listOf(
                SearchHistoryEntry("a", "s1", listOf("1"), 3),
                SearchHistoryEntry("b", "s2", emptyList(), 2),
                SearchHistoryEntry("c", null, emptyList(), 1),
            )
        // The old build removed "b" and searched "z".
        val read = SearchHistoryCodec.read(obj(legacy = listOf("z", "a", "c"), entries = entries))
        assertEquals(listOf(SearchHistoryEntry("z"), entries[0], entries[2]), read)
        assertEquals(emptyList(), SearchHistoryCodec.read(obj(legacy = emptyList(), entries = entries)))
    }

    @Test
    fun incomingMergePrefersEntriesAndKeepsExclusionAndClearSemantics() {
        val local = listOf(SearchHistoryEntry("local"))
        val remoteEntries = listOf(SearchHistoryEntry("r", "src", listOf("1"), 7))
        val remote = obj(listOf("r"), remoteEntries)
        assertEquals(remoteEntries, SyncExclusions.incomingSearchHistory(remote, local, ""))
        assertEquals(local, SyncExclusions.incomingSearchHistory(remote, local, "searchHistory"))
        assertEquals(local, SyncExclusions.incomingSearchHistory(JsonObject(emptyMap()), local, ""))
        assertEquals(emptyList(), SyncExclusions.incomingSearchHistory(obj(emptyList(), emptyList()), local, ""))
        // An older client only sends the keyword list.
        assertEquals(
            listOf(SearchHistoryEntry("old")),
            SyncExclusions.incomingSearchHistory(obj(listOf("old")), local, ""),
        )
    }
}
