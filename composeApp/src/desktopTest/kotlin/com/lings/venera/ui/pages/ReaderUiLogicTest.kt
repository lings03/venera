package com.lings.venera.ui.pages

import androidx.compose.ui.geometry.Offset
import com.lings.venera.model.ReaderPreloadScope
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReaderUiLogicTest {
    @Test
    fun spreadLayoutFitsAndCentersOneToFiveImagesWithoutGaps() {
        for (count in 1..5) {
            val pages = (0 until count).toList()
            val ratios = List(count) { index -> 0.5F + index * 0.35F }
            listOf(false, true).forEach { vertical ->
                val layout =
                    calculateReaderSpreadLayout(
                        pages = pages,
                        aspectRatios = ratios,
                        viewportWidth = 1080F,
                        viewportHeight = 1920F,
                        vertical = vertical,
                    )

                assertEquals(count, layout.items.size)
                assertClose((1080F - layout.width) / 2F, layout.left)
                assertClose((1920F - layout.height) / 2F, layout.top)
                assertTrue(layout.width <= 1080.001F)
                assertTrue(layout.height <= 1920.001F)
                layout.items.zipWithNext().forEach { (first, second) ->
                    if (vertical) {
                        assertClose(first.bottom, second.top)
                    } else {
                        assertClose(first.right, second.left)
                    }
                }
                layout.items.forEachIndexed { index, item ->
                    assertClose(ratios[index], item.width / item.height, tolerance = 0.002F)
                }
            }
        }
    }

    @Test
    fun spreadLayoutUsesCommonHeightOrWidthForRealAspectRatios() {
        val ratios = listOf(0.5F, 1F, 2F)
        val horizontal = calculateReaderSpreadLayout(listOf(0, 1, 2), ratios, 1000F, 600F, vertical = false)
        assertClose(horizontal.items[0].height, horizontal.items[1].height)
        assertClose(horizontal.items[1].height, horizontal.items[2].height)
        assertClose(1000F, horizontal.width)

        val vertical = calculateReaderSpreadLayout(listOf(0, 1, 2), ratios, 600F, 1000F, vertical = true)
        assertClose(vertical.items[0].width, vertical.items[1].width)
        assertClose(vertical.items[1].width, vertical.items[2].width)
        assertClose(1000F, vertical.height)
    }

    @Test
    fun incompleteOrInvalidAspectRatiosKeepTheWholeSpreadOnOneStableFallback() {
        val pages = listOf(0, 1, 2)
        val unknown = calculateReaderSpreadLayout(pages, listOf(null, null, null), 900F, 600F, vertical = false)
        val partiallyKnown = calculateReaderSpreadLayout(pages, listOf(0.25F, null, 4F), 900F, 600F, vertical = false)
        val invalid = calculateReaderSpreadLayout(pages, listOf(0.25F, Float.NaN, -1F), 900F, 600F, vertical = false)

        assertEquals(unknown, partiallyKnown)
        assertEquals(unknown, invalid)
        assertEquals(listOf(1F, 1F, 1F), resolveReaderSpreadAspectRatios(listOf(0.25F, null, 4F)))
        assertEquals(null, readerImageAspectRatio(0, 100))
        assertEquals(2F, readerImageAspectRatio(200, 100))
    }

    @Test
    fun extremeRatiosStayFiniteAndRtlOrderRemainsCallerDefined() {
        val pages = listOf(4, 3, 2, 1, 0)
        val ratios = listOf(0.001F, 1000F, 0.01F, 100F, 1F)
        listOf(false, true).forEach { vertical ->
            val layout = calculateReaderSpreadLayout(pages, ratios, 1080F, 1920F, vertical)
            assertEquals(pages, layout.items.map(ReaderSpreadItemLayout::page))
            assertTrue(layout.items.all { item -> item.width.isFinite() && item.height.isFinite() })
            assertTrue(layout.items.all { item -> item.width > 0F && item.height > 0F })
        }
    }

    @Test
    fun spreadHitTestingAssignsSharedBoundaryToTheFollowingImage() {
        val horizontal = calculateReaderSpreadLayout(listOf(9, 8), listOf(1F, 1F), 1000F, 600F, false)
        val horizontalBoundary = horizontal.items[1].left
        assertEquals(
            8,
            readerSpreadPageAtPosition(
                horizontal,
                horizontalBoundary,
                horizontal.top + horizontal.height / 2F,
            ),
        )

        val vertical = calculateReaderSpreadLayout(listOf(7, 6), listOf(1F, 1F), 600F, 1000F, true)
        val verticalBoundary = vertical.items[1].top
        assertEquals(
            6,
            readerSpreadPageAtPosition(
                vertical,
                vertical.left + vertical.width / 2F,
                verticalBoundary,
            ),
        )
        assertEquals(null, readerSpreadPageAtPosition(horizontal, -1F, -1F))
    }

    @Test
    fun temporaryZoomTranslationLeavesPersistentStateUntouchedAtRest() {
        val persistentOffset = Offset(12F, -8F)
        assertEquals(
            persistentOffset,
            readerTemporaryZoomTranslation(
                persistentOffset = persistentOffset,
                temporaryScale = 1F,
                focus = Offset(25F, 75F),
                viewportWidth = 100F,
                viewportHeight = 100F,
            ),
        )
        assertEquals(
            Offset(49F, -41F),
            readerTemporaryZoomTranslation(
                persistentOffset = persistentOffset,
                temporaryScale = 2F,
                focus = Offset(25F, 75F),
                viewportWidth = 100F,
                viewportHeight = 100F,
            ),
        )
    }

    @Test
    fun temporaryZoomDragMovesTheMagnifiedImageAndFadesAtRest() {
        val dragOffset = Offset(20F, -12F)
        assertEquals(
            dragOffset,
            readerTemporaryZoomTranslation(
                persistentOffset = Offset.Zero,
                temporaryScale = 2.5F,
                focus = Offset(50F, 50F),
                viewportWidth = 100F,
                viewportHeight = 100F,
                temporaryDragOffset = dragOffset,
            ),
        )
        assertEquals(
            Offset.Zero,
            readerTemporaryZoomTranslation(
                persistentOffset = Offset.Zero,
                temporaryScale = 1F,
                focus = Offset(50F, 50F),
                viewportWidth = 100F,
                viewportHeight = 100F,
                temporaryDragOffset = dragOffset,
            ),
        )
    }

    @Test
    fun horizontalChapterActionsMirrorTheirLogicalDirectionInRtl() {
        assertEquals(
            ReaderNavigationDirection.Previous,
            readerNavigationDirectionForHorizontalSide(ReaderHorizontalSide.Left, rightToLeft = false),
        )
        assertEquals(
            ReaderNavigationDirection.Next,
            readerNavigationDirectionForHorizontalSide(ReaderHorizontalSide.Right, rightToLeft = false),
        )
        assertEquals(
            ReaderNavigationDirection.Next,
            readerNavigationDirectionForHorizontalSide(ReaderHorizontalSide.Left, rightToLeft = true),
        )
        assertEquals(
            ReaderNavigationDirection.Previous,
            readerNavigationDirectionForHorizontalSide(ReaderHorizontalSide.Right, rightToLeft = true),
        )
    }

    @Test
    fun reversedChapterDisplayKeepsLtrAndRtlActionsOnCanonicalNeighbors() {
        val navigationChapters =
            listOf(
                "chapter-1" to "Chapter 1",
                "chapter-2" to "Chapter 2",
                "chapter-3" to "Chapter 3",
            )
        val displayChapters = navigationChapters.reversed()

        fun target(
            side: ReaderHorizontalSide,
            rightToLeft: Boolean,
        ): String? =
            readerChapterTarget(
                chapters = navigationChapters,
                currentChapterId = "chapter-2",
                direction = readerNavigationDirectionForHorizontalSide(side, rightToLeft),
            )?.first

        assertEquals(listOf("chapter-3", "chapter-2", "chapter-1"), displayChapters.map { it.first })
        assertEquals("chapter-1", target(ReaderHorizontalSide.Left, rightToLeft = false))
        assertEquals("chapter-3", target(ReaderHorizontalSide.Right, rightToLeft = false))
        assertEquals("chapter-3", target(ReaderHorizontalSide.Left, rightToLeft = true))
        assertEquals("chapter-1", target(ReaderHorizontalSide.Right, rightToLeft = true))
    }

    @Test
    fun horizontalContinuousEdgeDragMirrorsInRtl() {
        assertEquals(
            ReaderNavigationDirection.Previous,
            readerNavigationDirectionForOutwardDrag(delta = 1F, horizontal = true, reverseLayout = false),
        )
        assertEquals(
            ReaderNavigationDirection.Next,
            readerNavigationDirectionForOutwardDrag(delta = -1F, horizontal = true, reverseLayout = false),
        )
        assertEquals(
            ReaderNavigationDirection.Previous,
            readerNavigationDirectionForOutwardDrag(delta = -1F, horizontal = true, reverseLayout = true),
        )
        assertEquals(
            ReaderNavigationDirection.Next,
            readerNavigationDirectionForOutwardDrag(delta = 1F, horizontal = true, reverseLayout = true),
        )
        assertEquals(
            null,
            readerNavigationDirectionForOutwardDrag(delta = 0F, horizontal = true, reverseLayout = true),
        )
    }

    @Test
    fun quickCollectDragStaysOnTheAxisOrthogonalToReaderPaging() {
        assertTrue(readerQuickCollectUsesVerticalDrag(readerScrollsVertically = false))
        assertFalse(readerQuickCollectUsesVerticalDrag(readerScrollsVertically = true))
    }

    @Test
    fun sliderKeepsLogicalProgressWhenItsTrackIsMirrored() {
        assertEquals(0, readerSliderPosition(currentPage = 0, pageCount = 5))
        assertEquals(4, readerSliderPosition(currentPage = 4, pageCount = 5))
        assertEquals(0, readerPageFromSlider(sliderPosition = 0, pageCount = 5))
        assertEquals(4, readerPageFromSlider(sliderPosition = 4, pageCount = 5))
    }

    @Test
    fun leftToRightSliderKeepsNaturalPageOrder() {
        for (page in 0 until 5) {
            val position = readerSliderPosition(page, pageCount = 5)
            assertEquals(page, position)
            assertEquals(page, readerPageFromSlider(position, pageCount = 5))
        }
    }

    @Test
    fun fullyVisibleLastPagePromotesReaderProgress() {
        assertEquals(
            8,
            readerProgressPage(
                firstVisiblePage = 8,
                lastPage = 9,
                lastPageFullyVisible = false,
            ),
        )
        assertEquals(
            9,
            readerProgressPage(
                firstVisiblePage = 8,
                lastPage = 9,
                lastPageFullyVisible = true,
            ),
        )
    }

    @Test
    fun lastPageMustFitInsideBothViewportEdgesBeforeProgressIsPromoted() {
        assertTrue(readerItemIsFullyVisible(offset = 0, size = 100, viewportStartOffset = 0, viewportEndOffset = 100))
        assertTrue(
            readerItemIsFullyVisible(offset = -16, size = 100, viewportStartOffset = -16, viewportEndOffset = 100),
        )
        assertFalse(
            readerItemIsFullyVisible(offset = -17, size = 100, viewportStartOffset = -16, viewportEndOffset = 100),
        )
        assertFalse(readerItemIsFullyVisible(offset = 1, size = 100, viewportStartOffset = 0, viewportEndOffset = 100))
    }

    @Test
    fun chapterCommentsUseAnExplicitNonEmptyPagerGroup() {
        val groups =
            buildPagedReaderGroups(
                pageCount = 5,
                pageStep = 2,
                showSingleFirst = false,
                includeComments = true,
                includePreviousChapter = true,
                includeNextChapter = true,
            )

        assertEquals(listOf(0, 1), groups[1])
        assertEquals(listOf(2, 3), groups[2])
        assertEquals(listOf(4), groups[3])
        assertTrue(isChapterCommentsGroup(groups[4]))
        assertEquals(
            ReaderNavigationDirection.Previous,
            readerNavigationDirectionForChapterSentinel(groups.first()),
        )
        assertEquals(
            ReaderNavigationDirection.Next,
            readerNavigationDirectionForChapterSentinel(groups.last()),
        )
        assertEquals(null, readerNavigationDirectionForChapterSentinel(groups[4]))
        assertFalse(groups.any(List<Int>::isEmpty))
        assertTrue(groups.first().single() < 0)
        assertTrue(groups.last().single() < 0)
    }

    @Test
    fun chapterCommentsAdvanceToTheFollowingPagerGroupOnlyWhenItExists() {
        val withNextChapter =
            buildPagedReaderGroups(
                pageCount = 3,
                pageStep = 2,
                showSingleFirst = false,
                includeComments = true,
                includePreviousChapter = false,
                includeNextChapter = true,
            )
        val commentsGroup = withNextChapter.indexOfFirst(::isChapterCommentsGroup)

        assertEquals(commentsGroup + 1, readerAdvanceTargetGroup(withNextChapter, commentsGroup))
        assertEquals(null, readerAdvanceTargetGroup(withNextChapter, commentsGroup - 1))

        val withoutNextChapter =
            buildPagedReaderGroups(
                pageCount = 3,
                pageStep = 2,
                showSingleFirst = false,
                includeComments = true,
                includePreviousChapter = false,
                includeNextChapter = false,
            )
        assertEquals(
            null,
            readerAdvanceTargetGroup(
                withoutNextChapter,
                withoutNextChapter.indexOfFirst(::isChapterCommentsGroup),
            ),
        )
    }

    @Test
    fun chapterCommentsReturnKeepsTheSameTargetForEveryPageInTheLastSpread() {
        val groups =
            buildPagedReaderGroups(
                pageCount = 4,
                pageStep = 2,
                showSingleFirst = false,
                includeComments = true,
                includePreviousChapter = false,
                includeNextChapter = false,
            )
        val commentsGroup = groups.indexOfFirst(::isChapterCommentsGroup)
        val lastSpread = groups[commentsGroup - 1]

        assertEquals(commentsGroup - 1, readerGroupForPage(groups, lastSpread.last()))
        assertEquals(commentsGroup - 1, readerGroupForPage(groups, lastSpread.first()))
    }

    @Test
    fun pageLabelCountsOnlyComicImagesAndHidesOnTheCommentsGroup() {
        val groups =
            buildPagedReaderGroups(
                pageCount = 4,
                pageStep = 2,
                showSingleFirst = false,
                includeComments = true,
                includePreviousChapter = false,
                includeNextChapter = false,
            )

        assertEquals("3-4 / 4", readerPageLabel(groups[1], imagePageCount = 4))
        assertEquals(null, readerPageLabel(groups[2], imagePageCount = 4))
    }

    @Test
    fun readerBackgroundModeUsesTheSystemOnlyWhenRequested() {
        assertFalse(readerBackgroundIsDark("system", systemInDarkTheme = false))
        assertTrue(readerBackgroundIsDark("system", systemInDarkTheme = true))
        assertFalse(readerBackgroundIsDark("light", systemInDarkTheme = true))
        assertTrue(readerBackgroundIsDark("dark", systemInDarkTheme = false))
    }

    @Test
    fun chapterCommentAdvanceIconFollowsTheReaderAxisAndLogicalDirection() {
        assertEquals(
            ReaderAdvanceDirection.Right,
            readerAdvanceVisualDirection(vertical = false, reverseLayout = false),
        )
        assertEquals(
            ReaderAdvanceDirection.Left,
            readerAdvanceVisualDirection(vertical = false, reverseLayout = true),
        )
        assertEquals(
            ReaderAdvanceDirection.Down,
            readerAdvanceVisualDirection(vertical = true, reverseLayout = false),
        )
        assertEquals(
            ReaderAdvanceDirection.Down,
            readerAdvanceVisualDirection(vertical = true, reverseLayout = true),
        )
    }

    @Test
    fun preloadCountIsMeasuredInImagesInsteadOfSpreadGroups() {
        val visiblePages = readerImagePages(listOf(-1, 10, 11, 12, -3), pageCount = 20)

        assertEquals(listOf(10, 11, 12), visiblePages)
        assertEquals(
            listOf(13, 14, 15, 9),
            readerPrefetchTargets(
                pageCount = 20,
                visiblePages = visiblePages,
                preloadImageCount = 4,
                direction = ReaderNavigationDirection.Next,
            ),
        )
    }

    @Test
    fun prefetchFollowsRecentDirectionAndKeepsOneReverseImage() {
        assertEquals(
            listOf(6, 7, 8, 4),
            readerPrefetchTargets(12, listOf(5), 4, ReaderNavigationDirection.Next),
        )
        assertEquals(
            listOf(4, 3, 2, 6),
            readerPrefetchTargets(12, listOf(5), 4, ReaderNavigationDirection.Previous),
        )
        assertEquals(
            listOf(1, 2, 3),
            readerPrefetchTargets(12, listOf(0), 3, ReaderNavigationDirection.Previous),
        )
        assertEquals(
            emptyList(),
            readerPrefetchTargets(12, listOf(5), 0, ReaderNavigationDirection.Next),
        )
    }

    @Test
    fun preloadScopeSelectsTheImmediatePreviousAndNextChapters() {
        val chapters =
            listOf(
                "chapter-1" to "Chapter 1",
                "chapter-2" to "Chapter 2",
                "chapter-3" to "Chapter 3",
            )

        assertEquals(
            emptyList(),
            readerAdjacentChapterPrefetchTargets(
                chapters,
                "chapter-2",
                ReaderPreloadScope.CurrentChapter,
            ),
        )
        assertEquals(
            listOf(
                ReaderAdjacentChapterPrefetchTarget("chapter-1", ReaderNavigationDirection.Previous),
            ),
            readerAdjacentChapterPrefetchTargets(
                chapters,
                "chapter-2",
                ReaderPreloadScope.PreviousChapter,
            ),
        )
        assertEquals(
            listOf(
                ReaderAdjacentChapterPrefetchTarget("chapter-3", ReaderNavigationDirection.Next),
            ),
            readerAdjacentChapterPrefetchTargets(
                chapters,
                "chapter-2",
                ReaderPreloadScope.NextChapter,
            ),
        )
        assertEquals(
            listOf(
                ReaderAdjacentChapterPrefetchTarget("chapter-1", ReaderNavigationDirection.Previous),
                ReaderAdjacentChapterPrefetchTarget("chapter-3", ReaderNavigationDirection.Next),
            ),
            readerAdjacentChapterPrefetchTargets(
                chapters,
                "chapter-2",
                ReaderPreloadScope.PreviousAndNextChapters,
            ),
        )
    }

    @Test
    fun adjacentChapterPrefetchStartsAtTheBoundaryUsedForNavigation() {
        assertEquals(
            listOf(4, 3, 2),
            readerChapterBoundaryPrefetchPages(5, 3, ReaderNavigationDirection.Previous),
        )
        assertEquals(listOf(0, 1, 2), readerChapterBoundaryPrefetchPages(5, 3, ReaderNavigationDirection.Next))
    }

    @Test
    fun viewportGenerationInvalidatesOldDirectionPlans() {
        val initial = initialReaderPrefetchViewport(listOf(4, 5))
        val unchanged = advanceReaderPrefetchViewport(initial, listOf(5, 4, 5))
        val forward = advanceReaderPrefetchViewport(unchanged, listOf(6, 7))
        val backward = advanceReaderPrefetchViewport(forward, listOf(2, 3))

        assertEquals(initial, unchanged)
        assertEquals(1L, forward.generation)
        assertEquals(ReaderNavigationDirection.Next, forward.direction)
        assertEquals(2L, backward.generation)
        assertEquals(ReaderNavigationDirection.Previous, backward.direction)
        assertFalse(isReaderPrefetchGenerationCurrent(forward.generation, backward.generation))
        assertTrue(isReaderPrefetchGenerationCurrent(backward.generation, backward.generation))
    }

    @Test
    fun promotedVisiblePageKeepsItsExistingPrefetchRequest() {
        val retained = readerPrefetchPagesToRetain(visiblePages = listOf(5), targets = listOf(6, 7))

        assertEquals(setOf(5, 6, 7), retained)
        assertTrue(5 in retained)
        assertFalse(4 in retained)
    }

    @Test
    fun firstPageCanRemainSingleWhenUsingMultiPageGroups() {
        val groups =
            buildPagedReaderGroups(
                pageCount = 5,
                pageStep = 2,
                showSingleFirst = true,
                includeComments = false,
                includePreviousChapter = false,
                includeNextChapter = false,
            )

        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3, 4)), groups)
    }

    private fun assertClose(
        expected: Float,
        actual: Float,
        tolerance: Float = 0.001F,
    ) {
        assertTrue(
            abs(expected - actual) <= tolerance,
            "Expected $expected, actual $actual, tolerance $tolerance",
        )
    }
}
