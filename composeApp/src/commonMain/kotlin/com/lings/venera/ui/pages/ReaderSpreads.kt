package com.lings.venera.ui.pages

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first

/** Wider than tall by this much: a scanned two-page spread or a landscape illustration. */
internal const val READER_WIDE_PAGE_ASPECT_RATIO = 1.2F

internal fun readerPageIsWide(aspectRatio: Float?): Boolean =
    aspectRatio != null && aspectRatio.isFinite() && aspectRatio >= READER_WIDE_PAGE_ASPECT_RATIO

/**
 * Appends the image groups of a paged chapter in reading order.
 *
 * With more than one image per screen, a wide page stands alone, and the pages between wide pages
 * are chunked as separate runs, so a spread never pairs across one. [pairingShift] 1 puts the first
 * page of every run alone, which moves every following pair by one page. A single first page (the
 * cover) stays outside the runs.
 */
internal fun MutableList<List<Int>>.addReaderImageGroups(
    pageCount: Int,
    pageStep: Int,
    showSingleFirst: Boolean,
    isWidePage: (Int) -> Boolean,
    pairingShift: Int,
) {
    val safePageCount = pageCount.coerceAtLeast(0)
    val safePageStep = pageStep.coerceIn(1, 5)
    if (safePageStep == 1) {
        repeat(safePageCount) { page -> add(listOf(page)) }
        return
    }
    val shifted = pairingShift.mod(2) == 1
    var index = 0
    if (showSingleFirst && safePageCount > 0) {
        add(listOf(0))
        index = 1
    }
    val run = ArrayList<Int>(safePageStep)

    fun flushRun() {
        var start = 0
        if (shifted && run.isNotEmpty()) {
            add(listOf(run.first()))
            start = 1
        }
        while (start < run.size) {
            val end = minOf(start + safePageStep, run.size)
            add(run.subList(start, end).toList())
            start = end
        }
        run.clear()
    }
    while (index < safePageCount) {
        if (isWidePage(index)) {
            flushRun()
            add(listOf(index))
        } else {
            run += index
        }
        index++
    }
    flushRun()
}

/**
 * The group of [newGroups] that holds what the reader showed at [oldIndex] of [oldGroups]: the
 * group's first page, which is where reading of that screen starts, or the same sentinel.
 */
internal fun readerAnchoredGroupIndex(
    oldGroups: List<List<Int>>,
    oldIndex: Int,
    newGroups: List<List<Int>>,
): Int {
    if (newGroups.isEmpty()) return 0
    val anchor = oldGroups.getOrNull(oldIndex)?.firstOrNull() ?: return oldIndex.coerceIn(newGroups.indices)
    val target = newGroups.indexOfFirst { group -> anchor in group }
    return if (target >= 0) target else oldIndex.coerceIn(newGroups.indices)
}

/** The groups a pager shows, which only follow new groups once the pager can be re-anchored. */
@Stable
internal class ReaderAnchoredGroups(
    initial: List<List<Int>>,
) {
    var groups by mutableStateOf(initial)
        private set

    internal fun replace(groups: List<List<Int>>) {
        this.groups = groups
    }
}

/**
 * Regrouping happens while reading, as image sizes become known. After any scroll settles, swap the
 * groups and request the anchored page for the same remeasure, so the screen being read stays put.
 */
@Composable
internal fun ReaderGroupAnchorEffect(
    anchored: ReaderAnchoredGroups,
    target: List<List<Int>>,
    pagerState: PagerState,
) {
    LaunchedEffect(anchored, target, pagerState) {
        if (anchored.groups == target) return@LaunchedEffect
        snapshotFlow { pagerState.isScrollInProgress }.first { inProgress -> !inProgress }
        val newIndex = readerAnchoredGroupIndex(anchored.groups, pagerState.currentPage, target)
        anchored.replace(target)
        if (newIndex != pagerState.currentPage) pagerState.requestScrollToPage(newIndex)
    }
}

/** What the paged reader needs for spreads beyond images per screen. */
@Stable
internal class ReaderSpreadOptions(
    val widePageAlone: Boolean,
    val pairingShift: Int,
    /** Read during layout, so a dragged margin slider re-lays out spreads without recomposing the reader. */
    val pageMargin: () -> Float,
    /** The groups the pager shows, so keys and auto turning step through the same screens. */
    val onGroupsChanged: (List<List<Int>>) -> Unit,
)
