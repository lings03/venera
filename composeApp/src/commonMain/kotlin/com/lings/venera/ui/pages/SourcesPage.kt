package com.lings.venera.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.add
import com.lings.venera.generated.resources.add_comic_source
import com.lings.venera.generated.resources.available
import com.lings.venera.generated.resources.close
import com.lings.venera.generated.resources.comic_source
import com.lings.venera.generated.resources.disabled
import com.lings.venera.generated.resources.help_c47ae1
import com.lings.venera.generated.resources.install
import com.lings.venera.generated.resources.install_from_a_url_or_a_javascript_config_file
import com.lings.venera.generated.resources.installed
import com.lings.venera.generated.resources.installed_name
import com.lings.venera.generated.resources.installing
import com.lings.venera.generated.resources.loading_comic_source_list
import com.lings.venera.generated.resources.loading_comic_sources
import com.lings.venera.generated.resources.logged_in
import com.lings.venera.generated.resources.no_comic_sources
import com.lings.venera.generated.resources.no_results
import com.lings.venera.generated.resources.operation_failed
import com.lings.venera.generated.resources.refresh
import com.lings.venera.generated.resources.retry
import com.lings.venera.generated.resources.select_file_63f72d
import com.lings.venera.generated.resources.source_binding_change
import com.lings.venera.generated.resources.source_binding_current
import com.lings.venera.generated.resources.source_binding_pin
import com.lings.venera.generated.resources.source_browse_catalog
import com.lings.venera.generated.resources.source_catalog_empty
import com.lings.venera.generated.resources.source_catalog_failed
import com.lings.venera.generated.resources.source_check_all
import com.lings.venera.generated.resources.source_download_failed_http_status
import com.lings.venera.generated.resources.source_enable
import com.lings.venera.generated.resources.source_enabled
import com.lings.venera.generated.resources.source_installation_failed
import com.lings.venera.generated.resources.source_not_logged_in
import com.lings.venera.generated.resources.source_repositories
import com.lings.venera.generated.resources.source_repositories_empty
import com.lings.venera.generated.resources.source_repositories_hint
import com.lings.venera.generated.resources.source_repository_add
import com.lings.venera.generated.resources.source_search_hint
import com.lings.venera.generated.resources.update
import com.lings.venera.generated.resources.updated_name
import com.lings.venera.generated.resources.updating
import com.lings.venera.generated.resources.url
import com.lings.venera.i18n.sourceTr
import com.lings.venera.network.NetworkRequest
import com.lings.venera.platform.FilePickerFilter
import com.lings.venera.source.SourceBindingState
import com.lings.venera.source.SourceCatalogEntry
import com.lings.venera.source.SourceRepository
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.LocalNavigationPageVisible
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppSearchField
import com.lings.venera.ui.components.AppTabRow
import com.lings.venera.ui.components.AppTopBarActions
import com.lings.venera.ui.components.LoadingState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.RefreshContainer
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Help
import top.yukonga.miuix.kmp.icon.symbol.Import
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Tasks
import top.yukonga.miuix.kmp.icon.symbol.Update
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.lings.venera.ui.components.VeneraIconButton as IconButton

private val SourcesListMaxWidth = 840.dp
private val SourcesGridMaxWidth = 1200.dp
private val SourcesCardMinWidth = 360.dp
private val SourcesGridSpacing = 12.dp
private val SourcesTabsMaxWidth = 480.dp

/** Wide windows show sources as cards, up to three per row, instead of one narrow list. */
internal fun sourcesGridColumns(
    availableWidth: Dp,
    fontScale: Float,
): Int {
    val contentWidth = minOf(availableWidth, SourcesGridMaxWidth) - 32.dp
    val cellWidth = SourcesCardMinWidth * fontScale.coerceAtLeast(1f)
    return ((contentWidth + SourcesGridSpacing) / (cellWidth + SourcesGridSpacing)).toInt().coerceIn(1, 3)
}

/**
 * Shows each item as a card, [columns] per row. The caller provides only the card body.
 * In one column, [grouped] items share one continuous surface instead of separate cards.
 */
