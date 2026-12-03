package com.lings.venera.ui.pages

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ComicDetailsLayoutTest {
    @Test
    fun chapterSelectionCanReachAnOffscreenSection() {
        assertEquals(
            12,
            comicDetailsChapterHeaderIndex(
                hasDescription = true,
                hasTags = true,
                hasMetadata = true,
                hasThumbnails = true,
                hasMoreThumbnails = true,
                archiveCount = 5,
            ),
        )
    }

    @Test
    fun chapterHeaderFollowsTheResponsiveOverviewWithoutOptionalContent() {
        assertEquals(
            1,
            comicDetailsChapterHeaderIndex(
                hasDescription = false,
                hasTags = false,
                hasMetadata = false,
                hasThumbnails = false,
                hasMoreThumbnails = false,
                archiveCount = 0,
            ),
        )
    }

    @Test
    fun thumbnailPaginationDoesNotAddAnItemWithoutThumbnails() {
        assertEquals(
            1,
            comicDetailsChapterHeaderIndex(
                hasDescription = false,
                hasTags = false,
                hasMetadata = false,
                hasThumbnails = false,
                hasMoreThumbnails = true,
                archiveCount = 0,
            ),
        )
    }

    @Test
    fun chapterHeaderAccountsForCollectionAndRelatedWorkSections() {
        for (extra in 1..2) {
            assertEquals(1 + extra, comicDetailsChapterHeaderIndex(false, false, false, false, false, 0, extra))
        }
    }

    @Test
    fun normalLocalExportIncludesEveryChapter() {
        assertEquals(setOf("1", "2"), localComicExportChapterIds(setOf("1", "2"), false, emptySet()))
    }

    @Test
    fun selectionExportIncludesOnlySelectedExistingChapters() {
        assertEquals(setOf("2"), localComicExportChapterIds(setOf("1", "2"), true, setOf("2", "missing")))
    }

    @Test
    fun emptySelectionDoesNotBecomeExportAll() {
        assertEquals(emptySet(), localComicExportChapterIds(setOf("1", "2"), true, emptySet()))
    }

    @Test
    fun chapterlessLocalComicKeepsTheDefaultExportScope() {
        assertNull(localComicExportChapterIds(emptySet(), false, emptySet()))
    }

    @Test
    fun partialRemovalUsesAvailableChaptersInsteadOfAnEmptyLegacyDownloadIndex() {
        assertEquals(listOf("2", "3"), localComicChapterIdsAfterRemoval(listOf("1", "2", "3"), setOf("1")))
    }

    @Test
    fun partialRemovalPreservesChapterOrderAndIgnoresStaleSelection() {
        assertEquals(listOf("10", "2"), localComicChapterIdsAfterRemoval(listOf("10", "1", "2"), setOf("1", "missing")))
    }

    @Test
    fun removingEveryAvailableChapterLeavesNoSurvivors() {
        assertEquals(emptyList(), localComicChapterIdsAfterRemoval(listOf("1", "2"), setOf("1", "2")))
    }
}
