package com.lings.venera.data

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

enum class ReadingStatsRange {
    Week,
    Month,
    Year,
    All,
}

data class ReadingDayTotal(
    val day: LocalDate,
    val durationMs: Long,
)

/** One bar or cell of the chart: a day for week, month and year; a month for all time. */
data class ReadingPeriodTotal(
    val start: LocalDate,
    val durationMs: Long,
    val isCurrent: Boolean,
    val isFuture: Boolean,
)

data class ReadingComicTotal(
    val comicId: String,
    val sourceKey: String,
    val title: String,
    val cover: String,
    val durationMs: Long,
    val pagesRead: Int,
    val lastReadTime: Long,
)

data class ReadingStatsSummary(
    val range: ReadingStatsRange,
    /** First day of the range; for all time, the first day with reading. */
    val start: LocalDate,
    /** Last day of the range, which may be after today. */
    val end: LocalDate,
    val totalMs: Long,
    /** Average over the days of the range up to today. */
    val dailyAverageMs: Long,
    /** Consecutive days with reading ending today, or yesterday when today has none yet. */
    val streakDays: Int,
    val comics: List<ReadingComicTotal>,
    val periods: List<ReadingPeriodTotal>,
) {
    val isEmpty: Boolean get() = totalMs <= 0L
}

/** Aggregates stored rows for [range] around [today]. Malformed days are ignored. */
fun summarizeReadingStats(
    entries: List<ReadingStatEntry>,
    range: ReadingStatsRange,
    today: LocalDate,
): ReadingStatsSummary {
    val dated = entries.mapNotNull { entry -> runCatching { LocalDate.parse(entry.day) }.getOrNull()?.to(entry) }
    val byDay =
        dated
            .groupBy({ it.first }, { it.second.durationMs })
            .mapValues { (_, durations) -> durations.sum() }
    val firstDay = byDay.keys.minOrNull() ?: today
    val (start, end) =
        when (range) {
            ReadingStatsRange.Week -> {
                val monday = today.minus(DatePeriod(days = today.dayOfWeek.ordinal - DayOfWeek.MONDAY.ordinal))
                monday to monday.plus(DatePeriod(days = 6))
            }

            ReadingStatsRange.Month -> {
                val first = LocalDate(today.year, today.month, 1)
                first to first.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
            }

            ReadingStatsRange.Year -> {
                LocalDate(today.year, 1, 1) to LocalDate(today.year, 12, 31)
            }

            ReadingStatsRange.All -> {
                minOf(firstDay, today) to today
            }
        }
    val inRange = dated.filter { (day, _) -> day in start..end }
    val total = inRange.sumOf { it.second.durationMs }
    val elapsedDays = (minOf(end, today).toEpochDays() - start.toEpochDays() + 1).coerceAtLeast(1)
    val comics =
        inRange
            .groupBy { (_, entry) -> entry.comicId to entry.sourceKey }
            .map { (_, pairs) ->
                val rows = pairs.map { it.second }.sortedByDescending { it.lastReadTime }
                val latest = rows.first()
                ReadingComicTotal(
                    comicId = latest.comicId,
                    sourceKey = latest.sourceKey,
                    title = latest.title,
                    cover = rows.firstOrNull { it.cover.isNotBlank() }?.cover.orEmpty(),
                    durationMs = rows.sumOf { it.durationMs },
                    pagesRead = rows.sumOf { it.pagesRead },
                    lastReadTime = latest.lastReadTime,
                )
            }.filter { it.durationMs > 0 || it.pagesRead > 0 }
            .sortedWith(compareByDescending<ReadingComicTotal> { it.durationMs }.thenByDescending { it.lastReadTime })
    return ReadingStatsSummary(
        range = range,
        start = start,
        end = end,
        totalMs = total,
        dailyAverageMs = total / elapsedDays,
        streakDays = readingStreak(byDay, today),
        comics = comics,
        periods = periods(range, start, end, today, byDay),
    )
}

internal fun readingStreak(byDay: Map<LocalDate, Long>, today: LocalDate): Int {
    fun read(day: LocalDate) = (byDay[day] ?: 0L) > 0L
    var day = if (read(today)) today else today.minus(DatePeriod(days = 1))
    var streak = 0
    while (read(day)) {
        streak++
        day = day.minus(DatePeriod(days = 1))
    }
    return streak
}

private fun periods(
    range: ReadingStatsRange,
    start: LocalDate,
    end: LocalDate,
    today: LocalDate,
    byDay: Map<LocalDate, Long>,
): List<ReadingPeriodTotal> {
    if (range != ReadingStatsRange.All) {
        return generateSequence(start) { it.plus(DatePeriod(days = 1)) }
            .takeWhile { it <= end }
            .map { day -> ReadingPeriodTotal(day, byDay[day] ?: 0L, day == today, day > today) }
            .toList()
    }
    // All time: the last twelve months, so the chart keeps a readable bar width.
    val thisMonth = LocalDate(today.year, today.month, 1)
    return (ALL_TIME_MONTHS - 1 downTo 0).map { back ->
        val month = thisMonth.minus(DatePeriod(months = back))
        val next = month.plus(DatePeriod(months = 1))
        val total = byDay.entries.sumOf { (day, duration) -> if (day >= month && day < next) duration else 0L }
        ReadingPeriodTotal(month, total, back == 0, false)
    }
}

private const val ALL_TIME_MONTHS = 12
