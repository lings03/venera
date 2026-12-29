package com.lings.venera.data

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Reading time and pages gathered for one local day since the last [ReadingSessionTracker.drain]. */
data class ReadingDayDelta(
    val day: LocalDate,
    val durationMs: Long,
    val pagesRead: Int,
)

/**
 * Measures active reading time for one open comic. Time counts only while [setActive] is true and
 * for at most [idleTimeoutMillis] after the last interaction or page change, so a reader left open
 * on a table stops counting. Time is split at local midnight, so a late session lands on both days.
 *
 * Not thread safe: the reader drives it from the UI thread.
 */
class ReadingSessionTracker(
    private val timeZone: () -> TimeZone = { TimeZoneContext.System.currentTimeZone() },
    private val idleTimeoutMillis: Long = READING_IDLE_TIMEOUT_MILLIS,
) {
    private var active = false
    private var accountedUntil: Long? = null
    private var lastActivityAt = Long.MIN_VALUE
    private val pending = LinkedHashMap<LocalDate, Pending>()
    private val seenPages = HashSet<Any>()

    val hasPending: Boolean get() = pending.isNotEmpty()

    /** The reader became visible and usable, or stopped being so. Becoming active counts as activity. */
    fun setActive(active: Boolean, now: Long) {
        advance(now)
        if (active && !this.active) lastActivityAt = now
        this.active = active
    }

    /** A tap, scroll, key press or pointer movement. Bursts within a second count once. */
    fun onInteraction(now: Long) {
        val sinceLast = if (lastActivityAt == Long.MIN_VALUE) Long.MAX_VALUE else now - lastActivityAt
        if (sinceLast in 0 until INTERACTION_RESOLUTION_MILLIS) return
        markActivity(now)
    }

    /** A page was shown. Each distinct [page] counts once per tracker. */
    fun onPageViewed(page: Any, now: Long) {
        markActivity(now)
        if (!active || !seenPages.add(page)) return
        pending.getOrPut(dayOf(now), ::Pending).pages++
    }

    private fun markActivity(now: Long) {
        advance(now)
        lastActivityAt = now
    }

    /** Accounts for the time up to [now]; call it periodically so midnight splits stay accurate. */
    fun advance(now: Long) {
        val from = accountedUntil
        if (active && from != null && lastActivityAt != Long.MIN_VALUE) {
            val end = minOf(now, lastActivityAt + idleTimeoutMillis)
            if (end > from) addSplitAtMidnight(from, end)
        }
        accountedUntil = now
    }

    /** Returns everything gathered so far and starts over; days with nothing to add are left out. */
    fun drain(): List<ReadingDayDelta> {
        val result =
            pending
                .filterValues { it.durationMs > 0 || it.pages > 0 }
                .map { (day, value) -> ReadingDayDelta(day, value.durationMs, value.pages) }
        pending.clear()
        return result
    }

    private fun addSplitAtMidnight(from: Long, until: Long) {
        val zone = timeZone()
        var start = from
        while (start < until) {
            val day = Instant.fromEpochMilliseconds(start).toLocalDateTime(zone).date
            val nextMidnight = day.plus(DatePeriod(days = 1)).atStartOfDayIn(zone).toEpochMilliseconds()
            val end = minOf(until, nextMidnight.coerceAtLeast(start + 1))
            pending.getOrPut(day, ::Pending).durationMs += end - start
            start = end
        }
    }

    private fun dayOf(time: Long): LocalDate = Instant.fromEpochMilliseconds(time).toLocalDateTime(timeZone()).date

    private class Pending {
        var durationMs = 0L
        var pages = 0
    }
}

/** Without a tap, scroll or page turn for this long, the reader is treated as idle. */
const val READING_IDLE_TIMEOUT_MILLIS = 2 * 60 * 1_000L

// Pointer movement arrives many times a second; a coarser activity clock loses at most this much.
private const val INTERACTION_RESOLUTION_MILLIS = 1_000L

/** How often gathered reading time is written while reading. */
const val READING_STATS_FLUSH_INTERVAL_MILLIS = 30 * 1_000L
