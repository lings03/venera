package com.lings.venera.settings

import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters.ChapterGroup
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.LocalComic
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Only presentation and navigation order is changed; source chapters and their IDs remain untouched. */
@Serializable
data class ChapterOrderPreference(
    val groupTitles: List<String> = emptyList(),
    val groups: Map<String, ChapterGroupOrder> = emptyMap(),
)

@Serializable
data class ChapterGroupOrder(
    val mode: String = ChapterOrderMode.Manual.storageValue,
    val chapterIds: List<String> = emptyList(),
    // Ambiguous, repeated group names require an exact snapshot before an old order can be reused.
    val sourceChapters: List<ComicChapter> = emptyList(),
)

enum class ChapterOrderMode(
    val storageValue: String,
) {
    Default("default"),
    Manual("manual"),
    NaturalAscending("naturalAscending"),
    NaturalDescending("naturalDescending"),
}

internal fun chapterOrderKey(comicId: String, sourceKey: String): String =
    JsonArray(listOf(JsonPrimitive(sourceKey), JsonPrimitive(comicId))).toString()

private fun chapterGroupOrderKey(index: Int, title: String): String =
    JsonArray(listOf(JsonPrimitive(index), JsonPrimitive(title))).toString()

internal fun AppSettings.chapterOrderFor(comicId: String, sourceKey: String): ChapterOrderPreference? =
    chapterOrders[chapterOrderKey(comicId, sourceKey)]

internal fun AppSettings.withChapterOrder(
    comicId: String,
    sourceKey: String,
    preference: ChapterOrderPreference,
): AppSettings {
    val key = chapterOrderKey(comicId, sourceKey)
    val updated = if (preference.groups.isEmpty()) chapterOrders - key else chapterOrders + (key to preference)
    return copy(chapterOrders = updated)
}

internal fun ChapterOrderPreference?.groupOrder(
    sourceGroups: List<ChapterGroup>,
    index: Int,
): ChapterGroupOrder? {
    val group = sourceGroups.getOrNull(index) ?: return null
    if (this == null) return null
    val wasUnique = groupTitles.count { it == group.title } == 1
    val uniqueTitle = wasUnique && sourceGroups.count { it.title == group.title } == 1
    val savedIndex = if (uniqueTitle) groupTitles.indexOf(group.title) else index
    if (!uniqueTitle && groupTitles != sourceGroups.map(ChapterGroup::title)) return null
    val order = groups[chapterGroupOrderKey(savedIndex, group.title)] ?: return null
    if (!uniqueTitle && order.sourceChapters != group.chapters) return null
    return order.takeIf { candidate ->
        ChapterOrderMode.entries.any { it != ChapterOrderMode.Default && it.storageValue == candidate.mode }
    }
}

internal fun ChapterOrderPreference?.withGroupOrder(
    sourceGroups: List<ChapterGroup>,
    index: Int,
    mode: ChapterOrderMode,
    chapterIds: List<String> = emptyList(),
): ChapterOrderPreference {
    val group = sourceGroups.getOrNull(index) ?: return this ?: ChapterOrderPreference()
    val titles = sourceGroups.map(ChapterGroup::title)
    val retained =
        sourceGroups
            .mapIndexedNotNull { currentIndex, currentGroup ->
                groupOrder(sourceGroups, currentIndex)?.let { order ->
                    val currentKey = chapterGroupOrderKey(currentIndex, currentGroup.title)
                    currentKey to order
                }
            }.toMap()
    val key = chapterGroupOrderKey(index, group.title)
    val sourceSnapshot = if (titles.count { it == group.title } > 1) group.chapters else emptyList()
    val updated =
        if (mode == ChapterOrderMode.Default) {
            retained - key
        } else {
            retained +
                (
                    key to
                        ChapterGroupOrder(
                            mode = mode.storageValue,
                            chapterIds = chapterIds.distinct(),
                            sourceChapters = sourceSnapshot,
                        )
                )
        }
    return ChapterOrderPreference(titles, updated)
}

internal fun resolveChapterGroups(
    sourceGroups: List<ChapterGroup>,
    preference: ChapterOrderPreference?,
    reverseDefaultForDisplay: Boolean = false,
): List<ChapterGroup> =
    sourceGroups.mapIndexed { index, group ->
        val order = preference.groupOrder(sourceGroups, index)
        val chapters =
            when (order?.mode) {
                ChapterOrderMode.Manual.storageValue -> {
                    val ranks =
                        order.chapterIds
                            .distinct()
                            .withIndex()
                            .associate { it.value to it.index }
                    group.chapters
                        .withIndex()
                        .sortedWith(
                            compareBy<IndexedValue<ComicChapter>> { ranks[it.value.id] ?: Int.MAX_VALUE }
                                .thenBy { it.index },
                        ).map { it.value }
                }

                ChapterOrderMode.NaturalAscending.storageValue,
                ChapterOrderMode.NaturalDescending.storageValue,
                -> {
                    val descending = order.mode == ChapterOrderMode.NaturalDescending.storageValue
                    group.chapters
                        .withIndex()
                        .sortedWith { first, second ->
                            val compared =
                                if (descending) {
                                    naturalChapterCompare(second.value.title, first.value.title)
                                } else {
                                    naturalChapterCompare(first.value.title, second.value.title)
                                }
                            if (compared == 0) first.index.compareTo(second.index) else compared
                        }.map { it.value }
                }

                else -> {
                    if (reverseDefaultForDisplay) group.chapters.reversed() else group.chapters
                }
            }
        group.copy(chapters = chapters)
    }

