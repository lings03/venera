package com.lings.venera.ui.pages

import com.lings.venera.core.AppResult
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.OptionGroup
import com.lings.venera.model.SelectOption
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RelatedSourcesSearchTest {
    private val source = ComicSourceInfo("b", "Source B", "1", "b.js", hasSearch = true)

    private fun comic(id: String) = Comic(id, source.key, "Work $id", "")

    @Test
    fun defaultsPreserveScalarArrayAndMultiSelectFormats() {
        assertEquals(
            listOf("popular", "[\"x\",\"y\"]", "[]", "first", "7"),
            relatedSourceDefaults(
                listOf(
                    OptionGroup(
                        options = listOf(SelectOption("first", "First")),
                        defaultValue = JsonPrimitive("popular"),
                    ),
                    OptionGroup(
                        type = "multi-select",
                        options = emptyList(),
                        defaultValue = JsonArray(listOf(JsonPrimitive("x"), JsonPrimitive("y"))),
                    ),
                    OptionGroup(type = "multi-select", options = emptyList()),
                    OptionGroup(options = listOf(SelectOption("first", "First"))),
                    OptionGroup(options = emptyList(), defaultValue = JsonPrimitive(7)),
                ),
            ),
        )
    }

    @Test
    fun lateUncooperativeResponsesCannotContaminateNewQueryOrDismissedSearch() =
        runBlocking {
            val old = CompletableDeferred<Unit>()
            val closed = CompletableDeferred<Unit>()
            val controller =
                RelatedSourcesSearch(
                    this,
                    loadOptions = { AppResult.Success(emptyList()) },
                    search = { _, query, _, _, _ ->
                        if (query == "old") withContext(NonCancellable) { old.await() }
                        if (query == "closed") withContext(NonCancellable) { closed.await() }
                        AppResult.Success(ComicPage(listOf(comic(query)), maxPage = 1))
                    },
                )
            controller.configure(source, "old")
            controller.run()
            yield()
            controller.configure(source, "new")
            controller.run()
            yield()
            assertEquals(
                listOf("new"),
                controller.state.value.comics
                    .map { it.id },
            )
            old.complete(Unit)
            yield()
            assertEquals(
                listOf("new"),
                controller.state.value.comics
                    .map { it.id },
            )
            controller.configure(source, "closed")
            controller.run()
            yield()
            controller.invalidate()
            val before = controller.state.value
            closed.complete(Unit)
            yield()
            assertEquals(before, controller.state.value)
        }

    @Test
    fun optionLoadFailureNeverSearchesAndChangedSourceCancelsOptionsInFlight() =
        runBlocking {
            var searches = 0
            var fail = true
            val gate = CompletableDeferred<Unit>()
            val controller =
                RelatedSourcesSearch(
                    this,
                    loadOptions = {
                        if (fail) {
                            AppResult.Failure("Options unavailable")
                        } else {
                            withContext(NonCancellable) { gate.await() }
                            AppResult.Success(emptyList())
                        }
                    },
                    search = { _, _, _, _, _ ->
                        searches++
                        AppResult.Success(ComicPage(emptyList()))
                    },
                )
            controller.configure(source, "title")
            controller.run()
            yield()
            assertEquals(0, searches)
            assertEquals("Options unavailable", controller.state.value.error)
            fail = false
            controller.run()
            yield()
            controller.configure(source.copy(enabled = false), "title")
            gate.complete(Unit)
            yield()
            assertEquals(0, searches)
            assertFalse(controller.state.value.loading)
        }

    @Test
    fun paginationFailurePreservesResultsRetriesSameCursorAndStopsRepeatedCursor() =
        runBlocking {
            val requests = mutableListOf<Triple<Int, String?, List<String>>>()
            var optionLoads = 0
            var failSecond = true
            val controller =
                RelatedSourcesSearch(
                    this,
                    loadOptions = {
                        optionLoads++
                        AppResult.Success(
                            listOf(OptionGroup(options = emptyList(), defaultValue = JsonPrimitive("default"))),
                        )
                    },
                    search = { _, _, options, page, next ->
                        requests += Triple(page, next, options)
                        if (page == 2 && failSecond) {
                            failSecond = false
                            AppResult.Failure("Offline")
                        } else {
                            AppResult.Success(
                                ComicPage(listOf(comic("$page"), comic("1")), next = "cursor", usesNext = true),
                            )
                        }
                    },
                )
            controller.configure(source, "title")
            controller.run()
            controller.run()
            yield()
            assertTrue(controller.state.value.canLoadMore)
            controller.run(loadMore = true)
            yield()
            assertEquals(
                listOf("1"),
                controller.state.value.comics
                    .map { it.id },
            )
            assertEquals("Offline", controller.state.value.error)
            controller.run(loadMore = true)
            yield()
            assertEquals(
                listOf("1", "2"),
                controller.state.value.comics
                    .map { it.id },
            )
            assertFalse(controller.state.value.canLoadMore)
            assertEquals(1, optionLoads)
            assertEquals(
                listOf(
                    Triple(1, null, listOf("default")),
                    Triple(2, "cursor", listOf("default")),
                    Triple(2, "cursor", listOf("default")),
                ),
                requests,
            )
        }
}
