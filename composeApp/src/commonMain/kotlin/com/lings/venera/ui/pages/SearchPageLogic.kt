package com.lings.venera.ui.pages

import com.lings.venera.core.AppResult
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.OptionGroup
import kotlinx.coroutines.Job

internal class SearchTaskController {
    var generation = 0L
        private set
    var job: Job? = null
    var activeQuery: String? = null

    fun begin(query: String): Long {
        generation++
        activeQuery = query
        return generation
    }

    fun invalidate() {
        generation++
        job?.cancel()
        job = null
        activeQuery = null
    }

    fun isCurrent(value: Long): Boolean = generation == value
}

internal data class SearchRequest(
    val query: String,
    val sources: List<ComicSourceInfo>,
    val options: Map<String, List<String>>,
    val automaticLanguage: String,
)

internal fun resolveSearchRequest(
    reset: Boolean,
    reuseLastRequest: Boolean,
    previous: SearchRequest?,
    query: String,
    sources: List<ComicSourceInfo>,
    options: Map<String, List<String>>,
    automaticLanguage: String,
): SearchRequest? {
    if (!reset) return previous
    if (reuseLastRequest && previous != null) return previous
    val normalizedQuery = query.trim().takeIf(String::isNotEmpty) ?: return null
    return SearchRequest(
        query = normalizedQuery,
        sources = sources.toList(),
        options = options.mapValues { (_, values) -> values.toList() },
        automaticLanguage = automaticLanguage,
    )
}

internal data class SearchSuggestionSelection(
    val revision: Long,
    val query: String,
    val sourceKey: String,
)

internal class SearchSuggestionSelectionController {
    private var revision = 0L

    fun invalidate() {
        revision++
    }

    fun begin(query: String, sourceKey: String): SearchSuggestionSelection =
        SearchSuggestionSelection(++revision, query, sourceKey)

    fun isCurrent(selection: SearchSuggestionSelection, query: String, sourceKey: String?): Boolean =
        selection.revision == revision && selection.query == query && selection.sourceKey == sourceKey
}

internal fun nextSearchPage(resultPages: Map<Int, List<Comic>>): Int =
    (resultPages.keys.maxOrNull() ?: 0) + 1

internal fun showSearchPagination(displayMode: String, resultPages: Map<Int, List<Comic>>): Boolean =
    displayMode == "paging" && resultPages.values.any(List<Comic>::isNotEmpty)

internal fun updateSearchFailures(
    previous: Map<String, String>,
    sources: List<ComicSourceInfo>,
    responses: List<Pair<String, AppResult<ComicPage>>>,
    reset: Boolean,
): Map<String, String> =
    (if (reset) mutableMapOf() else previous.toMutableMap()).apply {
        responses.forEach { (key, response) ->
            when (response) {
                is AppResult.Success -> {
                    remove(key)
                }

                is AppResult.Failure -> {
                    put(
                        key,
                        "${sources.firstOrNull { it.key == key }?.name ?: key}: ${response.message}",
                    )
                }
            }
        }
    }

internal fun matchingSearchIdSource(
    sources: List<ComicSourceInfo>,
    matchers: Map<String, Regex>,
    query: String,
): ComicSourceInfo? =
    sources.firstOrNull { source -> source.enabled && matchers[source.key]?.matches(query) == true }

/**
 * Options saved with a history entry, validated against the source's current option groups.
 * Any mismatch (count, unknown value) falls back to the group defaults.
 */
internal fun restoredSearchOptions(saved: List<String>, groups: List<OptionGroup>): List<String> {
    val valid =
        saved.size == groups.size &&
            groups.indices.all { index ->
                val group = groups[index]
                val allowed = group.options.map { it.value }.toSet()
                if (group.type == "multi-select") {
                    saved[index].toSelectionList().all { it in allowed }
                } else {
                    saved[index] in allowed
                }
            }
    return if (valid) saved else groups.map(OptionGroup::defaultSelection)
}