private fun <T> LazyListScope.sourceCards(
    items: List<T>,
    columns: Int,
    key: (T) -> String,
    grouped: Boolean = false,
    content: @Composable ColumnScope.(T) -> Unit,
) {
    if (columns > 1) {
        items(items.chunked(columns), key = { row -> "row:${key(row.first())}" }) { row ->
            SourceCardRow(row.size, columns) { index -> content(row[index]) }
        }
    } else if (grouped) {
        itemsIndexed(items, key = { _, item -> key(item) }) { index, item ->
            val corner = CardDefaults.CornerRadius
            val top = if (index == 0) corner else 0.dp
            val bottom = if (index == items.lastIndex) corner else 0.dp
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(
                            RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom),
                        ).background(MiuixTheme.colorScheme.surfaceContainer),
            ) { content(item) }
        }
    } else {
        items(items, key = key) { item -> Card(modifier = Modifier.fillMaxWidth()) { content(item) } }
    }
}

/**
 * One row of equally tall cards. The surfaces are measured after the card bodies, at the tallest
 * body's height, because miuix rows do not report usable intrinsic heights.
 */
@Composable
private fun SourceCardRow(
    count: Int,
    columns: Int,
    content: @Composable ColumnScope.(index: Int) -> Unit,
) {
    val bodyShape = RoundedCornerShape(CardDefaults.CornerRadius)
    Layout(
        contents =
            listOf(
                { repeat(count) { Card {} } },
                { repeat(count) { index -> Column(modifier = Modifier.clip(bodyShape)) { content(index) } } },
            ),
        modifier = Modifier.fillMaxWidth(),
    ) { (surfaces, bodies), constraints ->
        val gap = SourcesGridSpacing.roundToPx()
        val cellWidth = ((constraints.maxWidth - gap * (columns - 1)) / columns).coerceAtLeast(0)
        val bodyPlaceables = bodies.map { it.measure(Constraints.fixedWidth(cellWidth)) }
        val height = bodyPlaceables.maxOfOrNull { it.height } ?: 0
        val surfacePlaceables = surfaces.map { it.measure(Constraints.fixed(cellWidth, height)) }
        val step = cellWidth + gap
        layout(constraints.maxWidth, height) {
            surfacePlaceables.forEachIndexed { index, placeable -> placeable.placeRelative(index * step, 0) }
            bodyPlaceables.forEachIndexed { index, placeable -> placeable.placeRelative(index * step, 0) }
        }
    }
}

@Composable
fun SourcesPage(
    container: AppContainer,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
    initialTab: Int = 0,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = sourcesGridColumns(maxWidth, LocalDensity.current.fontScale)
        SourcesPageContent(container, onBack, navigate, initialTab, columns)
    }
}

