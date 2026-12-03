package com.lings.venera.settings

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * One remembered search. [sourceKey] null means the aggregated search; [options] are the option
 * values that were selected for that source when the search ran.
 */
data class SearchHistoryEntry(
    val keyword: String,
    val sourceKey: String? = null,
    val options: List<String> = emptyList(),
    val time: Long = 0L,
) {
    /** Identity for dedupe: the same keyword searched in a different place is a different entry. */
    val identity: Triple<String, String?, List<String>> get() = Triple(keyword, sourceKey, options)
}

object SearchHistoryCodec {
    const val LEGACY_KEY = "searchHistory"
    const val ENTRIES_KEY = "searchHistoryEntries"
    const val LIMIT = 50

    /** Newest first, deduped on (keyword, source, options), capped at [LIMIT]. */
    fun normalize(entries: List<SearchHistoryEntry>): List<SearchHistoryEntry> =
        entries
            .filter { it.keyword.isNotBlank() }
            .distinctBy { it.identity }
            .take(LIMIT)

    /** Puts [entry] in front, replacing any entry with the same identity. */
    fun add(current: List<SearchHistoryEntry>, entry: SearchHistoryEntry): List<SearchHistoryEntry> =
        normalize(listOf(entry) + current.filterNot { it.identity == entry.identity })

    /** Legacy keyword list: distinct keywords in entry order. */
    fun keywords(entries: List<SearchHistoryEntry>): List<String> = entries.map { it.keyword }.distinct()

    fun legacyArray(entries: List<SearchHistoryEntry>): JsonArray = JsonArray(keywords(entries).map(::JsonPrimitive))

    fun entriesArray(entries: List<SearchHistoryEntry>): JsonArray = JsonArray(entries.map(::encode))

    private fun encode(entry: SearchHistoryEntry): JsonObject =
        buildJsonObject {
            put("keyword", entry.keyword)
            entry.sourceKey?.let { put("sourceKey", it) }
            put("options", JsonArray(entry.options.map(::JsonPrimitive)))
            put("time", entry.time)
        }

    private fun decode(element: JsonElement): SearchHistoryEntry? {
        val obj = element as? JsonObject ?: return null
        val keyword = (obj["keyword"] as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content?.trim()
        if (keyword.isNullOrEmpty()) return null
        val sourceKey =
            (obj["sourceKey"] as? JsonPrimitive)
                ?.takeIf(JsonPrimitive::isString)
                ?.contentOrNull
                ?.takeIf(String::isNotBlank)
        val options =
            (obj["options"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content }
                .orEmpty()
        val time = (obj["time"] as? JsonPrimitive)?.longOrNull ?: 0L
        return SearchHistoryEntry(keyword, sourceKey, options, time)
    }

    /**
     * Reads history from a JSON object holding the legacy and/or structured arrays. Returns null
     * when neither is a usable array (so callers keep their current value).
     *
     * An older build edits only the legacy list and leaves the structured one stale. When the two
     * disagree on keywords, the legacy list wins: its order and membership are kept and each
     * keyword takes its newest structured entry, or becomes an aggregated entry without options.
     */
    fun read(root: JsonObject): List<SearchHistoryEntry>? {
        val legacy =
            (root[LEGACY_KEY] as? JsonArray)?.mapNotNull {
                (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
            }
        val structured = (root[ENTRIES_KEY] as? JsonArray)?.mapNotNull(::decode)?.let(::normalize)
        if (structured == null) return legacy?.let(::fromLegacy)
        if (legacy == null || keywords(structured) == legacy.distinct()) return structured
        val byKeyword = structured.groupBy { it.keyword }
        return normalize(
            legacy.distinct().flatMap { keyword -> byKeyword[keyword] ?: listOf(SearchHistoryEntry(keyword)) },
        )
    }

    fun fromLegacy(keywords: List<String>): List<SearchHistoryEntry> =
        normalize(keywords.map { SearchHistoryEntry(it.trim()) })
}
