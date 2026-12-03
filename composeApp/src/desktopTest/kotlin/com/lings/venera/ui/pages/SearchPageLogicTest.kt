package com.lings.venera.ui.pages

import com.lings.venera.core.AppResult
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.OptionGroup
import com.lings.venera.model.SelectOption
import kotlinx.coroutines.Job
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SearchPageLogicTest {
    private fun comic(
        id: String,
        sourceKey: String = "source",
    ) = Comic(id = id, sourceKey = sourceKey, title = id, cover = "")

    @Test
    fun continuousResultsAreOrderedAndDeduplicated() {
        val first = comic("first")
        val duplicate = comic("duplicate")
        val sameIdFromAnotherSource = comic("duplicate", sourceKey = "another")
        val pages =
            mapOf(
                2 to listOf(duplicate, comic("last")),
                1 to listOf(first, duplicate, sameIdFromAnotherSource),
            )

        assertEquals(
            listOf(first, duplicate, sameIdFromAnotherSource, comic("last")),
            searchResultsForDisplay(pages, page = 2, continuous = true),
        )
    }

    @Test
    fun pagingResultsOnlyExposeSelectedPage() {
        val firstPage = listOf(comic("first"))
        val secondPage = listOf(comic("second"))

        assertEquals(
            secondPage,
            searchResultsForDisplay(
                resultPages = mapOf(1 to firstPage, 2 to secondPage),
                page = 2,
                continuous = false,
            ),
        )
    }

    private val source = ComicSourceInfo("source", "Source", "1", "source.js", hasSearch = true)

    @Test
    fun paginationAndRetryKeepTheSubmittedFiltersAndLanguageAfterDraftEdits() {
        val draft = mutableListOf("popular")
        val original =
            resolveSearchRequest(
                reset = true,
                reuseLastRequest = false,
                previous = null,
                query = "  first query  ",
                sources = listOf(source),
                options = mapOf(source.key to draft),
                automaticLanguage = "chinese",
            )!!
        draft[0] = "latest"
        assertEquals("first query", original.query)
        assertEquals(listOf("popular"), original.options[source.key])
        for ((reset, reuse) in listOf(false to false, true to true)) {
            val continued =
                resolveSearchRequest(
                    reset = reset,
                    reuseLastRequest = reuse,
                    previous = original,
                    query = "new unfinished query",
                    sources = emptyList(),
                    options = mapOf(source.key to draft),
                    automaticLanguage = "japanese",
                )
            assertSame(original, continued)
        }
        val resubmitted =
            resolveSearchRequest(
                reset = true,
                reuseLastRequest = false,
                previous = original,
                query = "second query",
                sources = listOf(source),
                options = mapOf(source.key to draft),
                automaticLanguage = "japanese",
            )!!
        assertEquals("second query", resubmitted.query)
        assertEquals(listOf("latest"), resubmitted.options[source.key])
        assertEquals("japanese", resubmitted.automaticLanguage)
    }

    @Test
    fun blankDraftNeverStartsANewSearchAndPaginationRequiresASubmittedRequest() {
        for (reset in listOf(false, true)) {
            assertNull(resolveSearchRequest(reset, false, null, "  ", listOf(source), emptyMap(), "none"))
        }
    }

    @Test
    fun beginningAnotherRequestRejectsPreviousResultsAndTracksTheActiveQuery() {
        val controller = SearchTaskController()
        val first = controller.begin("query")
        val next = controller.begin("query")
        assertFalse(controller.isCurrent(first))
        assertTrue(controller.isCurrent(next))
        controller.begin("another")
        assertFalse(controller.isCurrent(next))
        assertEquals("another", controller.activeQuery)
    }

    @Test
    fun invalidationCancelsTheOldRequestAndRejectsItsLateResult() {
        val controller = SearchTaskController()
        val generation = controller.begin("slow")
        val job = Job()
        controller.job = job
        controller.invalidate()
        assertTrue(job.isCancelled)
        assertFalse(controller.isCurrent(generation))
        assertNull(controller.job)
        assertNull(controller.activeQuery)
    }

    @Test
    fun lateSuggestionCannotOverwriteTypingClearingSourceSwitchingOrAnotherSelection() {
        val controller = SearchSuggestionSelectionController()
        val selection = controller.begin("tag", source.key)
        assertTrue(controller.isCurrent(selection, "tag", source.key))
        assertFalse(controller.isCurrent(selection, "edited", source.key))
        assertFalse(controller.isCurrent(selection, "", source.key))
        assertFalse(controller.isCurrent(selection, "tag", "another"))
        assertFalse(controller.isCurrent(selection, "tag", null))
        val newer = controller.begin("tag", source.key)
        assertFalse(controller.isCurrent(selection, "tag", source.key))
        assertTrue(controller.isCurrent(newer, "tag", source.key))
        controller.invalidate()
        assertFalse(controller.isCurrent(newer, "tag", source.key))
    }

    @Test
    fun cachedPagingNavigationDoesNotMoveTheNetworkCursorBackwards() {
        val pages = mapOf(1 to listOf(comic("1")), 2 to listOf(comic("2")), 3 to listOf(comic("3")))
        assertEquals(4, nextSearchPage(pages))
        assertEquals(1, nextSearchPage(emptyMap()))
    }

    @Test
    fun pagingRemainsAvailableWhenEveryLoadedComicIsBlocked() {
        val pages = mapOf(1 to listOf(comic("blocked")), 2 to listOf(comic("also blocked")))
        assertTrue(showSearchPagination("paging", pages))
        assertFalse(showSearchPagination("continuous", pages))
        assertFalse(showSearchPagination("paging", emptyMap()))
    }

    @Test
    fun aggregateFailureIsReportedAlongsideSuccessfulComicsAndNamesItsSource() {
        val other = source.copy(key = "other", name = "Other source")
        val responses =
            listOf(
                source.key to AppResult.Success(ComicPage(listOf(comic("found")))),
                other.key to AppResult.Failure("Temporary failure"),
            )
        val failures = updateSearchFailures(emptyMap(), listOf(source, other), responses, reset = true)
        assertEquals(mapOf("other" to "Other source: Temporary failure"), failures)
        assertEquals(failures, updateSearchFailures(failures, listOf(source, other), responses.take(1), reset = false))
        assertEquals(emptyMap(), updateSearchFailures(failures, listOf(source, other), responses.take(1), reset = true))
        assertEquals(
            emptyMap(),
            updateSearchFailures(
                failures,
                listOf(source, other),
                listOf(other.key to AppResult.Success(ComicPage(emptyList()))),
                reset = false,
            ),
        )
    }

    @Test
    fun disabledSourcesCannotInterceptAnIdSearch() {
        val disabled = source.copy(enabled = false)
        val enabled = source.copy(key = "enabled")
        val matchers = mapOf(disabled.key to Regex("[0-9]+"), enabled.key to Regex("[0-9]+"))
        assertEquals(enabled, matchingSearchIdSource(listOf(disabled, enabled), matchers, "123"))
        assertNull(matchingSearchIdSource(listOf(disabled), matchers, "123"))
        assertNull(matchingSearchIdSource(listOf(enabled), matchers, "title"))
    }
}

class RestoredSearchOptionsTest {
    private val groups =
        listOf(
            OptionGroup(options = listOf(SelectOption("a", "A"), SelectOption("b", "B"))),
            OptionGroup(type = "multi-select", options = listOf(SelectOption("x", "X"), SelectOption("y", "Y"))),
        )

    @Test
    fun matchingOptionsAreRestored() {
        val saved = listOf("b", "[\"x\",\"y\"]")
        assertEquals(saved, restoredSearchOptions(saved, groups))
    }

    @Test
    fun staleOptionsFallBackToDefaults() {
        val defaults = listOf("a", "[]")
        assertEquals(defaults, restoredSearchOptions(listOf("b"), groups))
        assertEquals(defaults, restoredSearchOptions(listOf("gone", "[]"), groups))
        assertEquals(defaults, restoredSearchOptions(listOf("a", "[\"z\"]"), groups))
        assertEquals(emptyList(), restoredSearchOptions(listOf("a"), emptyList()))
    }
}
