package com.lings.venera.ui.pages

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReaderSpreadsTest {
    private fun groups(
        pageCount: Int,
        pageStep: Int = 2,
        showSingleFirst: Boolean = false,
        wide: Set<Int> = emptySet(),
        shift: Int = 0,
        sentinels: Boolean = false,
    ) = buildPagedReaderGroups(
        pageCount = pageCount,
        pageStep = pageStep,
        showSingleFirst = showSingleFirst,
        includeComments = sentinels,
        includePreviousChapter = sentinels,
        includeNextChapter = sentinels,
        isWidePage = wide::contains,
        pairingShift = shift,
    )

    @Test
    fun widePagesStandAloneAndPairingRestartsAfterThem() {
        assertEquals(
            listOf(listOf(0, 1), listOf(2), listOf(3), listOf(4, 5), listOf(6)),
            groups(pageCount = 7, wide = setOf(3)),
        )
        assertEquals(
            listOf(listOf(0), listOf(1), listOf(2, 3)),
            groups(pageCount = 4, wide = setOf(0, 1)),
        )
        assertEquals(
            listOf(listOf(0, 1, 2), listOf(3), listOf(4, 5)),
            groups(pageCount = 6, pageStep = 3, wide = setOf(3)),
        )
    }

    @Test
    fun coverStaysAloneAndAWideCoverIsNotDuplicated() {
        assertEquals(
            listOf(listOf(0), listOf(1, 2), listOf(3), listOf(4)),
            groups(pageCount = 5, showSingleFirst = true, wide = setOf(3)),
        )
        assertEquals(
            listOf(listOf(0), listOf(1, 2)),
            groups(pageCount = 3, showSingleFirst = true, wide = setOf(0)),
        )
    }

    @Test
    fun pairingShiftMovesEveryRunByOnePage() {
        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3, 4), listOf(5)), groups(pageCount = 6, shift = 1))
        assertEquals(
            listOf(listOf(0), listOf(1), listOf(2, 3), listOf(4)),
            groups(pageCount = 5, showSingleFirst = true, shift = 1),
        )
        // Each run between wide pages is shifted the same way, as scans keep their parity.
        assertEquals(
            listOf(listOf(0), listOf(1, 2), listOf(3), listOf(4), listOf(5, 6)),
            groups(pageCount = 7, wide = setOf(3), shift = 1),
        )
        assertEquals(groups(pageCount = 6), groups(pageCount = 6, shift = 2))
    }

    @Test
    fun singleImageScreensIgnoreWidePagesAndShift() {
        val plain = (0 until 4).map(::listOf)
        assertEquals(plain, groups(pageCount = 4, pageStep = 1, wide = setOf(1), shift = 1, showSingleFirst = true))
    }

    @Test
    fun everyImageAppearsOnceInReadingOrderAroundTheSentinels() {
        for (pageCount in 0..14) {
            for (step in 1..5) {
                for (cover in listOf(false, true)) {
                    for (shift in 0..1) {
                        val wide = (0 until pageCount).filter { it % 4 == 2 }.toSet()
                        val result = groups(pageCount, step, cover, wide, shift, sentinels = true)
                        assertEquals(listOf(PREVIOUS_CHAPTER_SENTINEL), result.first())
                        assertEquals(listOf(NEXT_CHAPTER_SENTINEL), result.last())
                        assertEquals(listOf(CHAPTER_COMMENTS_SENTINEL), result[result.lastIndex - 1])
                        val images = result.subList(1, result.lastIndex - 1)
                        assertEquals((0 until pageCount).toList(), images.flatten())
                        assertTrue(images.all { it.size in 1..step })
                        if (step >
                            1
                        ) {
                            assertTrue(images.filter { group -> group.any(wide::contains) }.all { it.size == 1 })
                        }
                    }
                }
            }
        }
    }

    @Test
    fun pageTurnsFollowTheGroupsThePagerReports() {
        val reported = groups(pageCount = 6, wide = setOf(2), sentinels = true)

        fun target(
            page: Int,
            direction: ReaderNavigationDirection,
        ) = readerPageTurnTarget(6, page, 2, false, false, direction, pagedGroups = reported)
        assertEquals(2, target(0, ReaderNavigationDirection.Next))
        assertEquals(3, target(2, ReaderNavigationDirection.Next))
        assertEquals(2, target(3, ReaderNavigationDirection.Previous))
        assertEquals(6, target(5, ReaderNavigationDirection.Next))
        assertEquals(-1, target(1, ReaderNavigationDirection.Previous))
    }

    @Test
    fun regroupingKeepsTheScreenThatIsBeingRead() {
        val before = groups(pageCount = 8, sentinels = true)
        val after = groups(pageCount = 8, wide = setOf(1, 5), sentinels = true)
        // [0, 1] becomes [0], [1]: the reader keeps page 0.
        assertEquals(after.indexOf(listOf(0)), readerAnchoredGroupIndex(before, before.indexOf(listOf(0, 1)), after))
        // A split earlier in the chapter moves the current screen's index, not its pages.
        assertEquals(after.indexOf(listOf(6, 7)), readerAnchoredGroupIndex(before, before.indexOf(listOf(6, 7)), after))
        assertEquals(after.indexOf(listOf(4)), readerAnchoredGroupIndex(before, before.indexOf(listOf(4, 5)), after))
        assertEquals(after.lastIndex, readerAnchoredGroupIndex(before, before.lastIndex, after))
        assertEquals(0, readerAnchoredGroupIndex(before, 0, after))
        // Toggling the shift back and forth returns to the same screen.
        val shifted = groups(pageCount = 8, shift = 1)
        val plain = groups(pageCount = 8)
        val there = readerAnchoredGroupIndex(plain, plain.indexOf(listOf(2, 3)), shifted)
        assertEquals(listOf(1, 2), shifted[there])
        assertEquals(listOf(0, 1), plain[readerAnchoredGroupIndex(shifted, there, plain)])
    }

    @Test
    fun widePagesNeedAKnownRatioOfAtLeastOnePointTwo() {
        assertTrue(readerPageIsWide(1.2F))
        assertTrue(readerPageIsWide(1.5F))
        assertFalse(readerPageIsWide(1.19F))
        assertFalse(readerPageIsWide(null))
        assertFalse(readerPageIsWide(Float.NaN))
    }

    @Test
    fun pageMarginsInsetTheSpreadEvenlyAndKeepItCentred() {
        val plain = calculateReaderSpreadLayout(listOf(0, 1), listOf(0.7F, 0.7F), 1600F, 800F, vertical = false)
        val inset =
            calculateReaderSpreadLayout(listOf(0, 1), listOf(0.7F, 0.7F), 1600F, 800F, false, marginFraction = 0.1F)
        assertEquals(800F, plain.height, 0.01F)
        // 10% of the shorter edge on each side.
        assertEquals(640F, inset.height, 0.01F)
        assertEquals(80F, inset.top, 0.01F)
        assertEquals(1600F - inset.left - inset.width, inset.left, 0.01F)
        val tooWide =
            calculateReaderSpreadLayout(listOf(0), listOf(3F), 1000F, 800F, false, marginFraction = 0.2F)
        assertEquals(1000F - 2 * 160F, tooWide.width, 0.01F)
        // Out-of-range fractions are clamped rather than inverting the layout.
        val clamped = calculateReaderSpreadLayout(listOf(0), listOf(1F), 1000F, 800F, false, marginFraction = 5F)
        assertEquals(800F * 0.6F, clamped.height, 0.01F)
    }
}