internal fun orderedDownloadChapterIds(
    sourceGroups: List<ChapterGroup>,
    preference: ChapterOrderPreference?,
    selectedChapterIds: Set<String>,
): List<String> =
    resolveChapterGroups(sourceGroups, preference)
        .flatMap { it.chapters }
        .map(ComicChapter::id)
        .filter { it in selectedChapterIds }
        .distinct()

/** Local imports may interleave named groups and flat entries; keep their original iteration order. */
internal fun LocalComic.sourceChapterGroups(): List<ChapterGroup> =
    buildList {
        var flat = mutableListOf<ComicChapter>()

        fun flushFlat() {
            if (flat.isNotEmpty()) {
                add(ChapterGroup("", flat.toList()))
                flat = mutableListOf()
            }
        }
        chapters.forEach { (key, value) ->
            if (value is JsonObject) {
                flushFlat()
                val members =
                    value.map { (id, title) ->
                        ComicChapter(id, (title as? JsonPrimitive)?.contentOrNull ?: id, key)
                    }
                add(ChapterGroup(key, members))
            } else {
                flat += ComicChapter(key, (value as? JsonPrimitive)?.contentOrNull ?: key)
            }
        }
        flushFlat()
    }

internal fun LocalComic.availableChapterGroups(
    preference: ChapterOrderPreference?,
    reverseDefaultForDisplay: Boolean = false,
): List<ChapterGroup> {
    val downloaded = downloadedChapters.toSet()
    return resolveChapterGroups(sourceChapterGroups(), preference, reverseDefaultForDisplay).map { group ->
        group.copy(chapters = group.chapters.filter { downloaded.isEmpty() || it.id in downloaded })
    }
}

/** Arabic numeric segments compare by decimal value without floating-point overflow or locale dependence. */
internal fun naturalChapterCompare(first: String, second: String): Int {
    val a = chapterTitleTokens(first)
    val b = chapterTitleTokens(second)
    for (index in 0 until minOf(a.size, b.size)) {
        val left = a[index]
        val right = b[index]
        val compared =
            if (left.firstOrNull()?.isDigit() == true && right.firstOrNull()?.isDigit() == true) {
                compareChapterNumbers(left, right)
            } else {
                left.compareTo(right)
            }
        if (compared != 0) return compared
    }
    return a.size.compareTo(b.size)
}

private val chapterTokenPattern = Regex("[0-9]+(?:\\.[0-9]+)?|[^0-9]+")

private fun chapterTitleTokens(title: String): List<String> =
    chapterTokenPattern.findAll(title.lowercase()).map { it.value }.toList()

private fun compareChapterNumbers(first: String, second: String): Int {
    val leftWhole = first.substringBefore('.').trimStart('0').ifEmpty { "0" }
    val rightWhole = second.substringBefore('.').trimStart('0').ifEmpty { "0" }
    val length = leftWhole.length.compareTo(rightWhole.length)
    if (length != 0) return length
    val whole = leftWhole.compareTo(rightWhole)
    if (whole != 0) return whole
    val leftFraction = first.substringAfter('.', "").trimEnd('0')
    val rightFraction = second.substringAfter('.', "").trimEnd('0')
    val width = maxOf(leftFraction.length, rightFraction.length)
    return leftFraction.padEnd(width, '0').compareTo(rightFraction.padEnd(width, '0'))
}

internal data class ChapterReadingStart(
    val chapterId: String? = null,
    val pageIndex: Int = 0,
    val unavailableHistory: Boolean = false,
)

/** A missing stable ID is never reinterpreted as an index or resumed at another chapter's page. */
internal fun chapterReadingStart(
    sourceGroups: List<ChapterGroup>,
    preference: ChapterOrderPreference?,
    history: HistoryItem?,
    availableChapterIds: Set<String>? = null,
    legacyChapterIds: List<String> = sourceGroups.flatMap { it.chapters }.map(ComicChapter::id),
): ChapterReadingStart {
    val orderedIds =
        resolveChapterGroups(sourceGroups, preference)
            .flatMap { it.chapters }
            .map(ComicChapter::id)
            .filter { availableChapterIds == null || it in availableChapterIds }
    if (history == null) {
        return if (orderedIds.isEmpty() && sourceGroups.any { it.chapters.isNotEmpty() }) {
            ChapterReadingStart(unavailableHistory = true)
        } else {
            ChapterReadingStart(orderedIds.firstOrNull())
        }
    }
    val savedId = history.chapterId
    if (sourceGroups.all { it.chapters.isEmpty() } && savedId.isNullOrBlank()) {
        return ChapterReadingStart(pageIndex = history.pageIndex)
    }
    val id = if (savedId != null) savedId else legacyChapterIds.getOrNull(history.chapterIndex)
    return if (id != null && id in orderedIds) {
        ChapterReadingStart(id, history.pageIndex)
    } else {
        ChapterReadingStart(unavailableHistory = true)
    }
}

internal fun LocalComic.chapterReadingStart(
    preference: ChapterOrderPreference?,
    history: HistoryItem?,
): ChapterReadingStart =
    chapterReadingStart(
        sourceChapterGroups(),
        preference,
        history,
        downloadedChapters.takeIf { it.isNotEmpty() }?.toSet(),
        // Legacy local history used raw JSON entry order, before group-aware presentation existed.
        chapters.flatMap { (id, value) -> if (value is JsonObject) value.keys.toList() else listOf(id) },
    )
