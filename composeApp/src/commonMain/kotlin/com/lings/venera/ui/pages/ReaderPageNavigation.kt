package com.lings.venera.ui.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Runs explicit page requests without turning observed reading progress into scroll commands. */
@Composable
internal fun ReaderPageRequestEffect(
    page: Int,
    revision: Int,
    onRequest: suspend (Int) -> Unit,
) {
    // The reader initializes its own position. A newly mounted mode must not replay an old request.
    var handledRevision by remember { mutableIntStateOf(revision) }
    LaunchedEffect(revision) {
        if (revision == handledRevision) return@LaunchedEffect
        handledRevision = revision
        onRequest(page)
    }
}

internal const val PREVIOUS_CHAPTER_SENTINEL = -1
internal const val NEXT_CHAPTER_SENTINEL = -2
internal const val CHAPTER_COMMENTS_SENTINEL = -3

internal enum class ReaderNavigationDirection(
    val delta: Int,
) {
    Previous(-1),
    Next(1),
    ;

    fun opposite(): ReaderNavigationDirection =
        when (this) {
            Previous -> Next
            Next -> Previous
        }
}

internal enum class ReaderHorizontalSide {
    Left,
    Right,
}

internal fun readerNavigationDirectionForForwardSide(
    forwardSide: Boolean,
    reverseLayout: Boolean,
): ReaderNavigationDirection =
    if (forwardSide != reverseLayout) {
        ReaderNavigationDirection.Next
    } else {
        ReaderNavigationDirection.Previous
    }

internal fun readerNavigationDirectionForHorizontalSide(
    side: ReaderHorizontalSide,
    rightToLeft: Boolean,
): ReaderNavigationDirection =
    readerNavigationDirectionForForwardSide(
        forwardSide = side == ReaderHorizontalSide.Right,
        reverseLayout = rightToLeft,
    )

internal fun buildPagedReaderGroups(
    pageCount: Int,
    pageStep: Int,
    showSingleFirst: Boolean,
    includeComments: Boolean,
    includePreviousChapter: Boolean,
    includeNextChapter: Boolean,
    isWidePage: (Int) -> Boolean = { false },
    pairingShift: Int = 0,
): List<List<Int>> =
    buildList {
        if (includePreviousChapter) add(listOf(PREVIOUS_CHAPTER_SENTINEL))
        addReaderImageGroups(pageCount, pageStep, showSingleFirst, isWidePage, pairingShift)
        if (includeComments) add(listOf(CHAPTER_COMMENTS_SENTINEL))
        if (includeNextChapter) add(listOf(NEXT_CHAPTER_SENTINEL))
    }

/** Returns an adjacent image group's first page, or -1/pageCount at the chapter boundaries. */
internal fun readerPageTurnTarget(
    pageCount: Int,
    currentPage: Int,
    pageStep: Int,
    showSingleFirst: Boolean,
    continuous: Boolean,
    direction: ReaderNavigationDirection,
    pagedGroups: List<List<Int>>? = null,
): Int {
    if (continuous) return currentPage + direction.delta
    // The paged reader reports its actual groups, which also know wide pages and the pairing shift.
    val groups =
        pagedGroups?.filter { group -> group.firstOrNull()?.let { it >= 0 } == true }
            ?: buildPagedReaderGroups(
                pageCount = pageCount,
                pageStep = pageStep,
                showSingleFirst = showSingleFirst,
                includeComments = false,
                includePreviousChapter = false,
                includeNextChapter = false,
            )
    val currentGroup = groups.indexOfFirst { currentPage in it }
    if (currentGroup < 0) return if (direction == ReaderNavigationDirection.Previous) -1 else pageCount
    return groups.getOrNull(currentGroup + direction.delta)?.first()
        ?: if (direction == ReaderNavigationDirection.Previous) -1 else pageCount
}

/** Comments are explicit one-shot requests too, and must not replay when a reader remounts. */
@Composable
internal fun ReaderCommentsRequestEffect(
    revision: Int,
    onRequest: suspend () -> Unit,
) {
    ReaderPageRequestEffect(page = 0, revision = revision) { onRequest() }
}

/** Collections cross member/group boundaries; ordinary comics retain their source group semantics. */
internal fun readerNavigationChapters(
    groups: List<List<Pair<String, String>>>,
    currentChapterId: String,
    continuousAcrossGroups: Boolean,
): List<Pair<String, String>> =
    if (continuousAcrossGroups) {
        groups.flatten()
    } else {
        groups.firstOrNull { group -> group.any { it.first == currentChapterId } }
            ?: groups.firstOrNull().orEmpty()
    }

/** Virtual history has never used numeric indices; an absent stable token must not be guessed. */
internal fun collectionReadingStart(
    chapters: List<com.lings.venera.model.ComicChapter>,
    history: com.lings.venera.model.HistoryItem?,
): com.lings.venera.settings.ChapterReadingStart {
    if (history == null) {
        return com.lings.venera.settings.ChapterReadingStart(
            chapterId = chapters.firstOrNull()?.id,
            unavailableHistory = chapters.isEmpty(),
        )
    }
    val token = history.chapterId
    return if (!token.isNullOrBlank() && chapters.any { it.id == token }) {
        com.lings.venera.settings
            .ChapterReadingStart(token, history.pageIndex)
    } else {
        com.lings.venera.settings
            .ChapterReadingStart(unavailableHistory = true)
    }
}
