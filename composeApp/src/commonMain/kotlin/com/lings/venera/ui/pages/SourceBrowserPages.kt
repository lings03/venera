package com.lings.venera.ui.pages

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.aggregated
import com.lings.venera.generated.resources.are_you_sure_you_want_to_clear_your_history
import com.lings.venera.generated.resources.categories
import com.lings.venera.generated.resources.clear
import com.lings.venera.generated.resources.clear_search_history
import com.lings.venera.generated.resources.comic_title_author_or_tag
import com.lings.venera.generated.resources.default
import com.lings.venera.generated.resources.delete
import com.lings.venera.generated.resources.explore
import com.lings.venera.generated.resources.failed_to_load
import com.lings.venera.generated.resources.failed_to_load_ranking
import com.lings.venera.generated.resources.filter
import com.lings.venera.generated.resources.install_and_enable_a_source_that_supports_search_first
import com.lings.venera.generated.resources.load_more
import com.lings.venera.generated.resources.more_content
import com.lings.venera.generated.resources.more_e7c95b
import com.lings.venera.generated.resources.next
import com.lings.venera.generated.resources.no_category_content
import com.lings.venera.generated.resources.no_ranking_content
import com.lings.venera.generated.resources.no_results_found
import com.lings.venera.generated.resources.no_searchable_comic_sources
import com.lings.venera.generated.resources.operation_failed
import com.lings.venera.generated.resources.previous
import com.lings.venera.generated.resources.ranking
import com.lings.venera.generated.resources.recommendations
import com.lings.venera.generated.resources.retry
import com.lings.venera.generated.resources.search
import com.lings.venera.generated.resources.search_all_comic_sources
import com.lings.venera.generated.resources.search_failed
import com.lings.venera.generated.resources.search_history
import com.lings.venera.generated.resources.suggestions
import com.lings.venera.generated.resources.try_another_keyword_or_comic_source
import com.lings.venera.generated.resources.unknown_error
import com.lings.venera.i18n.TagSuggestion
import com.lings.venera.i18n.localizedString
import com.lings.venera.i18n.sourceTr
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.ExplorePageContent
import com.lings.venera.model.OptionGroup
import com.lings.venera.model.SelectOption
import com.lings.venera.settings.SearchHistoryEntry
import com.lings.venera.settings.explorePageDisplayMode
import com.lings.venera.settings.hasExplorePageDisplayMode
import com.lings.venera.settings.initializeExplorePageDisplayMode
import com.lings.venera.settings.toggleExplorePageDisplayMode
import com.lings.venera.settings.withoutBlockedTags
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.LocalNavigationPageVisible
import com.lings.venera.ui.LocalVeneraPageBackdrop
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppMenuButton
import com.lings.venera.ui.components.AppSearchField
import com.lings.venera.ui.components.AppTabRow
import com.lings.venera.ui.components.ComicCard
import com.lings.venera.ui.components.ComicGrid
import com.lings.venera.ui.components.ComicGridSkeleton
import com.lings.venera.ui.components.ComicShelf
import com.lings.venera.ui.components.ComicShelfEntry
import com.lings.venera.ui.components.ExploreSectionsSkeleton
import com.lings.venera.ui.components.GroupedListSkeleton
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.RefreshContainer
import com.lings.venera.ui.components.SectionHeader
import com.lings.venera.ui.components.SectionTitle
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.components.comicCardCompactWidth
import com.lings.venera.ui.components.horizontalWheelScroll
import com.lings.venera.ui.components.isBlockedBy
import com.lings.venera.ui.components.isNearPaginationEnd
import com.lings.venera.ui.navigation.LocalRootNavigationBottomPadding
import com.lings.venera.ui.navigation.withRootNavigationBottomPadding
import com.lings.venera.ui.toAppRoute
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.animation.AnimatedVisibility as ComposeAnimatedVisibility
import com.lings.venera.ui.components.VeneraIconButton as IconButton

private data class SearchSourceTab(
    val sourceKey: String?,
    val label: String,
)

private data class SearchSuggestionQuery(
    val sourceKey: String,
    val token: String,
    val localizationRevision: Long,
)

private data class SearchSuggestionResult(
    val query: SearchSuggestionQuery? = null,
    val suggestions: List<TagSuggestion> = emptyList(),
)

@Composable
private fun UnscopedAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition,
    exit: ExitTransition,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    ComposeAnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = enter,
        exit = exit,
        content = content,
    )
}

