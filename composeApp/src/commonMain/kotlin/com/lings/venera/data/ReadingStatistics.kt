package com.lings.venera.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.lings.venera.data.db.Reading_stat
import com.lings.venera.data.db.VeneraDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

/**
 * Reading time of one comic on one local day (`yyyy-MM-dd`). As a write it is the amount to add;
 * as stored or synced it is the running total.
 */
@Serializable
data class ReadingStatEntry(
    val day: String,
    val comicId: String,
    val sourceKey: String,
    val title: String,
    val cover: String = "",
    val durationMs: Long = 0,
    val pagesRead: Int = 0,
    val lastReadTime: Long = 0,
) {
    internal val key: Triple<String, String, String> get() = Triple(day, comicId, sourceKey)
}

/**
 * The statistics section of a sync snapshot. [clearedAt] travels with it so that clearing on one
 * device is not undone by a peer that still has the old rows.
 */
@Serializable
data class ReadingStatisticsSnapshot(
    val clearedAt: Long = 0,
    val entries: List<ReadingStatEntry> = emptyList(),
)

class ReadingStatisticsRepository(
    private val database: VeneraDatabase,
) {
    val entries: Flow<List<ReadingStatEntry>> =
        database.readingStatsQueries
            .selectAllReadingStats()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(Reading_stat::toModel) }
            .flowOn(Dispatchers.Default)

    fun allNow(): List<ReadingStatEntry> =
        database.readingStatsQueries
            .selectAllReadingStats()
            .executeAsList()
            .map(Reading_stat::toModel)

    /** Adds each entry's duration and pages to its stored row, creating the row when missing. */
    fun add(entries: List<ReadingStatEntry>) {
        if (entries.isEmpty()) return
        val queries = database.readingStatsQueries
        database.transaction {
            entries.forEach { entry ->
                queries.insertReadingStatIfMissing(entry.day, entry.comicId, entry.sourceKey, entry.title, entry.cover)
                queries.addReadingTime(
                    title = entry.title,
                    cover = entry.cover,
                    durationMs = entry.durationMs,
                    pagesRead = entry.pagesRead.toLong(),
                    lastReadTime = entry.lastReadTime,
                    day = entry.day,
                    comicId = entry.comicId,
                    sourceKey = entry.sourceKey,
                )
            }
        }
    }

    fun clearedAt(): Long =
        database.metadataQueries
            .selectMetadata(CLEARED_AT_KEY)
            .executeAsOneOrNull()
            ?.toLongOrNull() ?: 0L

    /** Deletes every row and remembers when, so a sync peer's older rows stay deleted too. */
    fun clear(now: Long) {
        database.transaction {
            database.readingStatsQueries.clearReadingStats()
            database.metadataQueries.upsertMetadata(CLEARED_AT_KEY, maxOf(clearedAt(), now).toString())
        }
    }

    fun snapshot(): ReadingStatisticsSnapshot = ReadingStatisticsSnapshot(clearedAt(), allNow())

    /** Replaces the stored statistics exactly; callers merge first when that is what they want. */
    fun replace(snapshot: ReadingStatisticsSnapshot) {
        val queries = database.readingStatsQueries
        database.transaction {
            queries.clearReadingStats()
            snapshot.entries.forEach { entry ->
                queries.insertReadingStatIfMissing(entry.day, entry.comicId, entry.sourceKey, entry.title, entry.cover)
                queries.mergeReadingStat(
                    lastReadTime = entry.lastReadTime,
                    title = entry.title,
                    cover = entry.cover,
                    durationMs = entry.durationMs,
                    pagesRead = entry.pagesRead.toLong(),
                    day = entry.day,
                    comicId = entry.comicId,
                    sourceKey = entry.sourceKey,
                )
            }
            if (snapshot.clearedAt > 0) {
                database.metadataQueries.upsertMetadata(CLEARED_AT_KEY, snapshot.clearedAt.toString())
            } else {
                database.metadataQueries.deleteMetadata(CLEARED_AT_KEY)
            }
        }
    }

    private companion object {
        const val CLEARED_AT_KEY = "reading_stats_cleared_at"
    }
}

/**
 * Combines two devices' statistics. A row both devices hold describes the same reading, so the
 * larger duration and page count win rather than their sum. Rows last read before either side was
 * cleared are dropped.
 */
internal fun mergeReadingStatistics(
    local: ReadingStatisticsSnapshot,
    remote: ReadingStatisticsSnapshot,
): ReadingStatisticsSnapshot {
    val clearedAt = maxOf(local.clearedAt, remote.clearedAt)
    val merged = LinkedHashMap<Triple<String, String, String>, ReadingStatEntry>()
    (local.entries + remote.entries)
        .filter { entry -> clearedAt == 0L || entry.lastReadTime > clearedAt }
        .forEach { entry -> merged[entry.key] = merged[entry.key]?.mergedWith(entry) ?: entry }
    return ReadingStatisticsSnapshot(clearedAt, merged.values.sortedWith(STORED_ORDER))
}

private fun ReadingStatEntry.mergedWith(other: ReadingStatEntry): ReadingStatEntry {
    val newer = if (other.lastReadTime > lastReadTime) other else this
    val older = if (newer === other) this else other
    return copy(
        title = newer.title,
        cover = newer.cover.ifBlank { older.cover },
        durationMs = maxOf(durationMs, other.durationMs),
        pagesRead = maxOf(pagesRead, other.pagesRead),
        lastReadTime = maxOf(lastReadTime, other.lastReadTime),
    )
}

// Matches selectAllReadingStats, so a merged snapshot compares equal to what is read back.
private val STORED_ORDER =
    compareBy<ReadingStatEntry>({ it.day }, { it.sourceKey }, { it.comicId })

private fun Reading_stat.toModel(): ReadingStatEntry =
    ReadingStatEntry(
        day = day,
        comicId = comic_id,
        sourceKey = source_key,
        title = title,
        cover = cover,
        durationMs = duration_ms,
        pagesRead = pages_read.toInt(),
        lastReadTime = last_read_time,
    )
