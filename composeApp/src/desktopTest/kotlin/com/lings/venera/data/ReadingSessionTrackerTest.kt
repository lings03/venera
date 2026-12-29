package com.lings.venera.data

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReadingSessionTrackerTest {
    private val zone = TimeZoneContext.System.get("Asia/Singapore")

    private fun at(day: Int, hour: Int, minute: Int, second: Int = 0): Long =
        LocalDateTime(2026, 11, day, hour, minute, second)
            .toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE)
            .toEpochMilliseconds()

    private fun tracker() = ReadingSessionTracker(timeZone = { zone })

    @Test
    fun sessionAcrossMidnightIsSplitBetweenTheTwoDays() {
        val tracker = tracker()
        tracker.setActive(true, at(14, 23, 58))
        // Page turns every minute keep the session alive across midnight.
        tracker.onPageViewed("p1", at(14, 23, 59))
        tracker.onPageViewed("p2", at(15, 0, 0, 30))
        tracker.onPageViewed("p3", at(15, 0, 1, 30))
        tracker.advance(at(15, 0, 2))

        val deltas = tracker.drain().associateBy { it.day }
        assertEquals(2 * 60_000L, deltas.getValue(LocalDate(2026, 11, 14)).durationMs)
        assertEquals(2 * 60_000L, deltas.getValue(LocalDate(2026, 11, 15)).durationMs)
        assertEquals(1, deltas.getValue(LocalDate(2026, 11, 14)).pagesRead)
        assertEquals(2, deltas.getValue(LocalDate(2026, 11, 15)).pagesRead)
    }

    @Test
    fun idleTimeAfterTheTimeoutIsNotCounted() {
        val tracker = tracker()
        tracker.setActive(true, at(14, 10, 0))
        tracker.onInteraction(at(14, 10, 1))
        // Left open for twenty minutes without a touch: only two minutes after the last tap count.
        tracker.advance(at(14, 10, 21))
        assertEquals(listOf(3 * 60_000L), tracker.drain().map { it.durationMs })

        // Coming back resumes counting from the new interaction, not from the idle gap.
        tracker.onInteraction(at(14, 10, 30))
        tracker.advance(at(14, 10, 31))
        assertEquals(listOf(60_000L), tracker.drain().map { it.durationMs })
    }

    @Test
    fun inactiveTimeIsNotCountedAndBecomingActiveCountsAsActivity() {
        val tracker = tracker()
        tracker.setActive(true, at(14, 9, 0))
        tracker.advance(at(14, 9, 1))
        // Backgrounded for an hour; interactions while hidden are ignored.
        tracker.setActive(false, at(14, 9, 1))
        tracker.onInteraction(at(14, 9, 30))
        tracker.onPageViewed("hidden", at(14, 9, 40))
        tracker.setActive(true, at(14, 10, 1))
        tracker.advance(at(14, 10, 2))

        val delta = tracker.drain().single()
        assertEquals(2 * 60_000L, delta.durationMs)
        assertEquals(0, delta.pagesRead)
    }

    @Test
    fun eachPageCountsOnceAndDrainStartsOver() {
        val tracker = tracker()
        tracker.setActive(true, at(14, 8, 0))
        listOf("a", "b", "a", "c", "b").forEachIndexed { index, page ->
            tracker.onPageViewed(page, at(14, 8, 0, index * 5))
        }
        assertEquals(3, tracker.drain().single().pagesRead)
        assertTrue(tracker.drain().isEmpty())
    }

    @Test
    fun frequentPointerMovementDoesNotLoseTime() {
        val tracker = tracker()
        val start = at(14, 20, 0)
        tracker.setActive(true, start)
        // Hover events every 100 ms for five minutes.
        for (step in 1..3_000) tracker.onInteraction(start + step * 100L)
        tracker.advance(start + 300_000L)
        assertEquals(300_000L, tracker.drain().single().durationMs)
    }

    @Test
    fun clockGoingBackwardsDoesNotCountTheJump() {
        val tracker = tracker()
        tracker.setActive(true, at(14, 12, 0))
        tracker.advance(at(14, 11, 0))
        tracker.advance(at(14, 11, 1))
        assertEquals(listOf(60_000L), tracker.drain().map { it.durationMs })
    }
}
