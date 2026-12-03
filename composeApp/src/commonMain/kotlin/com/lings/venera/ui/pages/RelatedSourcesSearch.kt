package com.lings.venera.ui.pages

import com.lings.venera.core.AppResult
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.OptionGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal fun relatedSourceDefaults(groups: List<OptionGroup>): List<String> =
    groups.map { group ->
        when (val value = group.defaultValue) {
            is JsonArray -> {
                value.toString()
            }

            is JsonPrimitive -> {
                value.contentOrNull ?: value.toString()
            }

            else -> {
                if (group.type == "multi-select") {
                    "[]"
                } else {
                    group.options
                        .firstOrNull()
                        ?.value
                        .orEmpty()
                }
            }
        }
    }

internal data class RelatedSearchState(
    val comics: List<Comic> = emptyList(),
    val loading: Boolean = false,
    val searched: Boolean = false,
    val canLoadMore: Boolean = false,
    val error: String? = null,
)

/** Temporary search state only. It has no persistence callback. */
internal class RelatedSourcesSearch(
    private val scope: CoroutineScope,
    private val loadOptions: suspend (String) -> AppResult<List<OptionGroup>>,
    private val search: suspend (String, String, List<String>, Int, String?) -> AppResult<ComicPage>,
) {
    private val mutableState = MutableStateFlow(RelatedSearchState())
    val state = mutableState.asStateFlow()
    private var source: ComicSourceInfo? = null
    private var query = ""
    private var generation = 0L
    private var job: Job? = null
    private var options = emptyList<String>()
    private var page = 0
    private var next: String? = null

    fun configure(source: ComicSourceInfo?, query: String) {
        if (this.source == source && this.query == query) return
        invalidate()
        this.source = source
        this.query = query
        options = emptyList()
        page = 0
        next = null
        mutableState.value = RelatedSearchState()
    }

    fun invalidate() {
        generation++
        job?.cancel()
        job = null
    }

    fun run(loadMore: Boolean = false) {
        val selected = source?.takeIf { it.enabled && it.hasSearch } ?: return
        val keyword = query.trim().takeIf(String::isNotEmpty) ?: return
        if (mutableState.value.loading || (loadMore && !mutableState.value.canLoadMore)) return
        invalidate()
        val request = generation
        val requestedPage = if (loadMore) page + 1 else 1
        val requestedNext = if (loadMore) next else null
        mutableState.value =
            if (loadMore) {
                mutableState.value.copy(loading = true, error = null)
            } else {
                RelatedSearchState(loading = true)
            }
        job =
            scope.launch {
                try {
                    val requestOptions =
                        if (loadMore) {
                            options
                        } else {
                            when (val result = loadOptions(selected.key)) {
                                is AppResult.Success -> {
                                    relatedSourceDefaults(result.value)
                                }

                                is AppResult.Failure -> {
                                    currentCoroutineContext().ensureActive()
                                    if (generation == request) fail(result.message)
                                    return@launch
                                }
                            }
                        }
                    currentCoroutineContext().ensureActive()
                    if (generation != request) return@launch
                    val result = search(selected.key, keyword, requestOptions, requestedPage, requestedNext)
                    currentCoroutineContext().ensureActive()
                    if (generation != request) return@launch
                    when (result) {
                        is AppResult.Failure -> {
                            fail(result.message)
                        }

                        is AppResult.Success -> {
                            val value = result.value
                            val incoming = value.comics.filter { it.id.isNotBlank() && it.sourceKey == selected.key }
                            val previous = if (loadMore) mutableState.value.comics else emptyList()
                            val merged = (previous + incoming).distinctBy(Comic::key)
                            val cursor = value.next?.takeIf(String::isNotBlank)
                            val more =
                                if (value.usesNext) {
                                    cursor != null && cursor != requestedNext
                                } else {
                                    value.maxPage?.let { requestedPage < it } ?: (merged.size > previous.size)
                                }
                            options = requestOptions
                            page = requestedPage
                            next = cursor
                            mutableState.value = RelatedSearchState(merged, searched = true, canLoadMore = more)
                        }
                    }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    if (generation == request) fail(error.message.orEmpty())
                }
            }
    }

    private fun fail(message: String) {
        mutableState.value = mutableState.value.copy(loading = false, searched = true, error = message)
    }
}
