package com.lings.venera.ui.pages

import com.lings.venera.model.Comic
import com.lings.venera.model.ExplorePageContent
import com.lings.venera.model.ExploreSection
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.explorePageDisplayMode
import com.lings.venera.settings.toggleExplorePageDisplayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExplorePaginationLogicTest {
    private fun comic(id: String) = Comic(id = id, sourceKey = "source", title = id, cover = "")

    @Test
    fun repeatedFlatPageStopsPagination() {
        val first = ExplorePageContent(comics = listOf(comic("1"), comic("2")))
        val repeated = ExplorePageContent(comics = listOf(comic("1"), comic("2")))

        assertFalse(hasNovelExploreContent(listOf(first), repeated))
        assertTrue(hasNovelExploreContent(listOf(first), ExplorePageContent(comics = listOf(comic("3")))))
    }

    @Test
    fun repeatedSectionPageStopsPagination() {
        val first =
            ExplorePageContent(
                sections = listOf(ExploreSection("Popular", listOf(comic("1")))),
            )
        val repeated =
            ExplorePageContent(
                sections = listOf(ExploreSection("Popular", listOf(comic("1")))),
            )

        assertFalse(hasNovelExploreContent(listOf(first), repeated))
        assertTrue(
            hasNovelExploreContent(
                listOf(first),
                ExplorePageContent(sections = listOf(ExploreSection("Popular", listOf(comic("2"))))),
            ),
        )
    }

    @Test
    fun displayModeIsRememberedPerExploreTab() {
        val initial = AppSettings(comicDisplayMode = "brief")
        val updated = initial.toggleExplorePageDisplayMode("source", 0)

        assertEquals("detailed", updated.explorePageDisplayMode("source", 0))
        assertEquals("brief", updated.explorePageDisplayMode("source", 1))
        assertEquals("brief", updated.explorePageDisplayMode("another-source", 0))
    }

    @Test
    fun skeletonLayoutUsesSourceTypeBeforeDisplayMode() {
        assertEquals(
            ExploreSkeletonLayout.Sections,
            resolveExploreSkeletonLayout("multiPartPage", "detailed"),
        )
        assertEquals(
            ExploreSkeletonLayout.Sections,
            resolveExploreSkeletonLayout("mixed", "brief"),
        )
        assertEquals(
            ExploreSkeletonLayout.Detailed,
            resolveExploreSkeletonLayout("multiPageComicList", "detailed"),
        )
        assertEquals(
            ExploreSkeletonLayout.Brief,
            resolveExploreSkeletonLayout("multiPageComicList", "brief"),
        )
    }

    @Test
    fun onlyVisibleSettledBrowserTabIsActive() {
        assertTrue(isBrowserTabActive(true, tabIndex = 1, settledPage = 1, scrollInProgress = false))
        assertFalse(isBrowserTabActive(false, tabIndex = 1, settledPage = 1, scrollInProgress = false))
        assertFalse(isBrowserTabActive(true, tabIndex = 0, settledPage = 1, scrollInProgress = false))
        assertFalse(isBrowserTabActive(true, tabIndex = 1, settledPage = 1, scrollInProgress = true))
    }
}
