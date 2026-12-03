package com.lings.venera.ui.pages

import androidx.compose.ui.unit.dp

internal val COMIC_DETAILS_CONTENT_MAX_WIDTH = 880.dp
internal val COMIC_DETAILS_EXPANDED_MIN_WIDTH = 840.dp
internal val COMIC_DETAILS_EXPANDED_COVER_WIDTH = 168.dp
internal val COMIC_DETAILS_EXPANDED_COVER_HEIGHT = 240.dp
internal val COMIC_DETAILS_READ_ACTION_WIDTH = 280.dp
internal val COMIC_DETAILS_READ_ACTION_HEIGHT = 48.dp

/** A normal export includes every chapter; an explicit empty selection stays empty. */
internal fun localComicExportChapterIds(
    chapterIds: Set<String>,
    selectingChapters: Boolean,
    selectedChapterIds: Set<String>,
): Set<String>? =
    when {
        chapterIds.isEmpty() -> null
        selectingChapters -> selectedChapterIds.intersect(chapterIds)
        else -> chapterIds
    }

/** Index of the chapter header, including sections that are outside the current viewport. */
internal fun comicDetailsChapterHeaderIndex(
    hasDescription: Boolean,
    hasTags: Boolean,
    hasMetadata: Boolean,
    hasThumbnails: Boolean,
    hasMoreThumbnails: Boolean,
    archiveCount: Int,
    extraSectionCount: Int = 0,
): Int =
    1 + extraSectionCount.coerceAtLeast(0) + // Responsive overview, including primary and secondary actions.
        (if (hasDescription) 1 else 0) +
        (if (hasTags) 1 else 0) +
        (if (hasMetadata) 1 else 0) +
        (if (hasThumbnails) 1 + if (hasMoreThumbnails) 1 else 0 else 0) +
        (if (archiveCount > 0) archiveCount + 1 else 0)

/** Use the resolved chapter list: imported/legacy comics may have no download index. */
internal fun localComicChapterIdsAfterRemoval(
    availableChapterIds: List<String>,
    removingChapterIds: Set<String>,
): List<String> = availableChapterIds.filterNot(removingChapterIds::contains)