@Composable
fun SearchPage(
    container: AppContainer,
    route: AppRoute.Search,
    onBack: () -> Unit,
    openComic: (Comic) -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val installedSources by container.sourceService.sources.collectAsState()
    var query by remember(route) { mutableStateOf(route.initialQuery) }
    var selectedSourceKey by remember(route) {
        mutableStateOf(
            route.sourceKey
                ?: settings.defaultSearchTarget?.takeUnless { target -> target == "_aggregated_" },
        )
    }
    var resultPages by remember(route) { mutableStateOf<Map<Int, List<Comic>>>(emptyMap()) }
    var nextBySource by remember(route) { mutableStateOf<Map<String, String?>>(emptyMap()) }
    var exhaustedSources by remember(route) { mutableStateOf<Set<String>>(emptySet()) }
    var canLoadMore by remember(route) { mutableStateOf(true) }
    var loading by remember(route) { mutableStateOf(false) }
    var refreshing by remember(route) { mutableStateOf(false) }
    var loadingMore by remember(route) { mutableStateOf(false) }
    var preparingSources by remember(route) { mutableStateOf(false) }
    var searched by remember(route) { mutableStateOf(false) }
    var lastSearchedQuery by remember(route) { mutableStateOf("") }
    var lastSearchRequest by remember(route) { mutableStateOf<SearchRequest?>(null) }
    var error by remember(route) { mutableStateOf<String?>(null) }
    var sourceFailures by remember(route) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var operationMessage by remember(route) { mutableStateOf<String?>(null) }
    var page by remember(route) { mutableIntStateOf(1) }
    var optionGroups by remember(route) { mutableStateOf<Map<String, List<OptionGroup>>>(emptyMap()) }
    var optionGroupVersions by remember(route) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var selectedOptions by remember(route) { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var pendingRestore by remember(route) { mutableStateOf<SearchHistoryEntry?>(null) }
    var confirmClearHistory by remember(route) { mutableStateOf(false) }
    var searchExpanded by remember(route) { mutableStateOf(route.initialQuery.isBlank()) }
    var filtersExpanded by remember(route) { mutableStateOf(false) }
    var suggestionResult by remember(route) { mutableStateOf(SearchSuggestionResult()) }
    val scope = rememberCoroutineScope()
    val resultGridState = rememberLazyGridState()
    val historyScrollState = rememberScrollState()
    val suggestionsListState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val leaveSearch = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onBack()
    }
    val taskController = remember(route) { SearchTaskController() }
    val suggestionSelectionController = remember(route) { SearchSuggestionSelectionController() }
    val paginationRequestGuard = remember(route) { PaginationRequestGuard() }
    val unknownError = stringResource(Res.string.unknown_error)
    val operationFailed = stringResource(Res.string.operation_failed)
    AppFeedbackEffect(operationMessage) { operationMessage = null }
    val configuredSourceKeys = settings.searchSources
    val configuredSources =
        remember(installedSources, configuredSourceKeys) {
            val orderByKey = configuredSourceKeys?.withIndex()?.associate { (index, key) -> key to index }
            installedSources
                .filter { source ->
                    source.enabled &&
                        source.hasSearch &&
                        (configuredSourceKeys == null || source.key in configuredSourceKeys)
                }.let { sources ->
                    if (orderByKey == null) {
                        sources
                    } else {
                        sources.sortedBy { source -> orderByKey[source.key] ?: Int.MAX_VALUE }
                    }
                }
        }
    val availableSources =
        remember(configuredSources, installedSources, selectedSourceKey) {
            buildList {
                addAll(configuredSources)
                installedSources
                    .firstOrNull { source ->
                        source.enabled && source.hasSearch && source.key == selectedSourceKey
                    }?.takeUnless { selected -> configuredSources.any { source -> source.key == selected.key } }
                    ?.let(::add)
            }
        }
    val sources =
        remember(availableSources, selectedSourceKey) {
            selectedSourceKey?.let { selected ->
                listOfNotNull(availableSources.firstOrNull { source -> source.key == selected })
            } ?: availableSources
        }
    val availableSourceKeys = remember(availableSources) { availableSources.map(ComicSourceInfo::key) }
    val sourceDescriptors = remember(sources) { sources.map { source -> source.key to source.version } }
    val sourceIdMatchers =
        remember(installedSources) {
            installedSources
                .mapNotNull { source ->
                    source.idMatcher
                        ?.let { pattern -> runCatching { Regex(pattern) }.getOrNull() }
                        ?.let { matcher -> source.key to matcher }
                }.toMap()
        }
    val rawResults =
        remember(resultPages, page, settings.comicListDisplayMode) {
            searchResultsForDisplay(
                resultPages = resultPages,
                page = page,
                continuous = settings.comicListDisplayMode == "continuous",
            )
        }
    val results =
        remember(rawResults, settings.blockedWords, settings.blockedTags) {
            rawResults
                .filterNot { comic -> comic.isBlockedBy(settings.blockedWords) }
                .withoutBlockedTags(settings.blockedTags)
        }

    AppConfirmDialog(
        show = confirmClearHistory,
        title = stringResource(Res.string.clear_search_history),
        message = stringResource(Res.string.are_you_sure_you_want_to_clear_your_history),
        confirmText = stringResource(Res.string.clear),
        destructive = true,
        onDismissRequest = { confirmClearHistory = false },
        onConfirm = {
            confirmClearHistory = false
            scope.launch {
                try {
                    container.settingsStore.clearSearchHistory()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (throwable: Throwable) {
                    AppLogger.warning("Search", "Failed to clear search history", throwable)
                    operationMessage = operationFailed
                }
            }
        },
    )

    suspend fun performSearch(
        request: SearchRequest,
        reset: Boolean,
        fromPullRefresh: Boolean,
        generation: Long,
    ) {
        if (!taskController.isCurrent(generation)) return
        val requestedQuery = request.query
        val requestedSources = request.sources
        val requestedOptions = request.options
        val requestedLanguage = request.automaticLanguage
        val pagesBeforeSearch = resultPages
        val preserveResults =
            fromPullRefresh && requestedQuery == lastSearchedQuery && pagesBeforeSearch.isNotEmpty()
        val targetPage = if (reset) 1 else nextSearchPage(resultPages)
        if (!reset) {
            val requestCursor =
                requestedSources.joinToString(separator = "\u0000") { source ->
                    "${source.key}\u0001${nextBySource[source.key].orEmpty()}"
                }
            if (!paginationRequestGuard.tryAcquire(targetPage, requestCursor)) return
        }
        loading = true
        refreshing = fromPullRefresh
        loadingMore = !reset
        try {
            if (reset && requestedQuery.looksLikeWebUrl()) {
                val resolved = container.sourceService.resolveLink(requestedQuery)
                if (!taskController.isCurrent(generation)) return
                if (resolved is AppResult.Success && resolved.value != null) {
                    val key = resolved.value
                    openComic(Comic(id = key.id, sourceKey = key.sourceKey, title = key.id, cover = ""))
                    return
                }
            }
            if (reset) {
                val matchedSource =
                    withContext(Dispatchers.Default) {
                        matchingSearchIdSource(installedSources, sourceIdMatchers, requestedQuery)
                    }
                if (!taskController.isCurrent(generation)) return
                matchedSource?.let { source ->
                    openComic(
                        Comic(
                            id = requestedQuery,
                            sourceKey = source.key,
                            title = requestedQuery,
                            cover = "",
                        ),
                    )
                    return
                }
            }
            if (reset && !fromPullRefresh) resultGridState.requestScrollToItem(0)
            searched = true
            lastSearchedQuery = requestedQuery
            lastSearchRequest = request
            if (reset) {
                paginationRequestGuard.reset()
                if (!preserveResults) {
                    sourceFailures = emptyMap()
                    error = null
                    page = 1
                    resultPages = emptyMap()
                    nextBySource = emptyMap()
                    exhaustedSources = emptySet()
                    canLoadMore = true
                }
            }
            val requestSources =
                requestedSources.filter { source -> reset || source.key !in exhaustedSources }
            if (requestSources.isEmpty()) {
                canLoadMore = false
                return
            }
            val responses =
                coroutineScope {
                    requestSources
                        .map { source ->
                            async {
                                val response: AppResult<ComicPage> =
                                    try {
                                        container.sourceService.search(
                                            source.key,
                                            requestedQuery.withAutomaticLanguage(
                                                requestedLanguage,
                                                source.key,
                                            ),
                                            options = requestedOptions[source.key].orEmpty(),
                                            page = targetPage,
                                            next = if (reset) null else nextBySource[source.key],
                                        )
                                    } catch (cancellation: CancellationException) {
                                        throw cancellation
                                    } catch (throwable: Throwable) {
                                        AppLogger.warning(
                                            "Search",
                                            "${source.key} failed to search",
                                            throwable,
                                        )
                                        AppResult.Failure(throwable.message ?: unknownError, throwable)
                                    }
                                source.key to response
                            }
                        }.awaitAll()
                }
            if (!taskController.isCurrent(generation)) return
            val existingComicKeys =
                if (reset) {
                    emptySet()
                } else {
                    pagesBeforeSearch.values.flatten().mapTo(mutableSetOf(), Comic::key)
                }
            val comics =
                withContext(Dispatchers.Default) {
                    responses
                        .asSequence()
                        .mapNotNull { (_, response) ->
                            when (response) {
                                is AppResult.Success -> response.value
                                is AppResult.Failure -> null
                            }
                        }.flatMap { response -> response.comics.asSequence() }
                        .filter { comic -> comic.key !in existingComicKeys }
                        .distinctBy { comic -> comic.sourceKey to comic.id }
                        .toList()
                }
            if (!taskController.isCurrent(generation)) return
            val failures = responses.map { (_, response) -> response }.filterIsInstance<AppResult.Failure>()
            sourceFailures = updateSearchFailures(sourceFailures, requestedSources, responses, reset)
            val failureMessage = sourceFailures.values.takeIf { it.isNotEmpty() }?.joinToString("\n")
            error = failureMessage
            if (
                preserveResults &&
                pagesBeforeSearch.values.any(List<Comic>::isNotEmpty) &&
                comics.isEmpty() &&
                failures.isNotEmpty()
            ) {
                error = failureMessage
                return
            }
            val updatedNext =
                if (reset) mutableMapOf() else nextBySource.toMutableMap()
            val updatedExhausted = if (reset) mutableSetOf() else exhaustedSources.toMutableSet()
            responses.forEach { (sourceKey, response) ->
                when (response) {
                    is AppResult.Success -> {
                        val previousNext = if (reset) null else nextBySource[sourceKey]
                        val hasNovelContent =
                            response.value.comics.any { comic -> comic.key !in existingComicKeys }
                        updatedNext[sourceKey] = response.value.next
                        if (
                            canContinuePagination(
                                targetPage = targetPage,
                                receivedContent = response.value.comics.isNotEmpty(),
                                hasNovelContent = hasNovelContent,
                                usesNext = response.value.usesNext,
                                next = response.value.next,
                                previousNext = previousNext,
                                maxPage = response.value.maxPage,
                            )
                        ) {
                            updatedExhausted -= sourceKey
                        } else {
                            updatedExhausted += sourceKey
                        }
                    }

                    is AppResult.Failure -> {
                        updatedExhausted += sourceKey
                    }
                }
            }
            nextBySource = updatedNext
            exhaustedSources = updatedExhausted
            canLoadMore = requestedSources.any { source -> source.key !in updatedExhausted }
            if (!reset && comics.isEmpty()) {
                if (failures.isNotEmpty()) error = failureMessage
                return
            }
            val updatedPages =
                if (reset) {
                    mapOf(1 to comics)
                } else {
                    resultPages + (targetPage to comics)
                }
            if (!reset && settings.comicListDisplayMode == "paging") resultGridState.requestScrollToItem(0)
            resultPages = updatedPages
            page = targetPage
            error = failureMessage
            if (reset && !fromPullRefresh) {
                try {
                    // Aggregated searches have no single source, so no options apply.
                    val single = requestedSources.singleOrNull()?.takeIf { selectedSourceKey != null }
                    container.settingsStore.addSearchHistory(
                        keyword = requestedQuery,
                        sourceKey = single?.key,
                        options = single?.let { requestedOptions[it.key] }.orEmpty(),
                    )
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (throwable: Throwable) {
                    AppLogger.warning("Search", "Failed to save search history", throwable)
                    operationMessage = operationFailed
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            AppLogger.warning("Search", "Failed to search comics", throwable)
            if (taskController.isCurrent(generation)) {
                if (reset && !preserveResults) {
                    searched = true
                    lastSearchRequest = request
                    lastSearchedQuery = requestedQuery
                    resultPages = emptyMap()
                    nextBySource = emptyMap()
                    exhaustedSources = emptySet()
                    sourceFailures = emptyMap()
                    page = 1
                    canLoadMore = false
                }
                error = throwable.message ?: unknownError
            }
        } finally {
            if (taskController.isCurrent(generation)) {
                loading = false
                refreshing = false
                loadingMore = false
                taskController.activeQuery = null
                taskController.job = null
            }
        }
    }

    fun search(
        reset: Boolean,
        fromPullRefresh: Boolean = false,
        reuseLastRequest: Boolean = false,
    ) {
        if (preparingSources) return
        val request =
            resolveSearchRequest(
                reset = reset,
                reuseLastRequest = reuseLastRequest || fromPullRefresh,
                previous = lastSearchRequest,
                query = query,
                sources = sources,
                options = selectedOptions,
                automaticLanguage = settings.autoAddLanguageFilter,
            ) ?: return
        filtersExpanded = false
        val activeJob = taskController.job
        if (activeJob?.isActive == true) {
            if (!reset || taskController.activeQuery == request.query) return
            activeJob.cancel()
        }
        suggestionSelectionController.invalidate()
        val generation = taskController.begin(request.query)
        taskController.job =
            scope.launch {
                performSearch(
                    request = request,
                    reset = reset,
                    fromPullRefresh = fromPullRefresh,
                    generation = generation,
                )
            }
    }

    fun restoreHistoryEntry(entry: SearchHistoryEntry) {
        // A source that is gone, disabled or no longer searchable falls back to aggregated.
        val target = entry.sourceKey?.takeIf { key -> key in availableSourceKeys }
        query = entry.keyword
        if (target == selectedSourceKey) {
            if (target != null) {
                // Same tab: the source effect will not rerun, so apply the options here.
                val groups = optionGroups[target].orEmpty()
                selectedOptions = selectedOptions + (target to restoredSearchOptions(entry.options, groups))
            }
            search(reset = true)
        } else {
            // The source effect seeds the options after loading them, then runs the search.
            pendingRestore = entry.takeIf { target != null }
            selectedSourceKey = target
        }
    }

    LaunchedEffect(availableSourceKeys) {
        if (selectedSourceKey != null && selectedSourceKey !in availableSourceKeys) {
            selectedSourceKey = null
        }
    }

    LaunchedEffect(selectedSourceKey, sourceDescriptors) {
        taskController.invalidate()
        suggestionSelectionController.invalidate()
        lastSearchRequest = null
        sourceFailures = emptyMap()
        paginationRequestGuard.reset()
        preparingSources = true
        loading = query.isNotBlank() && sources.isNotEmpty()
        refreshing = false
        loadingMore = false
        resultPages = emptyMap()
        nextBySource = emptyMap()
        exhaustedSources = emptySet()
        canLoadMore = true
        page = 1
        searched = false
        error = null

        val sourcesToLoad = sources.filter { source -> optionGroupVersions[source.key] != source.version }
        val loadedOptions =
            sourcesToLoad
                .map { source ->
                    async {
                        try {
                            when (val result = container.sourceService.searchOptions(source.key)) {
                                is AppResult.Success -> Triple(source.key, source.version, result.value)
                                is AppResult.Failure -> null
                            }
                        } catch (cancellation: CancellationException) {
                            throw cancellation
                        } catch (throwable: Throwable) {
                            AppLogger.warning(
                                "Search",
                                "Failed to load search options for ${source.key}",
                                throwable,
                            )
                            null
                        }
                    }
                }.awaitAll()
                .filterNotNull()
        val updatedGroups = optionGroups.toMutableMap()
        val updatedVersions = optionGroupVersions.toMutableMap()
        loadedOptions.forEach { (sourceKey, version, groups) ->
            updatedGroups[sourceKey] = groups
            updatedVersions[sourceKey] = version
        }
        val updatedSelections = selectedOptions.toMutableMap()
        sources.forEach { source ->
            val groups = updatedGroups[source.key].orEmpty()
            val currentSelections = updatedSelections[source.key]
            val restore = pendingRestore?.takeIf { it.sourceKey == source.key }
            if (restore != null) {
                updatedSelections[source.key] = restoredSearchOptions(restore.options, groups)
            } else if (currentSelections == null || currentSelections.size != groups.size) {
                updatedSelections[source.key] =
                    if (source.key == route.sourceKey && route.initialOptions.size == groups.size) {
                        route.initialOptions
                    } else {
                        groups.map(OptionGroup::defaultSelection)
                    }
            }
        }
        if (updatedGroups != optionGroups) optionGroups = updatedGroups
        if (updatedVersions != optionGroupVersions) optionGroupVersions = updatedVersions
        if (updatedSelections != selectedOptions) selectedOptions = updatedSelections
        pendingRestore = null
        preparingSources = false
        if (query.isNotBlank() && sources.isNotEmpty()) {
            search(reset = true)
        } else {
            loading = false
        }
    }

    val suggestionSource = sources.singleOrNull()?.takeIf { source -> source.enableTagsSuggestions }
    val contentLocalizationState by container.contentLocalization.state.collectAsState()
    val suggestionQuery =
        remember(
            query,
            lastSearchedQuery,
            suggestionSource?.key,
            contentLocalizationState.revision,
        ) {
            val normalizedQuery = query.trim()
            if (suggestionSource == null || normalizedQuery.isEmpty() || normalizedQuery == lastSearchedQuery) {
                null
            } else {
                SearchSuggestionQuery(
                    sourceKey = suggestionSource.key,
                    token = normalizedQuery.substringAfterLast(' '),
                    localizationRevision = contentLocalizationState.revision,
                )
            }
        }
    LaunchedEffect(suggestionQuery) {
        if (suggestionQuery == null) {
            suggestionResult = SearchSuggestionResult()
            return@LaunchedEffect
        }
        delay(SEARCH_SUGGESTION_DEBOUNCE_MILLIS.milliseconds)
        val suggestions =
            try {
                withContext(Dispatchers.Default) {
                    container.contentLocalization.tagSuggestions(suggestionQuery.token)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                AppLogger.warning("Search", "Failed to build tag suggestions", throwable)
                emptyList()
            }
        suggestionResult = SearchSuggestionResult(query = suggestionQuery, suggestions = suggestions)
    }
    val suggestions =
        suggestionResult.suggestions.takeIf { suggestionResult.query == suggestionQuery }.orEmpty()
    val aggregatedLabel = stringResource(Res.string.aggregated)
    val sourceTabs =
        remember(availableSources, aggregatedLabel) {
            buildList {
                add(SearchSourceTab(sourceKey = null, label = aggregatedLabel))
                availableSources.forEach { source ->
                    add(SearchSourceTab(sourceKey = source.key, label = source.name))
                }
            }
        }
    val selectedTabIndex =
        selectedSourceKey?.let { key ->
            availableSources.indexOfFirst { source -> source.key == key }.takeIf { it >= 0 }?.plus(1)
        } ?: 0
    val sourceTabLabels = remember(sourceTabs) { sourceTabs.map(SearchSourceTab::label) }
    val filterSource = sources.singleOrNull()
    val filterGroups = filterSource?.let { source -> optionGroups[source.key].orEmpty() }.orEmpty()
    val hasFilters = filterSource != null && filterGroups.isNotEmpty()
    val normalizedQuery = query.trim()
    val canSubmit =
        !preparingSources && normalizedQuery.isNotEmpty() &&
            (!loading || taskController.activeQuery != normalizedQuery)

    LaunchedEffect(hasFilters) {
        if (!hasFilters) filtersExpanded = false
    }

    fun updateSearchOptions(index: Int, group: OptionGroup, optionValue: String) {
        val sourceKey = filterSource?.key ?: return
        val values = selectedOptions[sourceKey].orEmpty().toMutableList()
        while (values.size <= index) values += group.defaultSelection()
        values[index] = group.select(values[index], optionValue)
        selectedOptions = selectedOptions + (sourceKey to values)
    }

    PageScaffold(
        title =
            if (selectedSourceKey == null) {
                stringResource(Res.string.search)
            } else {
                sources.firstOrNull()?.name ?: stringResource(Res.string.search)
            },
        onBack = leaveSearch,
        isContentScrolled =
            when {
                suggestions.isNotEmpty() -> suggestionsListState.canScrollBackward
                results.isNotEmpty() -> resultGridState.canScrollBackward
                else -> historyScrollState.canScrollBackward
            },
        bottomContent = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                ) {
                    SearchBar(
                        modifier = Modifier.fillMaxWidth(),
                        insideMargin = DpSize(width = 16.dp, height = 6.dp),
                        inputField = {
                            AppSearchField(
                                query = query,
                                onQueryChange = {
                                    suggestionSelectionController.invalidate()
                                    query = it
                                    filtersExpanded = false
                                },
                                onSearch = {
                                    if (canSubmit) {
                                        search(reset = true)
                                        focusManager.clearFocus()
                                    }
                                },
                                expanded = searchExpanded,
                                onExpandedChange = {
                                    searchExpanded = it
                                    if (it) filtersExpanded = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = stringResource(Res.string.comic_title_author_or_tag),
                                trailingIcon = {
                                    Row(
                                        modifier = Modifier.padding(end = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        UnscopedAnimatedVisibility(
                                            visible = query.isNotEmpty(),
                                            enter = fadeIn(animationSpec = tween(durationMillis = 100)),
                                            exit = fadeOut(animationSpec = tween(durationMillis = 100)),
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    suggestionSelectionController.invalidate()
                                                    query = ""
                                                    filtersExpanded = false
                                                },
                                                minWidth = 48.dp,
                                                minHeight = 48.dp,
                                            ) {
                                                Icon(
                                                    MiuixIcons.Symbol.Close1.vector,
                                                    contentDescription = stringResource(Res.string.clear),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                search(reset = true)
                                                focusManager.clearFocus()
                                            },
                                            enabled = canSubmit,
                                            minWidth = 48.dp,
                                            minHeight = 48.dp,
                                        ) {
                                            if (loading && taskController.activeQuery == normalizedQuery) {
                                                InfiniteProgressIndicator(size = 22.dp)
                                            } else {
                                                Icon(
                                                    MiuixIcons.Symbol.Search.vector,
                                                    contentDescription = stringResource(Res.string.search),
                                                    modifier = Modifier.size(22.dp),
                                                    tint =
                                                        MiuixTheme.colorScheme.onSurfaceContainerHigh.copy(
                                                            alpha = if (canSubmit) 1F else 0.38F,
                                                        ),
                                                )
                                            }
                                        }
                                    }
                                },
                            )
                        },
                        onExpandedChange = {
                            searchExpanded = it
                            if (it) filtersExpanded = false else leaveSearch()
                        },
                        expanded = searchExpanded,
                        content = {},
                    )
                    if (availableSources.isNotEmpty()) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 16.dp,
                                        end = if (hasFilters) 8.dp else 16.dp,
                                    ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppTabRow(
                                tabs = sourceTabLabels,
                                selectedTabIndex = selectedTabIndex,
                                onTabSelected = { index ->
                                    filtersExpanded = false
                                    suggestionSelectionController.invalidate()
                                    selectedSourceKey = sourceTabs.getOrNull(index)?.sourceKey
                                },
                                modifier = Modifier.weight(1F),
                            )
                            if (hasFilters) {
                                AppMenuButton(
                                    entries =
                                        listOf(
                                            optionMenuEntry(
                                                groups = filterGroups,
                                                selectedValues = selectedOptions[filterSource.key].orEmpty(),
                                                enabled = !loading,
                                                label = { sourceTr(it, filterSource) },
                                                onOptionSelected = ::updateSearchOptions,
                                            ),
                                        ),
                                    collapseOnSelection = false,
                                    onExpandedChange = { expanded ->
                                        if (expanded) {
                                            searchExpanded = false
                                            focusManager.clearFocus()
                                        }
                                    },
                                ) {
                                    Icon(
                                        MiuixIcons.Symbol.Filter.vector,
                                        contentDescription = stringResource(Res.string.filter),
                                    )
                                }
                            }
                        }
                    }
                }
                if (showSearchPagination(settings.comicListDisplayMode, resultPages)) {
                    SearchPagination(
                        page = page,
                        previousEnabled = page > 1 && !loading,
                        nextEnabled =
                            !loading && (resultPages.containsKey(page + 1) || canLoadMore),
                        onPrevious = {
                            resultGridState.requestScrollToItem(0)
                            page--
                        },
                        onNext = {
                            if (resultPages.containsKey(page + 1)) {
                                resultGridState.requestScrollToItem(0)
                                page++
                            } else {
                                search(reset = false)
                            }
                        },
                    )
                }
                if (resultPages.values.any(List<Comic>::isNotEmpty)) {
                    error?.let { failure ->
                        SourceLoadFailure(
                            message = failure,
                            enabled = !loading,
                            onRetry = {
                                search(reset = true, fromPullRefresh = true, reuseLastRequest = true)
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        },
    ) { padding ->
        val listPadding =
            PaddingValues(
                start = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            )
        RefreshContainer(
            isRefreshing = refreshing,
            onRefresh = { search(reset = true, fromPullRefresh = true) },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding()),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1F)) {
                    when {
                        suggestions.isNotEmpty() -> {
                            SearchSuggestions(
                                suggestions = suggestions,
                                state = suggestionsListState,
                                contentPadding = listPadding,
                                modifier = Modifier.fillMaxSize(),
                                onSuggestionClick = { suggestion ->
                                    val source = suggestionSource ?: return@SearchSuggestions
                                    val selection = suggestionSelectionController.begin(query, source.key)
                                    scope.launch {
                                        val fallback = suggestion.defaultSearchInsertion()
                                        val insertion =
                                            try {
                                                val callback =
                                                    container.sourceService.tagSuggestionSelected(
                                                        source.key,
                                                        suggestion.namespace,
                                                        suggestion.tag,
                                                    )
                                                (callback as? AppResult.Success)?.value ?: fallback
                                            } catch (cancellation: CancellationException) {
                                                throw cancellation
                                            } catch (throwable: Throwable) {
                                                AppLogger.warning(
                                                    "Search",
                                                    "Failed to apply tag suggestion",
                                                    throwable,
                                                )
                                                fallback
                                            }
                                        if (
                                            suggestionSelectionController.isCurrent(
                                                selection,
                                                query,
                                                sources.singleOrNull()?.key,
                                            )
                                        ) {
                                            query = selection.query.replaceSuggestion(suggestion, insertion)
                                        }
                                    }
                                },
                            )
                        }

                        loading && results.isEmpty() -> {
                            ComicGridSkeleton(modifier = Modifier.fillMaxSize().padding(padding))
                        }

                        error != null && rawResults.isEmpty() -> {
                            MessageState(
                                stringResource(Res.string.search_failed),
                                message = error.orEmpty(),
                                modifier = Modifier.fillMaxSize().padding(padding),
                                action = {
                                    AppInlineAction(
                                        text = stringResource(Res.string.retry),
                                        tone = AppActionTone.Primary,
                                        enabled = !loading,
                                        onClick = { search(reset = true, reuseLastRequest = true) },
                                    )
                                },
                            )
                        }

                        results.isNotEmpty() -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                ComicGrid(
                                    comics = results,
                                    state = resultGridState,
                                    contentPadding = listPadding,
                                    onComicClick = openComic,
                                    modifier = Modifier.weight(1F),
                                    loadingMore = loadingMore,
                                    onLoadMore =
                                        if (settings.comicListDisplayMode == "continuous" && canLoadMore) {
                                            { search(reset = false) }
                                        } else {
                                            null
                                        },
                                )
                            }
                        }

                        searched && rawResults.isNotEmpty() -> {
                            MessageState(
                                stringResource(Res.string.no_results_found),
                                message = stringResource(Res.string.try_another_keyword_or_comic_source),
                                modifier = Modifier.fillMaxSize().padding(padding),
                                action =
                                    if (settings.comicListDisplayMode == "continuous" && canLoadMore) {
                                        {
                                            AppInlineAction(
                                                text = stringResource(Res.string.load_more),
                                                enabled = !loading,
                                                onClick = { search(reset = false) },
                                            )
                                        }
                                    } else {
                                        null
                                    },
                            )
                        }

                        sources.isEmpty() -> {
                            MessageState(
                                stringResource(Res.string.no_searchable_comic_sources),
                                message =
                                    stringResource(
                                        Res.string.install_and_enable_a_source_that_supports_search_first,
                                    ),
                                modifier = Modifier.fillMaxSize().padding(padding),
                            )
                        }

                        searched -> {
                            MessageState(
                                stringResource(Res.string.no_results_found),
                                message = stringResource(Res.string.try_another_keyword_or_comic_source),
                                modifier = Modifier.fillMaxSize().padding(padding),
                            )
                        }

                        else -> {
                            val history by container.settingsStore.searchHistoryEntries.collectAsState()
                            SearchHistory(
                                history = history,
                                sourceName = { key -> installedSources.firstOrNull { it.key == key }?.name },
                                scrollState = historyScrollState,
                                contentPadding = listPadding,
                                modifier = Modifier.fillMaxSize(),
                                onClear = { confirmClearHistory = true },
                                onCopy = { keyword ->
                                    scope.launch {
                                        try {
                                            container.platformServices.writeClipboardText(keyword)
                                        } catch (cancellation: CancellationException) {
                                            throw cancellation
                                        } catch (throwable: Throwable) {
                                            AppLogger.warning("Search", "Failed to copy search history", throwable)
                                            operationMessage = operationFailed
                                        }
                                    }
                                },
                                onDelete = { entry ->
                                    scope.launch {
                                        try {
                                            container.settingsStore.removeSearchHistoryEntry(entry)
                                        } catch (cancellation: CancellationException) {
                                            throw cancellation
                                        } catch (throwable: Throwable) {
                                            AppLogger.warning("Search", "Failed to remove search history", throwable)
                                            operationMessage = operationFailed
                                        }
                                    }
                                },
                                onSearch = { entry ->
                                    restoreHistoryEntry(entry)
                                    focusManager.clearFocus()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun optionMenuEntry(
    groups: List<OptionGroup>,
    selectedValues: List<String>,
    enabled: Boolean,
    label: @Composable (String) -> String = { it },
    onOptionSelected: (Int, OptionGroup, String) -> Unit,
): DropdownEntry =
    DropdownEntry(
        items =
            groups.mapIndexed { index, group ->
                val selection = group.options.filter { group.isSelected(selectedValues.getOrNull(index), it.value) }
                val selectionLabels = selection.take(2).map { label(it.label) }
                appMenuItem(
                    text = label(group.label).ifBlank { stringResource(Res.string.filter) },
                    icon = MiuixIcons.Symbol.Filter.vector,
                    summary = selectionLabels.joinToString(" · "),
                    enabled = enabled && group.options.isNotEmpty(),
                    onClick = {},
                ).copy(
                    children =
                        group.options.map { option ->
                            DropdownItem(
                                text = label(option.label),
                                enabled = enabled,
                                selected = group.isSelected(selectedValues.getOrNull(index), option.value),
                                onClick = { onOptionSelected(index, group, option.value) },
                            )
                        },
                )
            },
    )

@Composable
private fun SourceLoadFailure(
    message: String,
    enabled: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1F),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            AppInlineAction(
                text = stringResource(Res.string.retry),
                tone = AppActionTone.Primary,
                enabled = enabled,
                onClick = onRetry,
            )
        }
    }
}

@Composable
internal fun SearchSuggestions(
    suggestions: List<TagSuggestion>,
    onSuggestionClick: (TagSuggestion) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
) {
    LazyColumn(
        modifier = modifier,
        state = state,
        contentPadding =
            contentPadding.withRootNavigationBottomPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "search-suggestions-title") {
            SectionTitle(stringResource(Res.string.suggestions))
        }
        items(
            items = suggestions,
            key = { suggestion -> "suggestion:${suggestion.namespace}:${suggestion.tag}" },
        ) { suggestion ->
            val summary =
                listOfNotNull(
                    suggestion.translation.takeIf { value ->
                        value.isNotBlank() && !value.equals(suggestion.tag, ignoreCase = true)
                    },
                    suggestion.namespace.takeIf(String::isNotBlank),
                ).joinToString(" · ")
            Card(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = suggestion.tag,
                    summary = summary,
                    onClick = { onSuggestionClick(suggestion) },
                )
            }
        }
    }
}

@Composable
internal fun SearchPagination(
    page: Int,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(insideMargin = PaddingValues(horizontal = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = previousEnabled, onClick = onPrevious) {
                    Icon(
                        MiuixIcons.Symbol.ChevronBackward.vector,
                        contentDescription = stringResource(Res.string.previous),
                    )
                }
                Text(
                    text = page.toString(),
                    modifier = Modifier.widthIn(min = 44.dp),
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(enabled = nextEnabled, onClick = onNext) {
                    Icon(
                        MiuixIcons.Symbol.ChevronForward.vector,
                        contentDescription = stringResource(Res.string.next),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SearchHistory(
    history: List<SearchHistoryEntry>,
    onClear: () -> Unit,
    onCopy: (String) -> Unit,
    onDelete: (SearchHistoryEntry) -> Unit,
    onSearch: (SearchHistoryEntry) -> Unit,
    modifier: Modifier = Modifier,
    sourceName: (String) -> String? = { null },
    scrollState: ScrollState = rememberScrollState(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
) {
    val deleteLabel = stringResource(Res.string.delete)
    Column(
        modifier =
            modifier
                .verticalScroll(scrollState)
                .padding(
                    contentPadding.withRootNavigationBottomPadding(),
                ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The field hides its label while focused, so an empty page still says what can be searched.
        if (history.isEmpty()) {
            Text(
                text = stringResource(Res.string.comic_title_author_or_tag),
                modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
                textAlign = TextAlign.Center,
            )
            return@Column
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(
                stringResource(Res.string.search_history),
                modifier = Modifier.weight(1F),
            )
            IconButton(
                modifier = Modifier.size(48.dp),
                onClick = onClear,
            ) {
                Icon(
                    MiuixIcons.Symbol.Delete.vector,
                    contentDescription = stringResource(Res.string.clear_search_history),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            history.forEach { entry ->
                val source = entry.sourceKey?.let(sourceName)
                Card(
                    modifier =
                        Modifier
                            .widthIn(max = 288.dp)
                            .clip(RoundedCornerShape(CardDefaults.CornerRadius)),
                    insideMargin = PaddingValues(0.dp),
                    showIndication = true,
                    pressFeedbackType = PressFeedbackType.Sink,
                    onClick = { onSearch(entry) },
                    onLongPress = { onCopy(entry.keyword) },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // One line keeps every chip the same height, so the flow rows stay even.
                        Row(
                            modifier =
                                Modifier
                                    .widthIn(max = 240.dp)
                                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = entry.keyword,
                                modifier = Modifier.weight(1f, fill = false),
                                style = MiuixTheme.textStyles.body2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (source != null) {
                                Text(
                                    text = source,
                                    modifier = Modifier.padding(start = 6.dp).widthIn(max = 96.dp),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    style = MiuixTheme.textStyles.footnote1,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(
                            modifier = Modifier.size(48.dp),
                            onClick = { onDelete(entry) },
                        ) {
                            Icon(
                                MiuixIcons.Symbol.Close1.vector,
                                contentDescription = deleteLabel,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun searchResultsForDisplay(
    resultPages: Map<Int, List<Comic>>,
    page: Int,
    continuous: Boolean,
): List<Comic> {
    if (!continuous) return resultPages[page].orEmpty()
    val seenKeys = mutableSetOf<Pair<String, String>>()
    return buildList {
        resultPages.toSortedMap().values.forEach { comics ->
            comics.forEach { comic ->
                if (seenKeys.add(comic.sourceKey to comic.id)) add(comic)
            }
        }
    }
}

private const val SEARCH_SUGGESTION_DEBOUNCE_MILLIS = 140L

internal class ExplorePageState {
    val contentPages = mutableStateOf<Map<Int, ExplorePageContent>>(emptyMap())
    val error = mutableStateOf<String?>(null)
    val loading = mutableStateOf(false)
    val refreshing = mutableStateOf(false)
    val loadingMore = mutableStateOf(false)
    val page = mutableIntStateOf(1)
    val canLoadMore = mutableStateOf(true)
    val initialized = mutableStateOf(false)
    val paginationRequestGuard = PaginationRequestGuard()
}

@Composable
internal fun ExplorePage(
    container: AppContainer,
    route: AppRoute.Explore,
    onBack: (() -> Unit)?,
    openComic: (Comic) -> Unit,
    navigate: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
    retainedState: ExplorePageState? = null,
    active: Boolean = true,
    onDisplayModeSupportChanged: ((Boolean) -> Unit)? = null,
    rootPadding: PaddingValues = PaddingValues(0.dp),
    onContentScrolledChange: ((Boolean) -> Unit)? = null,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val sources by container.sourceService.sources.collectAsState()
    val navigationPageVisible = LocalNavigationPageVisible.current
    val pageActive = active && navigationPageVisible
    val displayMode = settings.explorePageDisplayMode(route.sourceKey, route.pageIndex)
    val pageType =
        remember(sources, route.sourceKey, route.pageIndex) {
            sources
                .firstOrNull { source -> source.key == route.sourceKey }
                ?.explorePages
                ?.firstOrNull { page -> page.index == route.pageIndex }
                ?.type
        }
    val pageState = retainedState ?: remember(route) { ExplorePageState() }
    var contentPages by pageState.contentPages
    var error by pageState.error
    var loading by pageState.loading
    var refreshing by pageState.refreshing
    var loadingMore by pageState.loadingMore
    var page by pageState.page
    var canLoadMore by pageState.canLoadMore
    var initialized by pageState.initialized
    val scope = rememberCoroutineScope()
    val unknownError = stringResource(Res.string.unknown_error)
    val gridState = rememberLazyGridState()
    val sectionListState = rememberLazyListState()
    val latestContentScrolledChange by rememberUpdatedState(onContentScrolledChange)
    val content =
        remember(contentPages, page, settings.comicListDisplayMode) {
            if (settings.comicListDisplayMode == "continuous") {
                mergeExplorePages(contentPages.toSortedMap().values.toList())
            } else {
                contentPages[page]
            }
        }
    val comics =
        remember(content) {
            content
                ?.let { value -> value.comics + value.sections.flatMap { it.comics } }
                .orEmpty()
        }
    val distinctComics = remember(comics) { comics.distinctBy { it.sourceKey to it.id } }
    val sectioned = content?.sections?.isNotEmpty() == true
    val contentScrolled = if (sectioned) sectionListState.canScrollBackward else gridState.canScrollBackward
    LaunchedEffect(sectioned, onContentScrolledChange != null) {
        snapshotFlow { if (sectioned) sectionListState.canScrollBackward else gridState.canScrollBackward }
            .distinctUntilChanged()
            .collect { latestContentScrolledChange?.invoke(it) }
    }
    val supportsDisplayModeToggle =
        !isSectionedExplorePage(pageType) && (content == null || content.sections.isEmpty())
    val hasStoredDisplayMode = settings.hasExplorePageDisplayMode(route.sourceKey, route.pageIndex)
    LaunchedEffect(route, supportsDisplayModeToggle) {
        onDisplayModeSupportChanged?.invoke(supportsDisplayModeToggle)
    }
    LaunchedEffect(route, supportsDisplayModeToggle, hasStoredDisplayMode) {
        if (supportsDisplayModeToggle && !hasStoredDisplayMode) {
            container.settingsStore.update { current ->
                current.initializeExplorePageDisplayMode(route.sourceKey, route.pageIndex)
            }
        }
    }

    suspend fun loadContent(
        nextPage: Boolean,
        fromPullRefresh: Boolean = false,
    ) {
        if (loading) return
        val targetPage = if (nextPage) page + 1 else 1
        val previousNext = if (nextPage) contentPages[page]?.next else null
        if (nextPage) {
            if (!pageState.paginationRequestGuard.tryAcquire(targetPage, previousNext)) return
        } else {
            pageState.paginationRequestGuard.reset()
        }
        loading = true
        refreshing = fromPullRefresh
        loadingMore = nextPage
        try {
            val result =
                container.sourceService.explore(
                    route.sourceKey,
                    route.pageIndex,
                    page = targetPage,
                    next = previousNext,
                )
            when (result) {
                is AppResult.Success -> {
                    val receivedContent =
                        result.value.comics.isNotEmpty() || result.value.sections.isNotEmpty()
                    val hasNovelContent =
                        !nextPage || hasNovelExploreContent(contentPages.values, result.value)
                    if (!nextPage || (receivedContent && hasNovelContent)) {
                        contentPages =
                            if (nextPage) {
                                contentPages + (targetPage to result.value)
                            } else {
                                mapOf(1 to result.value)
                            }
                        page = targetPage
                    }
                    canLoadMore =
                        canContinuePagination(
                            targetPage = targetPage,
                            receivedContent = receivedContent,
                            hasNovelContent = hasNovelContent,
                            usesNext = result.value.usesNext,
                            next = result.value.next,
                            previousNext = previousNext,
                            maxPage = result.value.maxPage,
                        )
                    error = null
                    initialized = true
                }

                is AppResult.Failure -> {
                    error = result.message
                    canLoadMore = false
                    initialized = true
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            AppLogger.warning("Explore", "Failed to load ${route.sourceKey}:${route.pageIndex}", throwable)
            error = throwable.message ?: unknownError
            canLoadMore = false
            initialized = true
        } finally {
            loading = false
            refreshing = false
            loadingMore = false
        }
    }

    fun load(
        nextPage: Boolean,
        fromPullRefresh: Boolean = false,
    ) {
        if (loading) return
        scope.launch { loadContent(nextPage, fromPullRefresh) }
    }

    LaunchedEffect(route, pageActive) {
        if (pageActive && !initialized) loadContent(false)
    }
    val paginationHeader: @Composable () -> Unit = {
        if (settings.comicListDisplayMode == "paging") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(enabled = page > 1 && !loading, onClick = { page-- }) {
                    Icon(
                        MiuixIcons.Symbol.ChevronBackward.vector,
                        contentDescription = stringResource(Res.string.previous),
                    )
                }
                Text("$page")
                IconButton(
                    enabled = !loading && (contentPages.containsKey(page + 1) || canLoadMore),
                    onClick = {
                        if (contentPages.containsKey(page + 1)) page++ else load(true)
                    },
                ) {
                    Icon(
                        MiuixIcons.Symbol.ChevronForward.vector,
                        contentDescription = localizedString(if (loading) "Loading" else "Next"),
                    )
                }
            }
        }
    }
    val pageContent: @Composable (PaddingValues) -> Unit = { padding ->
        val hasInlineError = error != null && comics.isNotEmpty()
        val errorTopPadding = if (hasInlineError) padding.calculateTopPadding() else 0.dp
        val rawListPadding =
            PaddingValues(
                start = 16.dp,
                top = padding.calculateTopPadding() - errorTopPadding + 8.dp,
                end = 16.dp,
                bottom =
                    (padding.calculateBottomPadding() - LocalRootNavigationBottomPadding.current)
                        .coerceAtLeast(0.dp) + 16.dp,
            )
        RefreshContainer(
            isRefreshing = refreshing,
            onRefresh = { load(nextPage = false, fromPullRefresh = true) },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding()),
        ) {
            when {
                (!initialized || loading) && comics.isEmpty() -> {
                    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                        when (resolveExploreSkeletonLayout(pageType, displayMode)) {
                            ExploreSkeletonLayout.Detailed -> {
                                ComicGridSkeleton(
                                    modifier = Modifier.weight(1F),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    displayMode = "detailed",
                                )
                            }

                            ExploreSkeletonLayout.Brief -> {
                                ComicGridSkeleton(
                                    modifier = Modifier.weight(1F),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    displayMode = "brief",
                                )
                            }

                            ExploreSkeletonLayout.Sections -> {
                                ExploreSectionsSkeleton(
                                    modifier = Modifier.weight(1F),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }

                error != null && comics.isEmpty() -> {
                    MessageState(
                        stringResource(Res.string.failed_to_load),
                        message = error.orEmpty(),
                        modifier = Modifier.padding(padding),
                        action = {
                            AppInlineAction(
                                text = stringResource(Res.string.retry),
                                tone = AppActionTone.Primary,
                                enabled = !loading,
                                onClick = { load(nextPage = false) },
                            )
                        },
                    )
                }

                else -> {
                    Column(modifier = Modifier.fillMaxSize().padding(top = errorTopPadding)) {
                        error?.let { failure ->
                            SourceLoadFailure(
                                message = failure,
                                enabled = !loading,
                                onRetry = { load(nextPage = false, fromPullRefresh = true) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                        if (content != null && content.sections.isNotEmpty()) {
                            val paginationItemCount =
                                1 + content.sections.size * 2 + if (content.comics.isEmpty()) 0 else 2
                            LaunchedEffect(sectionListState, paginationItemCount, canLoadMore) {
                                if (
                                    settings.comicListDisplayMode != "continuous" ||
                                    !canLoadMore
                                ) {
                                    return@LaunchedEffect
                                }
                                snapshotFlow {
                                    if (loading) {
                                        false
                                    } else {
                                        val layout = sectionListState.layoutInfo
                                        val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                                        (sectionListState.canScrollBackward || sectionListState.canScrollForward) &&
                                            isNearPaginationEnd(
                                                contentItemCount = paginationItemCount,
                                                lastVisibleItemIndex = last,
                                                prefetchDistance = 2,
                                            )
                                    }
                                }.first { nearEnd -> nearEnd }
                                load(true)
                            }
                            LazyColumn(
                                state = sectionListState,
                                modifier = Modifier.weight(1f),
                                contentPadding =
                                    PaddingValues(
                                        top = rawListPadding.calculateTopPadding(),
                                        bottom = rawListPadding.calculateBottomPadding(),
                                    ).withRootNavigationBottomPadding(),
                                verticalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                if (settings.comicListDisplayMode == "paging" && (page > 1 || canLoadMore)) {
                                    item(key = "explore-pagination:${route.sourceKey}") { paginationHeader() }
                                }
                                content.sections.forEachIndexed { index, section ->
                                    val sectionComics = section.comics.withoutBlockedTags(settings.blockedTags)
                                    if (sectionComics.isEmpty() && section.comics.isNotEmpty()) return@forEachIndexed
                                    item(key = "explore-section:$index") {
                                        ComicShelf(
                                            title =
                                                section.title.ifBlank { stringResource(Res.string.recommendations) },
                                            scale = settings.comicTileScale,
                                            onSeeAll =
                                                section.viewMore?.toAppRoute()?.let { target ->
                                                    { navigate(target) }
                                                },
                                            entries =
                                                sectionComics.map { comic ->
                                                    ComicShelfEntry(comic = comic, onClick = { openComic(comic) })
                                                },
                                        )
                                    }
                                }
                                val moreComics = content.comics.withoutBlockedTags(settings.blockedTags)
                                if (moreComics.isNotEmpty()) {
                                    item(key = "explore-more") {
                                        ComicShelf(
                                            title = stringResource(Res.string.more_content),
                                            scale = settings.comicTileScale,
                                            entries =
                                                moreComics.map { comic ->
                                                    ComicShelfEntry(comic = comic, onClick = { openComic(comic) })
                                                },
                                        )
                                    }
                                }
                                if (loadingMore) {
                                    item(key = "explore-loading:${route.sourceKey}") {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            InfiniteProgressIndicator()
                                        }
                                    }
                                }
                            }
                        } else {
                            ComicGrid(
                                distinctComics,
                                openComic,
                                modifier = Modifier.weight(1f),
                                state = gridState,
                                contentPadding = rawListPadding,
                                loadingMore = loadingMore,
                                onLoadMore =
                                    if (settings.comicListDisplayMode == "continuous" && canLoadMore) {
                                        { load(true) }
                                    } else {
                                        null
                                    },
                                header =
                                    if (settings.comicListDisplayMode == "paging" && (page > 1 || canLoadMore)) {
                                        { paginationHeader() }
                                    } else {
                                        null
                                    },
                                displayMode = displayMode,
                                hideBlockedTags = true,
                            )
                        }
                    }
                }
            }
        }
    }
    if (onBack == null) {
        pageContent(rootPadding)
    } else {
        PageScaffold(
            title = route.title.ifBlank { stringResource(Res.string.explore) },
            onBack = onBack,
            modifier = modifier,
            isContentScrolled = contentScrolled,
            actions = {
                IconButton(onClick = { navigate(AppRoute.Search(sourceKey = route.sourceKey)) }) {
                    Icon(MiuixIcons.Symbol.Search.vector, contentDescription = stringResource(Res.string.search))
                }
                if (supportsDisplayModeToggle) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                container.settingsStore.update { current ->
                                    current.toggleExplorePageDisplayMode(route.sourceKey, route.pageIndex)
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector =
                                if (displayMode == "detailed") {
                                    MiuixIcons.Symbol.GridView.vector
                                } else {
                                    MiuixIcons.Symbol.ListView.vector
                                },
                            contentDescription =
                                localizedString(if (displayMode == "detailed") "Brief" else "Detailed"),
                        )
                    }
                }
            },
            content = pageContent,
        )
    }
}

internal enum class ExploreSkeletonLayout {
    Detailed,
    Brief,
    Sections,
}

internal fun resolveExploreSkeletonLayout(
    pageType: String?,
    displayMode: String,
): ExploreSkeletonLayout =
    when {
        isSectionedExplorePage(pageType) -> ExploreSkeletonLayout.Sections
        displayMode == "detailed" -> ExploreSkeletonLayout.Detailed
        else -> ExploreSkeletonLayout.Brief
    }

private fun isSectionedExplorePage(pageType: String?): Boolean =
    pageType.equals("multiPartPage", ignoreCase = true) ||
        pageType.equals("singlePageWithMultiPart", ignoreCase = true) ||
        pageType.equals("mixed", ignoreCase = true)

@Composable
fun CategoriesPage(
    container: AppContainer,
    sourceKey: String,
    onBack: (() -> Unit)?,
    navigate: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    rootPadding: PaddingValues = PaddingValues(0.dp),
    onContentScrolledChange: ((Boolean) -> Unit)? = null,
) {
    val sources by container.sourceService.sources.collectAsState()
    val source = sources.firstOrNull { it.key == sourceKey }
    var category by remember(sourceKey) {
        mutableStateOf(
            container.sourceService.cachedCategory(sourceKey),
            referentialEqualityPolicy(),
        )
    }
    var error by remember(sourceKey) { mutableStateOf<String?>(null) }
    var loading by remember(sourceKey) { mutableStateOf(category == null) }
    var refreshing by remember(sourceKey) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val latestContentScrolledChange by rememberUpdatedState(onContentScrolledChange)
    LaunchedEffect(onContentScrolledChange != null) {
        snapshotFlow { gridState.canScrollBackward }
            .distinctUntilChanged()
            .collect { latestContentScrolledChange?.invoke(it) }
    }

    suspend fun load(refresh: Boolean = false) {
        if ((loading && refresh) || refreshing) return
        if (refresh) {
            refreshing = true
        } else {
            loading = true
        }
        error = null
        try {
            when (val result = container.sourceService.category(sourceKey, refresh)) {
                is AppResult.Success -> {
                    category = result.value
                }

                is AppResult.Failure -> {
                    error = result.message
                }
            }
        } finally {
            if (refresh) {
                refreshing = false
            } else {
                loading = false
            }
        }
    }
    LaunchedEffect(sourceKey, source?.hasCategories, active) {
        if (!active) return@LaunchedEffect
        when {
            source == null -> Unit
            source.hasCategories && category == null -> load()
            else -> loading = false
        }
    }
    val pageContent: @Composable (PaddingValues) -> Unit = { padding ->
        val rootContentPadding =
            PaddingValues(
                start = 16.dp,
                top = padding.calculateTopPadding() + 12.dp,
                end = 16.dp,
                bottom =
                    (padding.calculateBottomPadding() - LocalRootNavigationBottomPadding.current)
                        .coerceAtLeast(0.dp) + 16.dp,
            ).withRootNavigationBottomPadding()
        RefreshContainer(
            isRefreshing = refreshing,
            onRefresh = {
                if (source?.hasCategories == true) {
                    scope.launch { load(refresh = true) }
                }
            },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding()),
        ) {
            when {
                error != null && category == null -> {
                    MessageState(
                        stringResource(Res.string.failed_to_load),
                        message = error.orEmpty(),
                        modifier = Modifier.padding(padding),
                        action = {
                            AppInlineAction(
                                text = stringResource(Res.string.retry),
                                tone = AppActionTone.Primary,
                                enabled = !loading && !refreshing,
                                onClick = { scope.launch { load(refresh = true) } },
                            )
                        },
                    )
                }

                source == null || (loading && category == null) -> {
                    GroupedListSkeleton(modifier = Modifier.padding(padding))
                }

                else -> {
                    val definition = category
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(82.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = rootContentPadding,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        error?.let { failure ->
                            item(
                                key = "category-error:$sourceKey",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "load-error",
                            ) {
                                SourceLoadFailure(
                                    message = failure,
                                    enabled = !loading && !refreshing,
                                    onRetry = { scope.launch { load(refresh = true) } },
                                )
                            }
                        }
                        definition
                            ?.title
                            ?.takeIf { title -> title.isNotBlank() && !title.equals(source.name, ignoreCase = true) }
                            ?.let { title ->
                                item(
                                    key = "category-title:$sourceKey",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "section-title",
                                ) {
                                    CategorySectionTitle(title)
                                }
                            }
                        if (source.hasRanking || definition?.enableRankingPage == true) {
                            item(
                                key = "ranking:$sourceKey",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "ranking",
                            ) {
                                RankingCategoryAction(
                                    onClick = { navigate(AppRoute.Ranking(sourceKey)) },
                                )
                            }
                        }
                        definition?.parts.orEmpty().forEachIndexed { partIndex, part ->
                            if (part.name.isNotBlank()) {
                                item(
                                    key = "category-part:$sourceKey:$partIndex",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "section-title",
                                ) {
                                    CategorySectionTitle(part.name)
                                }
                            }
                            items(
                                count = part.categories.size,
                                key = { itemIndex -> "category:$sourceKey:$partIndex:$itemIndex" },
                                contentType = { "category" },
                            ) { itemIndex ->
                                val item = part.categories[itemIndex]
                                CategoryTile(
                                    label = item.label,
                                    onClick = {
                                        val target = item.target
                                        when (target.page) {
                                            "search" -> {
                                                navigate(
                                                    AppRoute.Search(
                                                        sourceKey = sourceKey,
                                                        initialQuery =
                                                            target.attributes["text"]
                                                                ?.toString()
                                                                ?.trim('"')
                                                                .orEmpty(),
                                                    ),
                                                )
                                            }

                                            else -> {
                                                val targetCategory =
                                                    target.attributes["category"]
                                                        ?.toString()
                                                        ?.trim('"')
                                                        ?: item.label
                                                navigate(
                                                    AppRoute.CategoryComics(
                                                        sourceKey = sourceKey,
                                                        category = targetCategory,
                                                        parameter =
                                                            target.attributes["param"]
                                                                ?.toString()
                                                                ?.trim('"'),
                                                        title = item.label,
                                                    ),
                                                )
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (onBack == null) {
        pageContent(rootPadding)
    } else {
        PageScaffold(
            title =
                category?.title?.ifBlank { source?.name ?: stringResource(Res.string.categories) } ?: source?.name
                    ?: stringResource(Res.string.categories),
            onBack = onBack,
            modifier = modifier,
            isContentScrolled = gridState.canScrollBackward,
            actions = {
                IconButton(onClick = { navigate(AppRoute.Search(sourceKey = sourceKey)) }) {
                    Icon(MiuixIcons.Symbol.Search.vector, contentDescription = stringResource(Res.string.search))
                }
            },
            content = pageContent,
        )
    }
}

@Composable
private fun CategorySectionTitle(title: String) {
    SectionHeader(title = title, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun RankingCategoryAction(onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        ArrowPreference(
            title = stringResource(Res.string.ranking),
            startAction = {
                Icon(
                    imageVector = MiuixIcons.Symbol.ListView.vector,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 12.dp).size(24.dp),
                    tint = MiuixTheme.colorScheme.onSurface,
                )
            },
            onClick = onClick,
        )
    }
}

@Composable
private fun CategoryTile(
    label: String,
    onClick: () -> Unit,
) {
    Button(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onClick = onClick,
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun CategoryComicsPage(
    container: AppContainer,
    route: AppRoute.CategoryComics,
    onBack: () -> Unit,
    openComic: (Comic) -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    var groups by remember(route) { mutableStateOf<List<OptionGroup>>(emptyList()) }
    var selected by remember(route) { mutableStateOf<List<String>>(emptyList()) }
    var resultPages by remember(route) { mutableStateOf<Map<Int, ComicPage>>(emptyMap()) }
    var page by remember(route) { mutableIntStateOf(1) }
    var loading by remember(route) { mutableStateOf(false) }
    var refreshing by remember(route) { mutableStateOf(false) }
    var loadingMore by remember(route) { mutableStateOf(false) }
    var initialized by remember(route) { mutableStateOf(false) }
    var error by remember(route) { mutableStateOf<String?>(null) }
    var canLoadMore by remember(route) { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val paginationRequestGuard = remember(route) { PaginationRequestGuard() }
    val result =
        if (settings.comicListDisplayMode == "continuous") {
            val pages = resultPages.toSortedMap().values
            ComicPage(
                comics = pages.flatMap(ComicPage::comics).distinctBy(Comic::key),
                next = pages.lastOrNull()?.next,
                maxPage = pages.lastOrNull()?.maxPage,
                usesNext = pages.lastOrNull()?.usesNext == true,
            )
        } else {
            resultPages[page] ?: ComicPage(emptyList())
        }

    suspend fun load(
        reset: Boolean,
        fromPullRefresh: Boolean = false,
    ) {
        if (loading || refreshing || loadingMore) return
        val targetPage = if (reset) 1 else page + 1
        if (reset) {
            paginationRequestGuard.reset()
        } else if (!paginationRequestGuard.tryAcquire(targetPage, null)) {
            return
        }
        when {
            !reset -> loadingMore = true
            fromPullRefresh && resultPages.isNotEmpty() -> refreshing = true
            else -> loading = true
        }
        if (reset && !fromPullRefresh) {
            gridState.requestScrollToItem(0)
            resultPages = emptyMap()
            page = 1
        }
        try {
            when (
                val value =
                    container.sourceService.categoryComics(
                        sourceKey = route.sourceKey,
                        category = route.category,
                        parameter = route.parameter,
                        options = selected,
                        page = targetPage,
                    )
            ) {
                is AppResult.Success -> {
                    val existingComics =
                        if (reset) emptyList() else resultPages.values.flatMap(ComicPage::comics)
                    val receivedContent = value.value.comics.isNotEmpty()
                    val hasNovelContent = hasNovelComics(existingComics, value.value.comics)
                    if (reset || (receivedContent && hasNovelContent)) {
                        resultPages =
                            if (reset) mapOf(1 to value.value) else resultPages + (targetPage to value.value)
                        page = targetPage
                    }
                    canLoadMore =
                        canContinuePagination(
                            targetPage = targetPage,
                            receivedContent = receivedContent,
                            hasNovelContent = hasNovelContent,
                            usesNext = value.value.usesNext,
                            next = value.value.next,
                            previousNext = null,
                            maxPage = value.value.maxPage,
                        )
                    error = null
                }

                is AppResult.Failure -> {
                    error = value.message
                    canLoadMore = false
                }
            }
        } finally {
            if (reset) initialized = true
            loading = false
            refreshing = false
            loadingMore = false
        }
    }

    LaunchedEffect(route) {
        groups =
            (
                container.sourceService.categoryOptions(
                    route.sourceKey,
                    route.category,
                    route.parameter,
                ) as? AppResult.Success
            )?.value
                .orEmpty()
        selected =
            groups.mapIndexed { index, group ->
                route.initialOptions.getOrNull(index) ?: group.defaultSelection()
            }
        load(reset = true)
    }
    var showFilters by remember(route) { mutableStateOf(false) }
    LaunchedEffect(if (settings.comicListDisplayMode == "paging") page else 0) {
        if (settings.comicListDisplayMode == "paging") gridState.requestScrollToItem(0)
    }
    PageScaffold(
        title = route.title,
        onBack = onBack,
        isContentScrolled = gridState.canScrollBackward,
        bottomContent = {
            if (settings.comicListDisplayMode == "paging" && result.comics.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        enabled = page > 1 && !loading && !refreshing && !loadingMore,
                        onClick = { page-- },
                    ) {
                        Icon(
                            MiuixIcons.Symbol.ChevronBackward.vector,
                            contentDescription = stringResource(Res.string.previous),
                        )
                    }
                    Text("$page", modifier = Modifier.padding(vertical = 10.dp))
                    IconButton(
                        enabled =
                            !loading && !refreshing && !loadingMore &&
                                (resultPages.containsKey(page + 1) || canLoadMore),
                        onClick = {
                            if (resultPages.containsKey(
                                    page + 1,
                                )
                            ) {
                                page++
                            } else {
                                scope.launch { load(reset = false) }
                            }
                        },
                    ) {
                        Icon(
                            MiuixIcons.Symbol.ChevronForward.vector,
                            contentDescription = stringResource(Res.string.next),
                        )
                    }
                }
            }
        },
        actions = {
            if (groups.isNotEmpty()) {
                AppMenuButton(
                    entries =
                        listOf(
                            optionMenuEntry(
                                groups = groups,
                                selectedValues = selected,
                                enabled = !loading && !refreshing && !loadingMore,
                                onOptionSelected = { index, group, optionValue ->
                                    val values = selected.toMutableList()
                                    while (values.size <= index) values += group.defaultSelection()
                                    values[index] = group.select(values[index], optionValue)
                                    selected = values
                                    scope.launch { load(reset = true) }
                                },
                            ),
                        ),
                    collapseOnSelection = false,
                ) {
                    Icon(MiuixIcons.Symbol.Filter.vector, contentDescription = stringResource(Res.string.filter))
                }
            }
        },
    ) { padding ->
        val hasInlineError = error != null && result.comics.isNotEmpty()
        val errorTopPadding = if (hasInlineError) padding.calculateTopPadding() else 0.dp
        val listPadding =
            PaddingValues(
                start = 16.dp,
                top = padding.calculateTopPadding() - errorTopPadding + 12.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            )
        RefreshContainer(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { load(reset = true, fromPullRefresh = true) } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding()),
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(top = errorTopPadding)) {
                if (result.comics.isNotEmpty()) {
                    error?.let { failure ->
                        SourceLoadFailure(
                            message = failure,
                            enabled = !loading && !refreshing && !loadingMore,
                            onRetry = { scope.launch { load(reset = true, fromPullRefresh = true) } },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
                when {
                    (!initialized || loading) && result.comics.isEmpty() -> {
                        ComicGridSkeleton(modifier = Modifier.weight(1F), contentPadding = listPadding)
                    }

                    error != null && result.comics.isEmpty() -> {
                        MessageState(
                            stringResource(Res.string.failed_to_load),
                            message = error.orEmpty(),
                            modifier = Modifier.padding(padding),
                            action = {
                                AppInlineAction(
                                    text = stringResource(Res.string.retry),
                                    tone = AppActionTone.Primary,
                                    enabled = !loading && !refreshing && !loadingMore,
                                    onClick = { scope.launch { load(reset = true) } },
                                )
                            },
                        )
                    }

                    result.comics.isEmpty() -> {
                        MessageState(
                            stringResource(Res.string.no_category_content),
                            modifier = Modifier.padding(padding),
                        )
                    }

                    else -> {
                        ComicGrid(
                            result.comics,
                            openComic,
                            hideBlockedTags = true,
                            modifier = Modifier.weight(1f),
                            state = gridState,
                            contentPadding = listPadding,
                            loadingMore = loadingMore,
                            onLoadMore =
                                if (settings.comicListDisplayMode == "continuous" && canLoadMore) {
                                    { scope.launch { load(reset = false) } }
                                } else {
                                    null
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RankingPage(
    container: AppContainer,
    sourceKey: String,
    onBack: (() -> Unit)?,
    openComic: (Comic) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by container.settingsStore.settings.collectAsState()
    var options by remember(sourceKey) { mutableStateOf<List<SelectOption>?>(null) }
    var selected by remember(sourceKey) { mutableStateOf("") }
    var resultPages by remember(sourceKey) { mutableStateOf<Map<Int, ComicPage>>(emptyMap()) }
    var page by remember(sourceKey) { mutableIntStateOf(1) }
    var loading by remember(sourceKey) { mutableStateOf(false) }
    var refreshing by remember(sourceKey) { mutableStateOf(false) }
    var loadingMore by remember(sourceKey) { mutableStateOf(false) }
    var initialized by remember(sourceKey) { mutableStateOf(false) }
    var error by remember(sourceKey) { mutableStateOf<String?>(null) }
    var canLoadMore by remember(sourceKey) { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val paginationRequestGuard = remember(sourceKey) { PaginationRequestGuard() }
    val defaultOptionLabel = stringResource(Res.string.default)
    val result =
        if (settings.comicListDisplayMode == "continuous") {
            val pages = resultPages.toSortedMap().values
            ComicPage(
                comics = pages.flatMap(ComicPage::comics).distinctBy(Comic::key),
                next = pages.lastOrNull()?.next,
                maxPage = pages.lastOrNull()?.maxPage,
                usesNext = pages.lastOrNull()?.usesNext == true,
            )
        } else {
            resultPages[page] ?: ComicPage(emptyList())
        }

    suspend fun load(
        reset: Boolean,
        fromPullRefresh: Boolean = false,
    ) {
        if (loading || refreshing || loadingMore) return
        val targetPage = if (reset) 1 else page + 1
        val previousNext = if (reset) null else resultPages[page]?.next
        if (reset) {
            paginationRequestGuard.reset()
        } else if (!paginationRequestGuard.tryAcquire(targetPage, previousNext)) {
            return
        }
        when {
            !reset -> loadingMore = true
            fromPullRefresh && resultPages.isNotEmpty() -> refreshing = true
            else -> loading = true
        }
        if (reset && !fromPullRefresh) {
            gridState.requestScrollToItem(0)
            resultPages = emptyMap()
            page = 1
        }
        try {
            val response =
                container.sourceService.ranking(
                    sourceKey = sourceKey,
                    option = selected,
                    page = targetPage,
                    next = previousNext,
                )
            when (response) {
                is AppResult.Success -> {
                    val existingComics =
                        if (reset) emptyList() else resultPages.values.flatMap(ComicPage::comics)
                    val receivedContent = response.value.comics.isNotEmpty()
                    val hasNovelContent = hasNovelComics(existingComics, response.value.comics)
                    if (reset || (receivedContent && hasNovelContent)) {
                        resultPages =
                            if (reset) mapOf(1 to response.value) else resultPages + (targetPage to response.value)
                        page = targetPage
                    }
                    canLoadMore =
                        canContinuePagination(
                            targetPage = targetPage,
                            receivedContent = receivedContent,
                            hasNovelContent = hasNovelContent,
                            usesNext = response.value.usesNext,
                            next = response.value.next,
                            previousNext = previousNext,
                            maxPage = response.value.maxPage,
                        )
                    error = null
                }

                is AppResult.Failure -> {
                    error = response.message
                    canLoadMore = false
                }
            }
        } finally {
            if (reset) initialized = true
            loading = false
            refreshing = false
            loadingMore = false
        }
    }

    LaunchedEffect(sourceKey, defaultOptionLabel) {
        when (val response = container.sourceService.rankingOptions(sourceKey)) {
            is AppResult.Success -> {
                options = response.value.ifEmpty { listOf(SelectOption("", defaultOptionLabel)) }
                selected = options!!.first().value
                load(reset = true)
            }

            is AppResult.Failure -> {
                options = listOf(SelectOption("", defaultOptionLabel))
                selected = ""
                load(reset = true)
            }
        }
    }

    val header: @Composable () -> Unit = {
        Column {
            options?.takeIf { values -> values.isNotEmpty() }?.let { values ->
                AppTabRow(
                    tabs = values.map(SelectOption::label),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    selectedTabIndex = values.indexOfFirst { option -> option.value == selected }.coerceAtLeast(0),
                    onTabSelected = { index ->
                        if (values[index].value != selected && !loading && !refreshing && !loadingMore) {
                            selected = values[index].value
                            scope.launch { load(reset = true) }
                        }
                    },
                )
            }
            if (settings.comicListDisplayMode == "paging" && result.comics.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        enabled = page > 1 && !loading && !refreshing && !loadingMore,
                        onClick = { page-- },
                    ) {
                        Icon(
                            MiuixIcons.Symbol.ChevronBackward.vector,
                            contentDescription = stringResource(Res.string.previous),
                        )
                    }
                    Text("$page", modifier = Modifier.padding(vertical = 10.dp))
                    IconButton(
                        enabled =
                            !loading && !refreshing && !loadingMore &&
                                (resultPages.containsKey(page + 1) || canLoadMore),
                        onClick = {
                            if (resultPages.containsKey(
                                    page + 1,
                                )
                            ) {
                                page++
                            } else {
                                scope.launch { load(reset = false) }
                            }
                        },
                    ) {
                        Icon(
                            MiuixIcons.Symbol.ChevronForward.vector,
                            contentDescription = stringResource(Res.string.next),
                        )
                    }
                }
            }
        }
    }
    LaunchedEffect(if (settings.comicListDisplayMode == "paging") page else 0) {
        if (settings.comicListDisplayMode == "paging") gridState.requestScrollToItem(0)
    }
    val pageContent: @Composable (PaddingValues) -> Unit = { padding ->
        val hasInlineError = error != null && result.comics.isNotEmpty()
        val errorTopPadding = if (hasInlineError) padding.calculateTopPadding() else 0.dp
        val listPadding =
            PaddingValues(
                start = 16.dp,
                top = padding.calculateTopPadding() - errorTopPadding + 12.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            )
        RefreshContainer(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { load(reset = true, fromPullRefresh = true) } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding()),
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(top = errorTopPadding)) {
                if (result.comics.isNotEmpty()) {
                    error?.let { failure ->
                        SourceLoadFailure(
                            message = failure,
                            enabled = !loading && !refreshing && !loadingMore,
                            onRetry = { scope.launch { load(reset = true, fromPullRefresh = true) } },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
                when {
                    (!initialized || loading) && result.comics.isEmpty() -> {
                        ComicGridSkeleton(contentPadding = listPadding)
                    }

                    error != null && result.comics.isEmpty() -> {
                        MessageState(
                            stringResource(Res.string.failed_to_load_ranking),
                            message = error.orEmpty(),
                            modifier = Modifier.padding(padding),
                            action = {
                                AppInlineAction(
                                    text = stringResource(Res.string.retry),
                                    tone = AppActionTone.Primary,
                                    enabled = !loading && !refreshing && !loadingMore,
                                    onClick = { scope.launch { load(reset = true) } },
                                )
                            },
                        )
                    }

                    result.comics.isEmpty() -> {
                        MessageState(
                            stringResource(Res.string.no_ranking_content),
                            modifier = Modifier.padding(padding),
                        )
                    }

                    else -> {
                        ComicGrid(
                            result.comics,
                            openComic,
                            hideBlockedTags = true,
                            modifier = Modifier.weight(1f),
                            state = gridState,
                            contentPadding = listPadding,
                            loadingMore = loadingMore,
                            onLoadMore =
                                if (settings.comicListDisplayMode == "continuous" && canLoadMore) {
                                    { scope.launch { load(reset = false) } }
                                } else {
                                    null
                                },
                        )
                    }
                }
            }
        }
    }
    if (onBack == null) {
        Column(modifier = modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalVeneraPageBackdrop provides null) { header() }
            Box(Modifier.weight(1f)) { pageContent(PaddingValues(0.dp)) }
        }
    } else {
        PageScaffold(
            title = stringResource(Res.string.ranking),
            onBack = onBack,
            modifier = modifier,
            isContentScrolled = gridState.canScrollBackward,
            bottomContent = header,
            content = pageContent,
        )
    }
}

internal fun hasNovelExploreContent(
    existing: Collection<ExplorePageContent>,
    incoming: ExplorePageContent,
): Boolean {
    val existingKeys = existing.flatMapTo(mutableSetOf(), ExplorePageContent::paginationKeys)
    return incoming.paginationKeys().any { key -> key !in existingKeys }
}

private fun ExplorePageContent.paginationKeys(): List<String> =
    buildList {
        comics.forEach { comic -> add("comic:${comic.sourceKey}:${comic.id}") }
        sections.forEach { section ->
            add("section:${section.title}:${section.viewMore}")
            section.comics.forEach { comic -> add("comic:${comic.sourceKey}:${comic.id}") }
        }
    }

private fun mergeExplorePages(pages: List<ExplorePageContent>): ExplorePageContent? {
    if (pages.isEmpty()) return null
    val sections =
        pages
            .flatMap(ExplorePageContent::sections)
            .groupBy { section -> section.title }
            .map { (_, matchingSections) ->
                matchingSections.first().copy(
                    comics = matchingSections.flatMap { section -> section.comics }.distinctBy(Comic::key),
                    viewMore = matchingSections.mapNotNull { section -> section.viewMore }.lastOrNull(),
                )
            }
    return pages.last().copy(
        sections = sections,
        comics = pages.flatMap(ExplorePageContent::comics).distinctBy(Comic::key),
    )
}

internal fun OptionGroup.defaultSelection(): String =
    when (val value = defaultValue) {
        is JsonArray -> value.toString()
        is JsonPrimitive -> value.contentOrNull ?: value.toString()
        else -> if (type == "multi-select") "[]" else options.firstOrNull()?.value.orEmpty()
    }

private fun OptionGroup.isSelected(
    current: String?,
    option: String,
): Boolean =
    if (type == "multi-select") {
        current.toSelectionList().contains(option)
    } else {
        current == option
    }

private fun OptionGroup.select(
    current: String,
    option: String,
): String =
    if (type == "multi-select") {
        val values = current.toSelectionList().toMutableList()
        if (option in values) values.remove(option) else values += option
        JsonArray(values.map(::JsonPrimitive)).toString()
    } else {
        option
    }

internal fun String?.toSelectionList(): List<String> =
    runCatching {
        (AppJson.parseToJsonElement(this.orEmpty()) as? JsonArray)
            ?.mapNotNull { element -> (element as? JsonPrimitive)?.contentOrNull }
            .orEmpty()
    }.getOrDefault(emptyList())

private fun String.looksLikeWebUrl(): Boolean =
    startsWith("https://", ignoreCase = true) || startsWith("http://", ignoreCase = true)

private fun String.withAutomaticLanguage(
    language: String,
    sourceKey: String,
): String {
    if (language == "none" || contains("language:", ignoreCase = true)) return this
    if (sourceKey !in setOf("nhentai", "ehentai")) return this
    return "$this language:$language"
}

private fun TagSuggestion.defaultSearchInsertion(): String {
    val escapedTag = if (' ' in tag) "'$tag'" else tag
    return if (namespace.isBlank()) escapedTag else "$namespace:$escapedTag"
}

private fun String.replaceSuggestion(
    suggestion: TagSuggestion,
    insertion: String,
): String {
    val trimmed = trimEnd()
    val words = trimmed.split(' ').filter(String::isNotBlank)
    val candidates =
        buildList {
            if (words.size >= 2) add(words.takeLast(2).joinToString(" "))
            words.lastOrNull()?.let(::add)
        }
    val suffix =
        candidates.firstOrNull { candidate ->
            suggestion.tag.startsWith(candidate, ignoreCase = true) ||
                suggestion.translation.contains(candidate, ignoreCase = true)
        } ?: words.lastOrNull().orEmpty()
    val prefix = trimmed.dropLast(suffix.length).trimEnd()
    return buildString {
        if (prefix.isNotEmpty()) append(prefix).append(' ')
        append(insertion).append(' ')
    }
}
