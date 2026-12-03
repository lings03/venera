package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppJson
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReadingStatisticsTest {
    private fun database() = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabaseSchema))

    private fun entry(
        day: String,
        comic: String = "c1",
        duration: Long = 60_000,
        pages: Int = 1,
        lastRead: Long = 1,
        title: String = "Title $comic",
        cover: String = "",
    ) = ReadingStatEntry(day, comic, "source", title, cover, duration, pages, lastRead)

    @Test
    fun repeatedBatchesAccumulateIntoOneRow() {
        database().use { database ->
            val stats = database.readingStats
            stats.add(listOf(entry("2026-11-15", duration = 30_000, pages = 3, lastRead = 10, cover = "cover-a")))
            stats.add(listOf(entry("2026-11-15", duration = 45_000, pages = 2, lastRead = 20, title = "Renamed")))
            stats.add(listOf(entry("2026-11-16", duration = 5_000, pages = 0, lastRead = 30)))

            val rows = stats.allNow()
            assertEquals(2, rows.size)
            val first = rows.first()
            assertEquals(75_000L, first.durationMs)
            assertEquals(5, first.pagesRead)
            assertEquals(20L, first.lastReadTime)
            assertEquals("Renamed", first.title)
            // An empty cover in a later batch keeps the stored one.
            assertEquals("cover-a", first.cover)
        }
    }

    @Test
    fun clearDeletesRowsAndRemembersWhen() {
        database().use { database ->
            val stats = database.readingStats
            stats.add(listOf(entry("2026-11-15")))
            stats.clear(now = 500)
            assertTrue(stats.allNow().isEmpty())
            assertEquals(500L, stats.clearedAt())
            // A clock that went backwards never moves the marker back.
            stats.clear(now = 100)
            assertEquals(500L, stats.clearedAt())
        }
    }

    @Test
    fun replaceRestoresASnapshotExactly() {
        database().use { database ->
            val stats = database.readingStats
            stats.add(listOf(entry("2026-11-15", comic = "old")))
            val snapshot =
                ReadingStatisticsSnapshot(
                    clearedAt = 7,
                    entries =
                        listOf(
                            entry("2026-11-14", comic = "a", lastRead = 9, cover = "x"),
                            entry("2026-11-15", comic = "b", lastRead = 9),
                        ),
                )
            stats.replace(snapshot)
            assertEquals(snapshot, stats.snapshot())
            stats.replace(ReadingStatisticsSnapshot())
            assertEquals(ReadingStatisticsSnapshot(), stats.snapshot())
        }
    }

    @Test
    fun syncMergeTakesTheLargerValuesInsteadOfAdding() {
        val local =
            ReadingStatisticsSnapshot(
                entries =
                    listOf(
                        entry("2026-11-14", "shared", duration = 600_000, pages = 20, lastRead = 100, title = "Old"),
                        entry("2026-11-14", "local-only", duration = 60_000, lastRead = 90),
                    ),
            )
        val remote =
            ReadingStatisticsSnapshot(
                entries =
                    listOf(
                        entry("2026-11-14", "shared", duration = 900_000, pages = 12, lastRead = 200, title = "New"),
                        entry("2026-11-15", "remote-only", duration = 120_000, lastRead = 210),
                    ),
            )

        val merged = mergeReadingStatistics(local, remote)

        val shared = merged.entries.single { it.comicId == "shared" }
        assertEquals(900_000L, shared.durationMs)
        assertEquals(20, shared.pagesRead)
        assertEquals(200L, shared.lastReadTime)
        assertEquals("New", shared.title)
        assertEquals(listOf("local-only", "shared", "remote-only"), merged.entries.map { it.comicId })
        // Merging is idempotent and symmetric, so repeated syncs settle instead of growing.
        assertEquals(merged, mergeReadingStatistics(merged, remote))
        assertEquals(merged, mergeReadingStatistics(remote, local))
    }

    @Test
    fun syncMergeKeepsAClearFromEitherDevice() {
        val local =
            ReadingStatisticsSnapshot(clearedAt = 150, entries = listOf(entry("2026-11-15", "new", lastRead = 160)))
        val remote =
            ReadingStatisticsSnapshot(
                entries =
                    listOf(
                        entry("2026-11-14", "before", lastRead = 100),
                        entry("2026-11-15", "after", lastRead = 170),
                    ),
            )
        val merged = mergeReadingStatistics(local, remote)
        assertEquals(150L, merged.clearedAt)
        assertEquals(listOf("after", "new"), merged.entries.map { it.comicId })
    }

    @Test
    fun incomingSectionIsIgnoredWhenOmittedOrExcluded() {
        val current = ReadingStatisticsSnapshot(entries = listOf(entry("2026-11-15", "mine")))
        val incoming = ReadingStatisticsSnapshot(entries = listOf(entry("2026-11-15", "theirs")))
        assertNull(incomingReadingStatistics(null, current, excluded = false, exact = false))
        assertNull(incomingReadingStatistics(incoming, current, excluded = true, exact = false))
        assertNull(incomingReadingStatistics(current, current, excluded = false, exact = false))
        assertEquals(
            listOf("mine", "theirs"),
            incomingReadingStatistics(incoming, current, excluded = false, exact = false)?.entries?.map { it.comicId },
        )
        // A rollback restores the local copy as it was, even when statistics are excluded.
        assertEquals(incoming, incomingReadingStatistics(incoming, current, excluded = true, exact = true))
    }

    @Test
    fun snapshotSectionRoundTripsThroughJson() {
        val snapshot = ReadingStatisticsSnapshot(3, listOf(entry("2026-11-15", cover = "c")))
        val json = AppJson.encodeToString(ReadingStatisticsSnapshot.serializer(), snapshot)
        assertEquals(snapshot, AppJson.decodeFromString(ReadingStatisticsSnapshot.serializer(), json))
    }

    @Test
    fun weekIsMondayToSundayWithTodayAndFutureMarked() {
        // 2026-11-15 is a Sunday; 2026-11-11 a Wednesday.
        val wednesday = LocalDate(2026, 11, 11)
        val entries =
            listOf(
                entry("2026-11-09", "a", duration = 10 * 60_000L, lastRead = 1),
                entry("2026-11-11", "a", duration = 20 * 60_000L, lastRead = 3),
                entry("2026-11-11", "b", duration = 40 * 60_000L, lastRead = 2),
                entry("2026-11-08", "c", duration = 99 * 60_000L, lastRead = 4),
            )
        val summary = summarizeReadingStats(entries, ReadingStatsRange.Week, wednesday)
        assertEquals(LocalDate(2026, 11, 9), summary.start)
        assertEquals(LocalDate(2026, 11, 15), summary.end)
        assertEquals(70 * 60_000L, summary.totalMs)
        // Three days of the week have passed.
        assertEquals(70 * 60_000L / 3, summary.dailyAverageMs)
        assertEquals(7, summary.periods.size)
        assertEquals(listOf(false, false, true, false, false, false, false), summary.periods.map { it.isCurrent })
        assertEquals(4, summary.periods.count { it.isFuture })
        assertEquals(listOf("b" to 40L, "a" to 30L), summary.comics.map { it.comicId to it.durationMs / 60_000L })
        assertEquals(1, summary.streakDays)
    }

    @Test
    fun monthYearAndAllTimeRanges() {
        val today = LocalDate(2026, 11, 15)
        val entries =
            listOf(
                entry("2025-12-31", "a", duration = 60_000, lastRead = 1),
                entry("2026-02-10", "a", duration = 120_000, lastRead = 2),
                entry("2026-11-01", "b", duration = 180_000, lastRead = 3),
                entry("2026-11-14", "b", duration = 240_000, lastRead = 4),
                entry("2026-11-15", "c", duration = 300_000, lastRead = 5),
                entry("not-a-day", "x", duration = 1_000_000, lastRead = 6),
            )
        val month = summarizeReadingStats(entries, ReadingStatsRange.Month, today)
        assertEquals(30, month.periods.size)
        assertEquals(720_000L, month.totalMs)
        assertEquals(720_000L / 15, month.dailyAverageMs)
        assertEquals(2, month.streakDays)

        val year = summarizeReadingStats(entries, ReadingStatsRange.Year, today)
        assertEquals(365, year.periods.size)
        assertEquals(840_000L, year.totalMs)

        val all = summarizeReadingStats(entries, ReadingStatsRange.All, today)
        assertEquals(LocalDate(2025, 12, 31), all.start)
        assertEquals(900_000L, all.totalMs)
        assertEquals(12, all.periods.size)
        assertEquals(LocalDate(2025, 12, 1), all.periods.first().start)
        assertEquals(60_000L, all.periods.first().durationMs)
        assertEquals(720_000L, all.periods.last().durationMs)
        assertTrue(all.periods.last().isCurrent)
        assertEquals(listOf("b", "c", "a"), all.comics.map { it.comicId })
    }

    @Test
    fun streakContinuesFromYesterdayUntilTodayIsRead() {
        val today = LocalDate(2026, 11, 15)
        val days = mapOf(LocalDate(2026, 11, 14) to 1L, LocalDate(2026, 11, 13) to 1L, LocalDate(2026, 11, 11) to 1L)
        assertEquals(2, readingStreak(days, today))
        assertEquals(0, readingStreak(emptyMap(), today))
    }
}