@Composable
private fun SourcesPageContent(
    container: AppContainer,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
    initialTab: Int,
    columns: Int,
) {
    val contentMaxWidth = if (columns > 1) SourcesGridMaxWidth else SourcesListMaxWidth
    val installed by container.sourceService.sources.collectAsState()
    val sourcesReady by container.sourcesReady.collectAsState()
    val updates by container.sourceService.availableUpdates.collectAsState()
    val catalogs by container.sourceService.repositoryCatalogs.collectAsState()
    val bindings by container.sourceService.sourceBindings.collectAsState()
    var showRepositoryEditor by remember { mutableStateOf(false) }
    var editingRepository by remember { mutableStateOf<SourceRepository?>(null) }
    var removingRepository by remember { mutableStateOf<SourceRepository?>(null) }
    var bindingSource by remember { mutableStateOf<Pair<String, String>?>(null) }
    var bindingCandidate by remember { mutableStateOf<SourceCatalogEntry?>(null) }
    var loading by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var refreshQueued by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val sourceUrl = remember { TextFieldState() }
    var showAddSource by remember { mutableStateOf(false) }
    var showCheckAll by remember { mutableStateOf(false) }
    var installing by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    val busy = remember { mutableStateMapOf<String, Boolean>() }
    val updatingSources = remember { mutableStateMapOf<String, Boolean>() }
    val loggedInSources = remember { mutableStateMapOf<String, Boolean>() }
    val pageVisible = LocalNavigationPageVisible.current
    val scope = rememberCoroutineScope()
    val installedListState = rememberLazyListState()
    val availableListState = rememberLazyListState()
    val repositoryListState = rememberLazyListState()
    val listState =
        when (selectedTab) {
            0 -> installedListState
            1 -> availableListState
            else -> repositoryListState
        }
    val displayedInstalled =
        remember(installed) {
            installed.filterNot { it.isBuiltIn }.distinctBy { source ->
                source.key
            }
        }
    val checkableSources = remember(displayedInstalled) { displayedInstalled.filter { it.enabled } }
    val installedKeys = remember(displayedInstalled) { displayedInstalled.mapTo(mutableSetOf()) { it.key } }
    val displayedAvailable =
        remember(catalogs) {
            catalogs.filter { it.repository.enabled }.flatMap { it.entries }
        }
    val filteredInstalled =
        displayedInstalled.filter { source ->
            sourceMatchesQuery(query, source.name, source.key, source.description)
        }
    val filteredAvailable =
        displayedAvailable.filter { candidate ->
            sourceMatchesQuery(
                query,
                candidate.entry.name,
                candidate.entry.key,
                listOfNotNull(
                    candidate.entry.description,
                    candidate.repository.name,
                    candidate.repository.url,
                ).joinToString(" "),
            )
        }
    val repositoryRows = remember(catalogs) { sourceRepositoryRows(catalogs) }
    val filteredRepositories =
        repositoryRows.filter { row ->
            val repository = row.catalog.repository
            sourceMatchesQuery(query, repository.name, repository.url, null)
        }

    AppFeedbackEffect(message) { message = null }
    LaunchedEffect(pageVisible, displayedInstalled) {
        if (pageVisible) {
            displayedInstalled.forEach { loggedInSources[it.key] = container.sourceService.isLoggedIn(it.key) }
        }
    }

    fun launchSourceOperation(
        sourceKey: String,
        updating: Boolean = false,
        block: suspend () -> String?,
    ) {
        if (busy[sourceKey] == true) return
        busy[sourceKey] = true
        if (updating) updatingSources[sourceKey] = true
        message = null
        scope.launch {
            try {
                val resultMessage = block()
                currentCoroutineContext().ensureActive()
                message = resultMessage
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                currentCoroutineContext().ensureActive()
                AppLogger.warning("SourcesPage", "Source operation failed", throwable)
                message = throwable.message ?: getString(Res.string.operation_failed)
            } finally {
                busy.remove(sourceKey)
                updatingSources.remove(sourceKey)
            }
        }
    }

    suspend fun installSourceCode(
        fileName: String,
        code: String,
    ) {
        installing = true
        message =
            when (val result = container.sourceService.installCode(fileName, code)) {
                is AppResult.Success -> {
                    showAddSource = false
                    sourceUrl.clearText()
                    getString(Res.string.installed_name, result.value.name)
                }

                is AppResult.Failure -> {
                    result.message
                }
            }
        installing = false
    }

    fun refresh(showRefreshIndicator: Boolean) {
        if (loading || refreshing) {
            refreshQueued = true
            return
        }
        if (showRefreshIndicator) refreshing = true else loading = true
        scope.launch {
            try {
                container.sourceService.refreshRepositories()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                currentCoroutineContext().ensureActive()
                message = throwable.message ?: getString(Res.string.operation_failed)
            } finally {
                loading = false
                refreshing = false
                val refreshAgain = refreshQueued
                refreshQueued = false
                if (refreshAgain && currentCoroutineContext().isActive) refresh(showRefreshIndicator = true)
            }
        }
    }

    LaunchedEffect(container) { refresh(showRefreshIndicator = false) }
    if (showRepositoryEditor) {
        SourceRepositoryEditorDialog(
            repository = editingRepository,
            onDismissRequest = {
                showRepositoryEditor = false
                editingRepository = null
            },
            onSave = { name, url ->
                container.sourceService.saveRepository(editingRepository?.id, name, url).also { result ->
                    if (result is AppResult.Success) refresh(showRefreshIndicator = true)
                }
            },
        )
    }
    removingRepository?.let { repository ->
        SourceRepositoryRemoveDialog(
            repository = repository,
            onDismissRequest = { removingRepository = null },
            onRemove = { container.sourceService.removeRepository(repository.id) },
        )
    }
    bindingSource?.let { (sourceKey, sourceName) ->
        SourceBindingDialog(
            container = container,
            sourceKey = sourceKey,
            sourceName = sourceName,
            initialCandidate = bindingCandidate,
            onDismissRequest = {
                bindingSource = null
                bindingCandidate = null
            },
        )
    }
    if (showCheckAll) {
        SourceCheckAllSheet(
            container = container,
            sources = checkableSources,
            onDismissRequest = { showCheckAll = false },
        )
    }
    AppDialog(
        show = showAddSource,
        title = stringResource(Res.string.add_comic_source),
        summary = stringResource(Res.string.install_from_a_url_or_a_javascript_config_file),
        onDismissRequest = { if (!installing) showAddSource = false },
        dismissText = stringResource(Res.string.close),
        dismissEnabled = !installing,
    ) {
        val url = sourceUrl.text.toString().trim()
        TextField(
            state = sourceUrl,
            label = stringResource(Res.string.url),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    autoCorrectEnabled = false,
                ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SourceActionButton(
                icon = MiuixIcons.Symbol.Add.vector,
                label = stringResource(if (installing) Res.string.installing else Res.string.add),
                enabled = !installing && (url.startsWith("http://") || url.startsWith("https://")),
                primary = true,
                onClick = {
                    scope.launch {
                        installing = true
                        message =
                            runCatching {
                                val response =
                                    container.networkClient.request(
                                        NetworkRequest(
                                            url = url,
                                            headers = mapOf("Cache-Control" to "no-cache"),
                                        ),
                                    )
                                require(response.status in 200..299) {
                                    getString(
                                        Res.string.source_download_failed_http_status,
                                        response.status,
                                    )
                                }
                                val fileName =
                                    url
                                        .substringBefore('?')
                                        .substringAfterLast('/')
                                        .ifBlank { "source.js" }
                                when (
                                    val result =
                                        container.sourceService.installCode(
                                            fileName,
                                            response.body.decodeToString(),
                                        )
                                ) {
                                    is AppResult.Success -> {
                                        showAddSource = false
                                        sourceUrl.clearText()
                                        getString(Res.string.installed_name, result.value.name)
                                    }

                                    is AppResult.Failure -> {
                                        error(result.message)
                                    }
                                }
                            }.getOrElse { throwable ->
                                currentCoroutineContext().ensureActive()
                                AppLogger.warning(
                                    "SourcesPage",
                                    "Failed to install source URL",
                                    throwable,
                                )
                                throwable.message
                                    ?: getString(Res.string.source_installation_failed)
                            }
                        installing = false
                    }
                },
            )
            SourceActionButton(
                icon = MiuixIcons.Symbol.Import.vector,
                label = stringResource(Res.string.select_file_63f72d),
                enabled = !installing,
                onClick = {
                    scope.launch {
                        val file =
                            container.platformServices
                                .pickFiles(
                                    listOf(
                                        FilePickerFilter(
                                            description = "JavaScript",
                                            extensions = listOf("js"),
                                            mimeTypes =
                                                listOf(
                                                    "text/javascript",
                                                    "application/javascript",
                                                ),
                                        ),
                                    ),
                                ).firstOrNull() ?: return@launch
                        try {
                            installSourceCode(
                                file.name,
                                container.fileSystem.read(file.path) { readUtf8() },
                            )
                        } catch (throwable: Throwable) {
                            currentCoroutineContext().ensureActive()
                            AppLogger.warning("SourcesPage", "Failed to import source file", throwable)
                            message =
                                throwable.message ?: getString(Res.string.source_installation_failed)
                        } finally {
                            installing = false
                            container.platformServices.releasePickedFile(file)
                        }
                    }
                },
            )
            SourceActionButton(
                icon = MiuixIcons.Symbol.Help.vector,
                label = stringResource(Res.string.help_c47ae1),
                onClick = {
                    container.platformServices.openUrl(
                        "https://github.com/venera-app/venera/blob/main/doc/comic_source.md",
                    )
                },
            )
        }
    }
    PageScaffold(
        title = stringResource(Res.string.comic_source),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
        actions = {
            val addLabel =
                stringResource(if (selectedTab == 2) Res.string.source_repository_add else Res.string.add_comic_source)
            AppTopBarActions(
                actions =
                    listOf(
                        appMenuItem(
                            text = addLabel,
                            icon = MiuixIcons.Symbol.Add.vector,
                            onClick = {
                                if (selectedTab == 2) {
                                    editingRepository = null
                                    showRepositoryEditor = true
                                } else {
                                    showAddSource = true
                                }
                            },
                        ),
                    ),
                menuEntries =
                    listOf(
                        DropdownEntry(
                            items =
                                listOfNotNull(
                                    appMenuItem(
                                        text = stringResource(Res.string.refresh),
                                        icon = MiuixIcons.Symbol.Refresh.vector,
                                        enabled = !loading && !refreshing,
                                        onClick = { refresh(showRefreshIndicator = true) },
                                    ),
                                    if (selectedTab == 0 && checkableSources.isNotEmpty()) {
                                        appMenuItem(
                                            text = stringResource(Res.string.source_check_all),
                                            icon = MiuixIcons.Symbol.Tasks.vector,
                                            onClick = { showCheckAll = true },
                                        )
                                    } else {
                                        null
                                    },
                                ),
                        ),
                    ),
            )
        },
        bottomContent = {
            val searchLabel = stringResource(Res.string.source_search_hint)
            val tabs =
                listOf(
                    "${stringResource(Res.string.installed)} · ${displayedInstalled.size}",
                    "${stringResource(Res.string.available)} · ${displayedAvailable.size}",
                    "${stringResource(Res.string.source_repositories)} · ${catalogs.size}",
                )
            // Centred like the list below it, so the filter row lines up with the cards on wide windows.
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                if (columns > 1) {
                    Row(
                        modifier =
                            Modifier
                                .widthIn(max = contentMaxWidth)
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(SourcesGridSpacing),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppSearchField(
                            query = query,
                            onQueryChange = { query = it },
                            onSearch = { focusManager.clearFocus() },
                            expanded = searchExpanded,
                            onExpandedChange = { searchExpanded = it },
                            label = searchLabel,
                            modifier = Modifier.weight(1f),
                        )
                        AppTabRow(
                            tabs = tabs,
                            selectedTabIndex = selectedTab,
                            onTabSelected = { selectedTab = it },
                            modifier = Modifier.widthIn(max = SourcesTabsMaxWidth),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxWidth().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppSearchField(
                            query = query,
                            onQueryChange = { query = it },
                            onSearch = { focusManager.clearFocus() },
                            expanded = searchExpanded,
                            onExpandedChange = { searchExpanded = it },
                            label = searchLabel,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AppTabRow(
                            tabs = tabs,
                            selectedTabIndex = selectedTab,
                            onTabSelected = { selectedTab = it },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        )
                    }
                }
            }
        },
    ) { padding ->
        RefreshContainer(
            isRefreshing = refreshing,
            onRefresh = { refresh(showRefreshIndicator = true) },
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding()),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxSize(),
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            top = padding.calculateTopPadding() + 8.dp,
                            end = 16.dp,
                            bottom = padding.calculateBottomPadding() + 24.dp,
                        ),
                    // In one column installed sources read as one grouped list; everything else is separate cards.
                    verticalArrangement =
                        Arrangement.spacedBy(if (selectedTab == 0 && columns == 1) 0.dp else SourcesGridSpacing),
                ) {
                    if (selectedTab == 0) {
                        if (filteredInstalled.isEmpty() && displayedInstalled.isNotEmpty()) {
                            item { BasicComponent(title = stringResource(Res.string.no_results)) }
                        }
                        if (displayedInstalled.isEmpty()) {
                            item {
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    BasicComponent(
                                        title =
                                            stringResource(
                                                if (sourcesReady) {
                                                    Res.string.no_comic_sources
                                                } else {
                                                    Res.string.loading_comic_sources
                                                },
                                            ),
                                        summary =
                                            if (sourcesReady) {
                                                stringResource(Res.string.source_browse_catalog)
                                            } else {
                                                null
                                            },
                                    )
                                    if (sourcesReady) {
                                        AppInlineAction(
                                            text = stringResource(Res.string.source_browse_catalog),
                                            onClick = {
                                                query = ""
                                                selectedTab = 1
                                            },
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            tone = AppActionTone.Primary,
                                        )
                                    }
                                }
                            }
                        }
                        sourceCards(
                            filteredInstalled,
                            columns,
                            key = { source -> "installed:${source.key}" },
                            grouped = true,
                        ) { source ->
                            val enableLabel = "${stringResource(Res.string.source_enable)} · ${source.name}"
                            BasicComponent(
                                title = sourceTr(source.name, source),
                                summary =
                                    listOfNotNull(
                                        source.version,
                                        if (source.hasAccount) {
                                            stringResource(
                                                if (loggedInSources[source.key] == true) {
                                                    Res.string.logged_in
                                                } else {
                                                    Res.string.source_not_logged_in
                                                },
                                            )
                                        } else {
                                            null
                                        },
                                        sourceBindingNote(source.key, bindings[source.key], catalogs),
                                    ).joinToString(" · "),
                                startAction = { SourceMonogram(source.name) },
                                endActions = {
                                    // The update action is taller than the switch; keep both on one centre line.
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (updates.containsKey(source.key)) {
                                            SourceActionButton(
                                                icon = MiuixIcons.Symbol.Update.vector,
                                                label =
                                                    stringResource(
                                                        if (updatingSources[source.key] == true) {
                                                            Res.string.updating
                                                        } else {
                                                            Res.string.update
                                                        },
                                                    ),
                                                enabled = busy[source.key] != true,
                                                busy = updatingSources[source.key] == true,
                                                primary = true,
                                                onClick = {
                                                    launchSourceOperation(source.key, updating = true) {
                                                        when (val result = container.sourceService.update(source.key)) {
                                                            is AppResult.Success -> {
                                                                getString(Res.string.updated_name, result.value.name)
                                                            }

                                                            is AppResult.Failure -> {
                                                                if (result.throwable is CancellationException) {
                                                                    throw result.throwable
                                                                }
                                                                result.message
                                                            }
                                                        }
                                                    }
                                                },
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Switch(
                                            checked = source.enabled,
                                            enabled = busy[source.key] != true,
                                            modifier = Modifier.semantics { contentDescription = enableLabel },
                                            onCheckedChange = { enabled ->
                                                launchSourceOperation(source.key) {
                                                    container.sourceService.setEnabled(source.key, enabled)
                                                    null
                                                }
                                            },
                                        )
                                    }
                                },
                                onClick = {
                                    if (busy[source.key] != true) navigate(AppRoute.SourceSettings(source.key))
                                },
                            )
                        }
                    } else if (selectedTab == 1) {
                        val failedRows =
                            repositoryRows.filter { row ->
                                row.catalog.repository.enabled && row.catalog.error != null
                            }
                        failedRows.forEach { row ->
                            val catalog = row.catalog
                            item(key = "error:${row.key}") {
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    val failureTitle = stringResource(Res.string.source_catalog_failed)
                                    BasicComponent(
                                        title = "${catalog.repository.name} · $failureTitle",
                                        summary = catalog.error,
                                    )
                                    AppInlineAction(
                                        text = stringResource(Res.string.retry),
                                        enabled = !loading && !refreshing,
                                        tone = AppActionTone.Primary,
                                        onClick = { refresh(showRefreshIndicator = true) },
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }
                        }
                        if (!loading && !refreshing && filteredAvailable.isEmpty()) {
                            item {
                                val emptyLabel =
                                    if (query.isBlank()) {
                                        Res.string.source_catalog_empty
                                    } else {
                                        Res.string.no_results
                                    }
                                BasicComponent(title = stringResource(emptyLabel))
                            }
                        }
                        if (loading && displayedAvailable.isEmpty()) {
                            item {
                                LoadingState(
                                    message = stringResource(Res.string.loading_comic_source_list),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                )
                            }
                        }
                        sourceCards(
                            filteredAvailable,
                            columns,
                            key = { candidate -> "available:${candidate.id}" },
                        ) { candidate ->
                            val entry = candidate.entry
                            val isInstalled = entry.key in installedKeys
                            val binding = bindings[entry.key]
                            val isBound = sourceCandidateIsBound(candidate, binding)
                            val isRebinding = isInstalled && binding is SourceBindingState.Bound
                            val catalogReady = sourceCandidateIsCurrent(candidate, catalogs)
                            val actionIcon =
                                (if (isInstalled) MiuixIcons.Symbol.Link else MiuixIcons.Symbol.Download)
                                    .vector
                            BasicComponent(
                                title = entry.name,
                                summary = listOfNotNull(entry.version, entry.description).joinToString(" · "),
                                startAction = { SourceMonogram(entry.name) },
                                endActions = {
                                    SourceActionButton(
                                        icon = actionIcon,
                                        label =
                                            stringResource(
                                                when {
                                                    isBound -> Res.string.source_binding_current
                                                    isRebinding -> Res.string.source_binding_change
                                                    isInstalled -> Res.string.source_binding_pin
                                                    busy[entry.key] == true -> Res.string.installing
                                                    else -> Res.string.install
                                                },
                                            ),
                                        enabled = !isBound && busy[entry.key] != true && catalogReady,
                                        busy = !isInstalled && busy[entry.key] == true,
                                        onClick = {
                                            if (isInstalled) {
                                                bindingCandidate = candidate
                                                bindingSource = entry.key to entry.name
                                            } else {
                                                launchSourceOperation(entry.key) {
                                                    val result =
                                                        container.sourceService.install(
                                                            entry,
                                                            candidate.repository.url,
                                                        )
                                                    (result as? AppResult.Failure)?.message
                                                        ?: getString(Res.string.installed_name, entry.name)
                                                }
                                            }
                                        },
                                    )
                                },
                            )
                            // The same source can come from several repositories, so its origin stays visible.
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    candidate.repository.name,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                Text(
                                    candidate.scriptUrl,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        item {
                            Text(
                                stringResource(Res.string.source_repositories_hint),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        if (filteredRepositories.isEmpty()) {
                            item {
                                BasicComponent(
                                    title =
                                        stringResource(
                                            if (catalogs.isEmpty()) {
                                                Res.string.source_repositories_empty
                                            } else {
                                                Res.string.no_results
                                            },
                                        ),
                                )
                            }
                        }
                        sourceCards(
                            filteredRepositories,
                            columns,
                            key = { row -> "repository:${row.key}" },
                        ) { row ->
                            val catalog = row.catalog
                            val repository = catalog.repository
                            SourceRepositoryCardContent(
                                catalog = catalog,
                                busy = busy["repository:${repository.id}"] == true,
                                canEdit = row.canEdit,
                                canRemove = row.canRemove,
                                onEdit = {
                                    editingRepository = repository
                                    showRepositoryEditor = true
                                },
                                onRemove = { removingRepository = repository },
                                onEnabledChange = { enabled ->
                                    launchSourceOperation("repository:${repository.id}") {
                                        val result =
                                            container.sourceService.setRepositoryEnabled(
                                                repository.id,
                                                enabled,
                                            )
                                        if (result is AppResult.Success && enabled) {
                                            refresh(showRefreshIndicator = true)
                                        }
                                        (result as? AppResult.Failure)?.message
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
