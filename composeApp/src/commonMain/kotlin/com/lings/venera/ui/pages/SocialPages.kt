package com.lings.venera.ui.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.all
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.chapter_comments
import com.lings.venera.generated.resources.collapse
import com.lings.venera.generated.resources.comment_sent
import com.lings.venera.generated.resources.comments
import com.lings.venera.generated.resources.could_not_load_network_favorite_folders
import com.lings.venera.generated.resources.create_folder
import com.lings.venera.generated.resources.delete_folder_28807e
import com.lings.venera.generated.resources.delete_folder_f
import com.lings.venera.generated.resources.downvote
import com.lings.venera.generated.resources.failed
import com.lings.venera.generated.resources.failed_to_load_comments
import com.lings.venera.generated.resources.failed_to_load_network_favorites
import com.lings.venera.generated.resources.folder_name
import com.lings.venera.generated.resources.import
import com.lings.venera.generated.resources.import_to_local
import com.lings.venera.generated.resources.imported_a_comics_loaded_b_pages_received_c_comics
import com.lings.venera.generated.resources.load_more
import com.lings.venera.generated.resources.network_favorites
import com.lings.venera.generated.resources.network_favorites_updated
import com.lings.venera.generated.resources.next_chapter
import com.lings.venera.generated.resources.next_page
import com.lings.venera.generated.resources.no_comments_yet
import com.lings.venera.generated.resources.no_network_favorites
import com.lings.venera.generated.resources.pages
import com.lings.venera.generated.resources.previous_page
import com.lings.venera.generated.resources.reply
import com.lings.venera.generated.resources.reply_to_user
import com.lings.venera.generated.resources.retry
import com.lings.venera.generated.resources.select_a_folder
import com.lings.venera.generated.resources.send
import com.lings.venera.generated.resources.sync_failed_error
import com.lings.venera.generated.resources.this_comic_source_has_no_favorite_folders
import com.lings.venera.generated.resources.upvote
import com.lings.venera.generated.resources.view_all_replies
import com.lings.venera.generated.resources.write_a_comment
import com.lings.venera.i18n.localizedString
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicPage
import com.lings.venera.model.Comment
import com.lings.venera.model.NetworkFavoriteFolder
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.LocalNavigationPageVisible
import com.lings.venera.ui.LocalVeneraPageBackdrop
import com.lings.venera.ui.VeneraIcons
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppDropdownPreference
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppMoveIcon
import com.lings.venera.ui.components.AppTabRow
import com.lings.venera.ui.components.AppTopBarActions
import com.lings.venera.ui.components.ComicGrid
import com.lings.venera.ui.components.CommentBody
import com.lings.venera.ui.components.GroupedListSkeleton
import com.lings.venera.ui.components.LoadingState
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.RefreshContainer
import com.lings.venera.ui.components.TopBarNavigation
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.components.contentInset
import com.lings.venera.ui.handleContentLink
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.Import
import top.yukonga.miuix.kmp.icon.symbol.Send
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun NetworkFavoritesPage(
    container: AppContainer,
    route: AppRoute.NetworkFavorites,
    onBack: () -> Unit,
    openComic: (Comic) -> Unit,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    navigation: TopBarNavigation? = TopBarNavigation.Back,
    locationBar: @Composable () -> Unit = {},
    rootTitle: String? = null,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val implicitData by container.implicitDataStore.data.collectAsState()
    val sources by container.sourceService.sources.collectAsState()
    val folderSelectionKey = "$NETWORK_FAVORITE_FOLDER_SELECTION_PREFIX${route.sourceKey}"
    val rememberedFolderId =
        (implicitData[folderSelectionKey] as? JsonPrimitive)
            ?.contentOrNull
            ?.ifEmpty { null }
    var folders by remember(route.sourceKey) { mutableStateOf<List<NetworkFavoriteFolder>>(emptyList()) }
    var selectedFolderId by
        remember(route.sourceKey, route.folderId) {
            mutableStateOf(route.folderId ?: rememberedFolderId)
        }
    var resultPages by
        remember(route.sourceKey, selectedFolderId) { mutableStateOf<Map<Int, ComicPage>>(emptyMap()) }
    var page by remember(route.sourceKey, selectedFolderId) { mutableIntStateOf(1) }
    var loading by remember(route.sourceKey, selectedFolderId) { mutableStateOf(false) }
    var refreshing by remember(route.sourceKey, selectedFolderId) { mutableStateOf(false) }
    var loadingMore by remember(route.sourceKey, selectedFolderId) { mutableStateOf(false) }
    var initialized by remember(route.sourceKey, selectedFolderId) { mutableStateOf(false) }
    var error by remember(route.sourceKey, selectedFolderId) { mutableStateOf<String?>(null) }
    var canLoadMore by remember(route.sourceKey, selectedFolderId) { mutableStateOf(true) }
    var importMessage by remember(route) { mutableStateOf<String?>(null) }
    var showImportOptions by remember(route) { mutableStateOf(false) }
    var pendingDeleteFolder by remember(route) { mutableStateOf<NetworkFavoriteFolder?>(null) }
    var importPageLimit by
        remember(route, implicitData) {
            mutableIntStateOf(
                (implicitData[FAVORITES_SYNC_PAGE_LIMIT_KEY] as? JsonPrimitive)
                    ?.contentOrNull
                    ?.toIntOrNull()
                    .normalizedFavoriteSyncPageLimit(),
            )
        }
    val newFolderName = remember(route.sourceKey) { TextFieldState() }
    var showCreateFolder by remember(route.sourceKey) { mutableStateOf(false) }
    var creatingFolder by remember(route.sourceKey) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val paginationRequestGuard =
        remember(route.sourceKey, selectedFolderId) { PaginationRequestGuard() }
    val source = sources.firstOrNull { it.key == route.sourceKey }
    val favoriteDefinition = source?.favorites
    val isMultiFolder = favoriteDefinition?.multiFolder == true
    val allFavoritesLabel = stringResource(Res.string.all)
    val folderOptions =
        remember(folders, favoriteDefinition?.allFavoritesId, allFavoritesLabel) {
            networkFavoriteFolderOptions(
                folders = folders,
                allFavoritesId = favoriteDefinition?.allFavoritesId,
                allLabel = allFavoritesLabel,
            )
        }
    val routeTitle =
        folderOptions.firstOrNull { folder -> folder.id == selectedFolderId }?.name
            ?: if (route.title == "Network Favorites") stringResource(Res.string.network_favorites) else route.title
    val comicContentPadding = PaddingValues(16.dp)
    AppFeedbackEffect(importMessage) { importMessage = null }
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

    fun selectFolder(folderId: String?) {
        selectedFolderId = folderId
        scope.launch {
            container.implicitDataStore.put(
                folderSelectionKey,
                JsonPrimitive(folderId.orEmpty()),
            )
        }
    }

    suspend fun loadFolders() {
        if (!isMultiFolder) return
        when (val response = container.sourceService.favoriteFolders(route.sourceKey)) {
            is AppResult.Success -> {
                folders = response.value.distinctBy(NetworkFavoriteFolder::id)
                val resolvedFolderId =
                    resolveNetworkFavoriteFolderSelection(
                        currentFolderId = selectedFolderId,
                        folders = folders,
                        allFavoritesId = favoriteDefinition.allFavoritesId,
                    )
                if (resolvedFolderId != selectedFolderId) {
                    selectFolder(resolvedFolderId)
                }
                if (resolvedFolderId == null) initialized = true
                error = null
            }

            is AppResult.Failure -> {
                error = response.message
            }
        }
    }

    suspend fun loadComics(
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
            resultPages = emptyMap()
            page = 1
        }
        try {
            when (
                val response =
                    container.sourceService.networkFavorites(
                        sourceKey = route.sourceKey,
                        folderId = if (isMultiFolder) selectedFolderId else null,
                        page = targetPage,
                        next = previousNext,
                    )
            ) {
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

    LaunchedEffect(route.sourceKey, source?.key, isMultiFolder) {
        if (source != null && isMultiFolder && (embedded || route.folderId == null)) loadFolders()
    }
    LaunchedEffect(route.sourceKey, selectedFolderId, source?.key, isMultiFolder) {
        if (source == null || (isMultiFolder && selectedFolderId == null)) return@LaunchedEffect
        loadComics(reset = true)
        if (resultPages.values.any { it.comics.isNotEmpty() }) gridState.scrollToItem(0)
    }
    LaunchedEffect(page, settings.comicListDisplayMode) {
        if (settings.comicListDisplayMode == "paging") gridState.scrollToItem(0)
    }
    AppConfirmDialog(
        show = pendingDeleteFolder != null,
        title = stringResource(Res.string.delete_folder_28807e),
        message = stringResource(Res.string.delete_folder_f, pendingDeleteFolder?.name.orEmpty()),
        destructive = true,
        onDismissRequest = { pendingDeleteFolder = null },
        onConfirm = {
            val folder = pendingDeleteFolder ?: return@AppConfirmDialog
            pendingDeleteFolder = null
            scope.launch {
                when (val result = container.sourceService.deleteNetworkFavoriteFolder(route.sourceKey, folder.id)) {
                    is AppResult.Success -> loadFolders()
                    is AppResult.Failure -> importMessage = result.message
                }
            }
        },
    )

    AppDialog(
        show = showImportOptions,
        title = stringResource(Res.string.import_to_local),
        onDismissRequest = { showImportOptions = false },
    ) {
        AppDropdownPreference(
            items =
                FAVORITE_SYNC_PAGE_LIMITS.map { limit ->
                    if (limit == Int.MAX_VALUE) stringResource(Res.string.all) else limit.toString()
                },
            selectedIndex = FAVORITE_SYNC_PAGE_LIMITS.indexOf(importPageLimit).coerceAtLeast(0),
            title = stringResource(Res.string.pages),
            onSelectedIndexChange = { index ->
                importPageLimit = FAVORITE_SYNC_PAGE_LIMITS[index]
                scope.launch {
                    container.implicitDataStore.put(
                        FAVORITES_SYNC_PAGE_LIMIT_KEY,
                        JsonPrimitive(importPageLimit),
                    )
                }
            },
        )
        TextButton(
            text = stringResource(Res.string.import),
            colors = ButtonDefaults.textButtonColorsPrimary(),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            onClick = {
                showImportOptions = false
                scope.launch {
                    val importResult =
                        importNetworkFavoriteFolder(
                            container = container,
                            sourceKey = route.sourceKey,
                            sourceFolder = if (isMultiFolder) selectedFolderId else null,
                            requestedName = routeTitle,
                            requestLimit = importPageLimit,
                        )
                    importMessage =
                        if (importResult.error == null) {
                            getString(
                                Res.string.imported_a_comics_loaded_b_pages_received_c_comics,
                                importResult.imported,
                                importResult.requests,
                                importResult.received,
                            )
                        } else {
                            getString(Res.string.sync_failed_error, importResult.error)
                        }
                }
            },
        )
    }

    AppDialog(
        show = showCreateFolder,
        title = stringResource(Res.string.create_folder),
        onDismissRequest = { if (!creatingFolder) showCreateFolder = false },
        dismissText = stringResource(Res.string.cancel),
        confirmText = stringResource(Res.string.create_folder),
        confirmEnabled = newFolderName.text.isNotBlank() && !creatingFolder,
        onConfirm = {
            if (!creatingFolder && newFolderName.text.isNotBlank()) {
                val folderName = newFolderName.text.toString().trim()
                creatingFolder = true
                scope.launch {
                    try {
                        when (
                            val result =
                                container.sourceService.addNetworkFavoriteFolder(
                                    route.sourceKey,
                                    folderName,
                                )
                        ) {
                            is AppResult.Success -> {
                                newFolderName.clearText()
                                showCreateFolder = false
                                loadFolders()
                            }

                            is AppResult.Failure -> {
                                importMessage = result.message
                            }
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        AppLogger.warning("NetworkFavorites", "Failed to create favorite folder", error)
                        importMessage = error.message
                    } finally {
                        creatingFolder = false
                    }
                }
            }
        },
    ) {
        TextField(
            state = newFolderName,
            enabled = !creatingFolder,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(Res.string.folder_name),
            lineLimits = TextFieldLineLimits.SingleLine,
        )
    }

    val pageActions: @Composable RowScope.() -> Unit = {
        AppTopBarActions(
            menuEntries =
                buildList {
                    add(
                        DropdownEntry(
                            items =
                                listOf(
                                    appMenuItem(
                                        text = stringResource(Res.string.import_to_local),
                                        icon = MiuixIcons.Symbol.Import.vector,
                                        enabled = source != null && (!isMultiFolder || selectedFolderId != null),
                                        onClick = { showImportOptions = true },
                                    ),
                                ),
                        ),
                    )
                    val folderActions =
                        buildList {
                            if (favoriteDefinition?.canAddFolder == true) {
                                add(
                                    appMenuItem(
                                        text = stringResource(Res.string.create_folder),
                                        icon = MiuixIcons.Symbol.Add.vector,
                                        onClick = { showCreateFolder = true },
                                    ),
                                )
                            }
                            val currentFolder = folders.firstOrNull { it.id == selectedFolderId }
                            if (favoriteDefinition?.canDeleteFolder == true && currentFolder != null &&
                                currentFolder.id != favoriteDefinition.allFavoritesId
                            ) {
                                add(
                                    appMenuItem(
                                        text = stringResource(Res.string.delete_folder_28807e),
                                        icon = MiuixIcons.Symbol.Delete.vector,
                                        destructive = true,
                                        onClick = { pendingDeleteFolder = currentFolder },
                                    ),
                                )
                            }
                        }
                    if (folderActions.isNotEmpty()) add(DropdownEntry(items = folderActions))
                },
        )
    }
    val folderBar: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            if ((isMultiFolder && folderOptions.isNotEmpty()) || embedded) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isMultiFolder && folderOptions.isNotEmpty()) {
                        CompositionLocalProvider(
                            LocalVeneraPageBackdrop provides if (embedded) null else LocalVeneraPageBackdrop.current,
                        ) {
                            AppTabRow(
                                tabs = folderOptions.map(NetworkFavoriteFolder::name),
                                selectedTabIndex =
                                    folderOptions
                                        .indexOfFirst { it.id == selectedFolderId }
                                        .coerceIn(0, folderOptions.lastIndex),
                                onTabSelected = { index ->
                                    folderOptions.getOrNull(index)?.let { selectFolder(it.id) }
                                },
                                modifier = Modifier.weight(1F),
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1F))
                    }
                    if (embedded) pageActions()
                }
            }
            if (settings.comicListDisplayMode == "paging" && result.comics.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        enabled = page > 1 && !loading && !refreshing && !loadingMore,
                        onClick = { page-- },
                    ) {
                        Icon(
                            MiuixIcons.Symbol.ChevronBackward.vector,
                            contentDescription = stringResource(Res.string.previous_page),
                        )
                    }
                    Text(text = "$page", style = MiuixTheme.textStyles.body2)
                    IconButton(
                        enabled =
                            !loading && !refreshing && !loadingMore &&
                                (resultPages.containsKey(page + 1) || canLoadMore),
                        onClick = {
                            if (resultPages.containsKey(page + 1)) {
                                page++
                            } else {
                                scope.launch { loadComics(reset = false) }
                            }
                        },
                    ) {
                        Icon(
                            MiuixIcons.Symbol.ChevronForward.vector,
                            contentDescription = stringResource(Res.string.next_page),
                        )
                    }
                }
            }
        }
    }
    val pageContent: @Composable (PaddingValues) -> Unit = { padding ->
        RefreshContainer(
            isRefreshing = refreshing,
            contentPadding = PaddingValues(top = padding.calculateTopPadding()),
            onRefresh = {
                scope.launch {
                    if (isMultiFolder && (embedded || route.folderId == null)) loadFolders()
                    if (!isMultiFolder || selectedFolderId != null) {
                        loadComics(reset = true, fromPullRefresh = true)
                    }
                }
            },
            modifier = (if (embedded) modifier else Modifier).fillMaxSize(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (embedded) folderBar()
                when {
                    error != null && result.comics.isEmpty() -> {
                        MessageState(
                            stringResource(Res.string.failed_to_load_network_favorites),
                            message = error.orEmpty(),
                            modifier = Modifier.padding(padding),
                            action = {
                                AppInlineAction(
                                    text = stringResource(Res.string.retry),
                                    tone = AppActionTone.Primary,
                                    onClick = {
                                        scope.launch {
                                            if (isMultiFolder) loadFolders()
                                            if (!isMultiFolder || selectedFolderId != null) loadComics(reset = true)
                                        }
                                    },
                                )
                            },
                        )
                    }

                    (!initialized || loading) && result.comics.isEmpty() -> {
                        GroupedListSkeleton(modifier = Modifier.padding(padding))
                    }

                    result.comics.isEmpty() && isMultiFolder && selectedFolderId == null && folders.isNotEmpty() -> {
                        MessageState(stringResource(Res.string.select_a_folder), modifier = Modifier.padding(padding))
                    }

                    result.comics.isEmpty() -> {
                        MessageState(
                            stringResource(Res.string.no_network_favorites),
                            modifier = Modifier.padding(padding),
                        )
                    }

                    else -> {
                        ComicGrid(
                            result.comics,
                            openComic,
                            modifier = Modifier.weight(1F),
                            contentPadding =
                                PaddingValues(
                                    start = 16.dp,
                                    top = padding.calculateTopPadding() + 16.dp,
                                    end = 16.dp,
                                    bottom =
                                        maxOf(
                                            comicContentPadding.calculateBottomPadding(),
                                            padding.calculateBottomPadding() + 16.dp,
                                        ),
                                ),
                            state = gridState,
                            showFavoriteBadge = false,
                            loadingMore = loadingMore,
                            onLoadMore =
                                if (settings.comicListDisplayMode == "continuous" && canLoadMore) {
                                    { scope.launch { loadComics(reset = false) } }
                                } else {
                                    null
                                },
                        )
                    }
                }
            }
        }
    }
    if (embedded) {
        pageContent(PaddingValues())
    } else {
        PageScaffold(
            modifier = modifier,
            title = rootTitle ?: routeTitle,
            largeTopBar = rootTitle != null,
            isContentScrolled = gridState.canScrollBackward,
            onBack = onBack,
            navigation = navigation,
            actions = pageActions,
            bottomContent = {
                Column {
                    locationBar()
                    folderBar()
                }
            },
            content = pageContent,
        )
    }
}

private const val NETWORK_FAVORITE_FOLDER_SELECTION_PREFIX = "networkFavoriteFolder:"

internal fun networkFavoriteFolderOptions(
    folders: List<NetworkFavoriteFolder>,
    allFavoritesId: String?,
    allLabel: String,
): List<NetworkFavoriteFolder> =
    buildList {
        if (allFavoritesId != null) {
            add(NetworkFavoriteFolder(id = allFavoritesId, name = allLabel))
        }
        addAll(folders)
    }.distinctBy(NetworkFavoriteFolder::id)

internal fun resolveNetworkFavoriteFolderSelection(
    currentFolderId: String?,
    folders: List<NetworkFavoriteFolder>,
    allFavoritesId: String?,
): String? {
    val availableFolderIds =
        buildSet {
            if (allFavoritesId != null) add(allFavoritesId)
            folders.forEach { add(it.id) }
        }
    return currentFolderId?.takeIf { it in availableFolderIds }
        ?: allFavoritesId
        ?: folders.firstOrNull()?.id
}

@Composable
fun NetworkFavoriteEditPage(
    container: AppContainer,
    details: ComicDetails,
    onBack: () -> Unit,
) {
    val sources by container.sourceService.sources.collectAsState()
    val source = sources.firstOrNull { it.key == details.sourceKey }
    val favoriteDefinition = source?.favorites
    val singleFolderSelection = favoriteDefinition?.singleFolderForSingleComic == true
    val isMultiFolder = favoriteDefinition?.multiFolder == true
    var folders by remember(details.key) { mutableStateOf<List<NetworkFavoriteFolder>?>(null) }
    var error by remember(details.key) { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var updatingFolder by remember(details.key) { mutableStateOf(false) }
    var loadingFolders by remember(details.key) { mutableStateOf(false) }
    var folderLoadAttempt by remember(details.key) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    AppFeedbackEffect(message) { message = null }
    LaunchedEffect(details.key, source?.key, favoriteDefinition, folderLoadAttempt) {
        if (source == null) return@LaunchedEffect
        loadingFolders = true
        error = null
        try {
            if (favoriteDefinition == null) {
                folders = emptyList()
                return@LaunchedEffect
            }
            if (!isMultiFolder) {
                folders =
                    listOf(
                        NetworkFavoriteFolder(
                            id = "",
                            name = getString(Res.string.network_favorites),
                            isSelected = details.isFavorite == true,
                        ),
                    )
                return@LaunchedEffect
            }
            when (val response = container.sourceService.favoriteFolders(details.sourceKey, details.comicId)) {
                is AppResult.Success -> {
                    folders = response.value.filterNot { it.id == favoriteDefinition.allFavoritesId }
                }

                is AppResult.Failure -> {
                    error = response.message
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            AppLogger.warning("NetworkFavoriteEdit", "Failed to load favorite folders", throwable)
            error = throwable.message ?: getString(Res.string.failed)
        } finally {
            loadingFolders = false
        }
    }
    PageScaffold(
        title = stringResource(Res.string.network_favorites),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        when {
            error != null -> {
                MessageState(
                    stringResource(Res.string.could_not_load_network_favorite_folders),
                    message = error.orEmpty(),
                    modifier = Modifier.padding(padding),
                    action = {
                        AppInlineAction(
                            text = stringResource(Res.string.retry),
                            tone = AppActionTone.Primary,
                            enabled = !loadingFolders,
                            onClick = {
                                if (!loadingFolders) {
                                    loadingFolders = true
                                    folderLoadAttempt++
                                }
                            },
                        )
                    },
                )
            }

            folders == null -> {
                LoadingState(modifier = Modifier.padding(padding))
            }

            folders!!.isEmpty() -> {
                MessageState(
                    stringResource(Res.string.this_comic_source_has_no_favorite_folders),
                    modifier = Modifier.padding(padding),
                )
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            top = padding.calculateTopPadding() + 16.dp,
                            end = 16.dp,
                            bottom = padding.calculateBottomPadding() + 16.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(folders!!, key = NetworkFavoriteFolder::id) { folder ->
                        val canUpdateFolder =
                            folder.isSelected ||
                                favoriteDefinition?.singleFolderForSingleComic != true ||
                                folders.orEmpty().none(NetworkFavoriteFolder::isSelected)
                        Card(modifier = Modifier.fillMaxWidth()) {
                            CheckboxPreference(
                                title = folder.name,
                                summary = localizedString(if (folder.isSelected) "Favorited" else "Not favorited"),
                                checked = folder.isSelected,
                                enabled = canUpdateFolder && !updatingFolder,
                                onCheckedChange = { adding ->
                                    if (!updatingFolder) {
                                        updatingFolder = true
                                        scope.launch {
                                            try {
                                                when (
                                                    val response =
                                                        container.sourceService.updateNetworkFavorite(
                                                            sourceKey = details.sourceKey,
                                                            comicId = details.comicId,
                                                            folderId = folder.id,
                                                            adding = adding,
                                                        )
                                                ) {
                                                    is AppResult.Success -> {
                                                        folders =
                                                            folders.orEmpty().map { item ->
                                                                when {
                                                                    item.id == folder.id -> {
                                                                        item.copy(isSelected = adding)
                                                                    }

                                                                    adding && singleFolderSelection -> {
                                                                        item.copy(isSelected = false)
                                                                    }

                                                                    else -> {
                                                                        item
                                                                    }
                                                                }
                                                            }
                                                        message = getString(Res.string.network_favorites_updated)
                                                    }

                                                    is AppResult.Failure -> {
                                                        message = response.message
                                                    }
                                                }
                                            } catch (error: CancellationException) {
                                                throw error
                                            } catch (error: Exception) {
                                                AppLogger.warning(
                                                    "NetworkFavorites",
                                                    "Failed to update favorite folder",
                                                    error,
                                                )
                                                message = error.message
                                            } finally {
                                                updatingFolder = false
                                            }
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

@Composable
fun CommentsPage(
    container: AppContainer,
    details: ComicDetails,
    chapterId: String?,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
    readerAdvanceAction: (() -> Unit)? = null,
    readerAdvanceDirection: ReaderAdvanceDirection = ReaderAdvanceDirection.Right,
    readerBackAction: (() -> Unit)? = null,
    readerNavigationActive: Boolean = false,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val sources by container.sourceService.sources.collectAsState()
    var comments by remember(details.key, chapterId) { mutableStateOf<List<Comment>>(emptyList()) }
    var page by remember(details.key, chapterId) { mutableIntStateOf(1) }
    var loading by remember(details.key, chapterId) { mutableStateOf(false) }
    var refreshing by remember(details.key, chapterId) { mutableStateOf(false) }
    var loadingMore by remember(details.key, chapterId) { mutableStateOf(false) }
    var initialized by remember(details.key, chapterId) { mutableStateOf(false) }
    var canLoadMore by remember(details.key, chapterId) { mutableStateOf(true) }
    var seenCommentKeys by remember(details.key, chapterId) { mutableStateOf<Set<String>>(emptySet()) }
    var error by remember(details.key, chapterId) { mutableStateOf<String?>(null) }
    val content = remember(details.key, chapterId) { TextFieldState() }
    var replyTarget by remember(details.key, chapterId) { mutableStateOf<CommentReplyTarget?>(null) }
    var replyThreads by
        remember(details.key, chapterId) {
            mutableStateOf<Map<String, ReplyThreadState>>(emptyMap())
        }
    var rootRequestGeneration by remember(details.key, chapterId) { mutableIntStateOf(0) }
    var message by remember(details.key, chapterId) { mutableStateOf<String?>(null) }
    var sending by remember(details.key, chapterId) { mutableStateOf(false) }
    val pageRequestGuard = remember(details.key, chapterId) { CommentPageRequestGuard() }
    val commentsListState = rememberLazyListState()
    val pageVisible = LocalNavigationPageVisible.current
    val scope = rememberCoroutineScope()
    AppFeedbackEffect(message) { message = null }

    fun openLink(link: String) {
        scope.launch { handleContentLink(container, link, navigate) }
    }

    suspend fun load(
        reset: Boolean,
        fromPullRefresh: Boolean = false,
    ) {
        if (!reset && loading) return
        val targetPage = if (reset) 1 else page + 1
        val requestGeneration =
            if (reset) {
                rootRequestGeneration + 1
            } else {
                rootRequestGeneration
            }
        if (reset) {
            rootRequestGeneration = requestGeneration
            pageRequestGuard.reset()
            replyThreads = emptyMap()
        } else if (!pageRequestGuard.tryAcquire(targetPage)) {
            return
        }
        loading = true
        refreshing = fromPullRefresh
        loadingMore = !reset
        if (reset) error = null
        try {
            when (
                val response =
                    container.sourceService.comments(
                        sourceKey = details.sourceKey,
                        comicId = details.comicId,
                        subId = details.subId,
                        page = targetPage,
                        replyTo = null,
                        chapterId = chapterId,
                    )
            ) {
                is AppResult.Success -> {
                    if (requestGeneration != rootRequestGeneration) return
                    val incoming = response.value.comments.distinctBy(Comment::paginationKey)
                    val unseen =
                        if (reset) {
                            incoming
                        } else {
                            incoming.filterNot { comment -> comment.paginationKey() in seenCommentKeys }
                        }
                    val visible = unseen.filterNot { comment -> comment.isBlockedBy(settings.blockedCommentWords) }
                    comments = if (reset) visible else comments + visible
                    seenCommentKeys =
                        if (reset) {
                            incoming.mapTo(mutableSetOf(), Comment::paginationKey)
                        } else {
                            seenCommentKeys + unseen.map(Comment::paginationKey)
                        }
                    page = targetPage
                    canLoadMore =
                        shouldLoadNextCommentPage(
                            currentPage = targetPage,
                            receivedCount = response.value.comments.size,
                            maxPage = response.value.maxPage,
                        ) && (reset || unseen.isNotEmpty())
                    error = null
                    initialized = true
                }

                is AppResult.Failure -> {
                    if (requestGeneration != rootRequestGeneration) return
                    if (reset && details.comments.isNotEmpty()) {
                        comments = details.comments.filterNot { it.isBlockedBy(settings.blockedCommentWords) }
                    }
                    error = response.message
                    if (!reset) {
                        canLoadMore = false
                        message = response.message
                    }
                    initialized = true
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            if (requestGeneration != rootRequestGeneration) return
            val failure = throwable.message ?: "Failed to load comments"
            error = failure
            if (!reset) {
                canLoadMore = false
                message = failure
            }
            initialized = true
            AppLogger.warning("Comments", "Failed to load comments from ${details.sourceKey}", throwable)
        } finally {
            if (requestGeneration == rootRequestGeneration) {
                if (!reset && page != targetPage) pageRequestGuard.release(targetPage)
                loading = false
                refreshing = false
                loadingMore = false
            }
        }
    }

    suspend fun loadReplyThread(
        rootId: String,
        reset: Boolean,
    ) {
        val current = replyThreads[rootId] ?: ReplyThreadState(expanded = true)
        val request = beginReplyThreadRequest(rootId = rootId, current = current, reset = reset) ?: return
        replyThreads = replyThreads + (rootId to request.state)
        try {
            when (
                val response =
                    container.sourceService.comments(
                        sourceKey = details.sourceKey,
                        comicId = details.comicId,
                        subId = details.subId,
                        page = request.token.page,
                        replyTo = rootId,
                        chapterId = chapterId,
                    )
            ) {
                is AppResult.Success -> {
                    val live = replyThreads[rootId] ?: return
                    replyThreads =
                        replyThreads +
                        (
                            rootId to
                                acceptReplyThreadPage(
                                    current = live,
                                    token = request.token,
                                    incoming = response.value.comments,
                                    maxPage = response.value.maxPage,
                                    blockedWords = settings.blockedCommentWords,
                                )
                        )
                }

                is AppResult.Failure -> {
                    val live = replyThreads[rootId] ?: return
                    replyThreads =
                        replyThreads + (rootId to rejectReplyThreadPage(live, request.token, response.message))
                    AppLogger.warning(
                        "Comments",
                        "Failed to load replies for $rootId from ${details.sourceKey}: ${response.message}",
                    )
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            val live = replyThreads[rootId] ?: return
            val failure = throwable.message ?: "Failed to load replies"
            replyThreads = replyThreads + (rootId to rejectReplyThreadPage(live, request.token, failure))
            AppLogger.warning("Comments", "Failed to load replies for $rootId from ${details.sourceKey}", throwable)
        }
    }

    LaunchedEffect(details.key, chapterId) { load(reset = true) }
    val source = sources.firstOrNull { it.key == details.sourceKey }
    val canSend =
        if (chapterId == null) source?.hasSendComment == true else source?.hasSendChapterComment == true

    fun sendComment() {
        if (content.text.isBlank() || sending) return
        val submittedContent = content.text.toString()
        val target = replyTarget
        sending = true
        scope.launch {
            try {
                when (
                    val response =
                        container.sourceService.sendComment(
                            sourceKey = details.sourceKey,
                            comicId = details.comicId,
                            content = submittedContent.trim(),
                            subId = details.subId,
                            replyTo = target?.comment?.id,
                            chapterId = chapterId,
                        )
                ) {
                    is AppResult.Success -> {
                        if (content.text.contentEquals(submittedContent) && replyTarget == target) {
                            content.clearText()
                            replyTarget = null
                        }
                        message = getString(Res.string.comment_sent)
                        val replyRootId = replyThreadRootAfterSend(target)
                        if (replyRootId == null) {
                            load(reset = true)
                        } else {
                            comments =
                                comments.map { comment ->
                                    if (comment.id == replyRootId) {
                                        comment.copy(replyCount = (comment.replyCount ?: 0) + 1)
                                    } else {
                                        comment
                                    }
                                }
                            replyThreads =
                                replyThreads.updateReplyThread(replyRootId) { thread ->
                                    thread.copy(expanded = true)
                                }
                            loadReplyThread(rootId = replyRootId, reset = true)
                        }
                    }

                    is AppResult.Failure -> {
                        message = response.message
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.warning("Comments", "Failed to send comment", error)
                message = error.message ?: getString(Res.string.failed)
            } finally {
                sending = false
            }
        }
    }

    fun updateComment(
        commentId: String,
        transform: (Comment) -> Comment,
    ) {
        val updated = updateCommentCollections(comments, replyThreads, commentId, transform)
        comments = updated.roots
        replyThreads = updated.threads
    }

    fun selectReplyTarget(
        comment: Comment,
        rootId: String,
    ) {
        if (canSend && comment.id != null) {
            replyTarget = CommentReplyTarget(comment = comment, rootId = rootId)
        }
    }

    fun toggleReplyThread(comment: Comment) {
        val rootId = comment.id ?: return
        val current = replyThreads[rootId] ?: ReplyThreadState()
        if (current.expanded) {
            replyThreads = replyThreads + (rootId to collapseReplyThread(current))
            return
        }
        replyThreads = replyThreads + (rootId to current.copy(expanded = true))
        if (current.items.isEmpty() && current.error == null) {
            scope.launch { loadReplyThread(rootId = rootId, reset = current.page == 0) }
        }
    }

    fun toggleCommentLike(comment: Comment) {
        val commentId = comment.id ?: return
        scope.launch {
            val liking = comment.isLiked != true
            when (
                val result =
                    container.sourceService.likeComment(
                        details.sourceKey,
                        details.comicId,
                        details.subId,
                        commentId,
                        liking,
                    )
            ) {
                is AppResult.Success -> {
                    updateComment(commentId) { current ->
                        current.copy(
                            isLiked = liking,
                            score = result.value ?: current.score,
                        )
                    }
                }

                is AppResult.Failure -> {
                    message = result.message
                }
            }
        }
    }

    fun toggleCommentVote(
        comment: Comment,
        up: Boolean,
    ) {
        val commentId = comment.id ?: return
        val selected = comment.voteStatus == if (up) 1 else -1
        scope.launch {
            when (
                val result =
                    container.sourceService.voteComment(
                        details.sourceKey,
                        details.comicId,
                        details.subId,
                        commentId,
                        up = up,
                        cancel = selected,
                    )
            ) {
                is AppResult.Success -> {
                    updateComment(commentId) { current ->
                        current.copy(
                            voteStatus =
                                if (selected) {
                                    0
                                } else if (up) {
                                    1
                                } else {
                                    -1
                                },
                            score = result.value ?: current.score,
                        )
                    }
                }

                is AppResult.Failure -> {
                    message = result.message
                }
            }
        }
    }

    LaunchedEffect(commentsListState, details.key, chapterId, pageVisible) {
        snapshotFlow {
            val layoutInfo = commentsListState.layoutInfo
            val lastVisibleItem = layoutInfo.visibleItemsInfo.lastOrNull()
            val nearEnd =
                shouldPrefetchComments(
                    commentCount = comments.size,
                    lastVisibleIndex = lastVisibleItem?.index ?: -1,
                    lastVisibleKey = lastVisibleItem?.key,
                )
            CommentPaginationRequest(
                page = page,
                initialized = initialized,
                nearEnd = nearEnd,
                canLoadMore = canLoadMore,
                loading = loading,
                hasError = error != null,
                pageVisible = pageVisible,
            )
        }.distinctUntilChanged()
            .collect { request ->
                if (request.shouldLoad) load(reset = false)
            }
    }

    PageScaffold(
        title =
            if (chapterId == null) {
                stringResource(Res.string.comments)
            } else {
                stringResource(Res.string.chapter_comments)
            },
        onBack = onBack,
        isContentScrolled = commentsListState.canScrollBackward,
        bottomBar = {
            if (canSend) {
                CommentComposer(
                    state = content,
                    replyTo = replyTarget?.comment,
                    onCancelReply = { replyTarget = null },
                    enabled = content.text.isNotBlank() && !loading && !sending,
                    sending = sending,
                    onSend = ::sendComment,
                )
            }
        },
    ) { padding ->
        ReaderCommentsNavigation(
            active = readerNavigationActive && pageVisible,
            onPrevious = readerBackAction,
            onNext = readerAdvanceAction,
            rightToLeft = readerAdvanceDirection == ReaderAdvanceDirection.Left,
            contentPadding = padding,
        ) { wideNavigation ->
            RefreshContainer(
                isRefreshing = refreshing,
                onRefresh = { scope.launch { load(reset = true, fromPullRefresh = true) } },
                contentPadding = PaddingValues(top = padding.calculateTopPadding()),
                modifier =
                    Modifier
                        .fillMaxSize(),
            ) {
                Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    when {
                        (!initialized || loading) && comments.isEmpty() -> {
                            GroupedListSkeleton(modifier = Modifier.padding(padding))
                        }

                        error != null && comments.isEmpty() -> {
                            MessageState(
                                stringResource(Res.string.failed_to_load_comments),
                                message = error.orEmpty(),
                                modifier = Modifier.padding(padding),
                                action = {
                                    AppInlineAction(
                                        text = stringResource(Res.string.retry),
                                        tone = AppActionTone.Primary,
                                        onClick = { scope.launch { load(reset = true) } },
                                    )
                                },
                            )
                        }

                        comments.isEmpty() -> {
                            MessageState(
                                stringResource(Res.string.no_comments_yet),
                                modifier = Modifier.padding(padding),
                            )
                        }

                        else -> {
                            LazyColumn(
                                state = commentsListState,
                                modifier = Modifier.weight(1f).widthIn(max = 840.dp),
                                contentPadding =
                                    PaddingValues(
                                        start = 16.dp,
                                        top = padding.calculateTopPadding() + 4.dp,
                                        end = 16.dp,
                                        bottom =
                                            padding.calculateBottomPadding() +
                                                if (readerAdvanceAction == null) 16.dp else 88.dp,
                                    ),
                            ) {
                                itemsIndexed(
                                    comments,
                                    key = { index, comment ->
                                        COMMENT_ITEM_KEY_PREFIX +
                                            (comment.id ?: "${comment.userName}:${comment.content.hashCode()}") +
                                            ":$index"
                                    },
                                ) { index, comment ->
                                    val rootId = comment.id
                                    val thread = rootId?.let(replyThreads::get) ?: ReplyThreadState()
                                    Column(modifier = Modifier.fillMaxWidth().animateItem(placementSpec = null)) {
                                        if (index > 0) {
                                            HorizontalDivider(
                                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06F),
                                            )
                                        }
                                        CommentBody(
                                            comment = comment,
                                            sourceKey = details.sourceKey,
                                            fontSize = settings.commentFontSize.sp,
                                            onOpenLink = ::openLink,
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .then(
                                                        if (canSend && rootId != null) {
                                                            Modifier.clickable {
                                                                selectReplyTarget(comment = comment, rootId = rootId)
                                                            }
                                                        } else {
                                                            Modifier
                                                        },
                                                    ).padding(
                                                        top = 12.dp,
                                                        bottom = if ((comment.replyCount ?: 0) > 0) 0.dp else 8.dp,
                                                    ),
                                            metadata =
                                                comment.time?.takeIf(String::isNotBlank)?.let { time ->
                                                    { CommentTime(time) }
                                                },
                                            footer = {
                                                CommentActionRow(
                                                    comment = comment,
                                                    canReply = canSend && rootId != null,
                                                    onReply =
                                                        rootId?.let { id ->
                                                            { selectReplyTarget(comment = comment, rootId = id) }
                                                        },
                                                    onLike =
                                                        if (source?.hasCommentLike == true && rootId != null) {
                                                            { toggleCommentLike(comment) }
                                                        } else {
                                                            null
                                                        },
                                                    onVote =
                                                        if (source?.hasCommentVote == true && rootId != null) {
                                                            { up -> toggleCommentVote(comment, up) }
                                                        } else {
                                                            null
                                                        },
                                                )
                                            },
                                        )
                                        if ((comment.replyCount ?: 0) > 0 && rootId != null) {
                                            Column(
                                                modifier =
                                                    Modifier.padding(start = comment.contentInset(), bottom = 8.dp),
                                            ) {
                                                ReplyThreadToggle(
                                                    replyCount = comment.replyCount ?: 0,
                                                    expanded = thread.expanded,
                                                    onClick = { toggleReplyThread(comment) },
                                                )
                                                ReplyThreadVisibility(expanded = thread.expanded) {
                                                    ReplyThreadContent(
                                                        state = thread,
                                                        sourceKey = details.sourceKey,
                                                        fontSize = settings.commentFontSize.sp,
                                                        canReply = canSend,
                                                        hasLike = source?.hasCommentLike == true,
                                                        hasVote = source?.hasCommentVote == true,
                                                        onOpenLink = ::openLink,
                                                        onReply = { reply ->
                                                            selectReplyTarget(comment = reply, rootId = rootId)
                                                        },
                                                        onLike = ::toggleCommentLike,
                                                        onVote = ::toggleCommentVote,
                                                        onRetry = {
                                                            scope.launch {
                                                                loadReplyThread(
                                                                    rootId = rootId,
                                                                    reset = thread.page == 0,
                                                                )
                                                            }
                                                        },
                                                        onLoadMore = {
                                                            scope.launch {
                                                                loadReplyThread(rootId = rootId, reset = false)
                                                            }
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (loadingMore) {
                                    item(key = "comments-loading-more") {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            InfiniteProgressIndicator(size = 24.dp)
                                        }
                                    }
                                }
                                if (error != null && !loadingMore) {
                                    item(key = "comments-load-error") {
                                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp)) {
                                            Text(
                                                text = error.orEmpty(),
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                style = MiuixTheme.textStyles.body2,
                                            )
                                            AppInlineAction(
                                                text = stringResource(Res.string.retry),
                                                tone = AppActionTone.Primary,
                                                modifier = Modifier.padding(top = 8.dp),
                                                onClick = { scope.launch { load(reset = false) } },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val readerAdvanceOnLeft = readerAdvanceDirection == ReaderAdvanceDirection.Left
            AnimatedVisibility(
                visible = readerAdvanceAction != null && !wideNavigation,
                modifier =
                    Modifier
                        .align(
                            if (readerAdvanceOnLeft) {
                                AbsoluteAlignment.BottomLeft
                            } else {
                                AbsoluteAlignment.BottomRight
                            },
                        ).absolutePadding(
                            left = if (readerAdvanceOnLeft) 20.dp else 0.dp,
                            right = if (readerAdvanceOnLeft) 0.dp else 20.dp,
                            bottom = padding.calculateBottomPadding() + 16.dp,
                        ),
                enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.82F),
                exit = fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.82F),
            ) {
                ReaderAdvanceButton(
                    direction = readerAdvanceDirection,
                    onClick = { readerAdvanceAction?.invoke() },
                )
            }
        }
    }
}

@Composable
private fun CommentTime(time: String) {
    Text(
        text = time,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        style = MiuixTheme.textStyles.footnote2,
    )
}

/** The comment is the content, so its actions stay at the size of a caption. */
@Composable
private fun CommentActionRow(
    comment: Comment,
    canReply: Boolean,
    onReply: (() -> Unit)?,
    onLike: (() -> Unit)?,
    onVote: ((Boolean) -> Unit)?,
) {
    if (!canReply && onLike == null && onVote == null) return
    val colors = MiuixTheme.colorScheme
    val muted = colors.onSurfaceVariantSummary
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (canReply && onReply != null) {
            CommentAction(onClick = onReply) {
                Text(stringResource(Res.string.reply), color = muted, style = MiuixTheme.textStyles.footnote1)
            }
        }
        if (onLike != null) {
            CommentAction(onClick = onLike) {
                Icon(
                    if (comment.isLiked ==
                        true
                    ) {
                        MiuixIcons.Symbol.FavoritesFill.vector
                    } else {
                        MiuixIcons.Symbol.Favorites.vector
                    },
                    contentDescription = localizedString(if (comment.isLiked == true) "Unlike" else "Like"),
                    modifier = Modifier.size(16.dp),
                    tint = if (comment.isLiked == true) colors.primary else muted,
                )
                Text((comment.score ?: 0).toString(), color = muted, style = MiuixTheme.textStyles.footnote1)
            }
        }
        if (onVote != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CommentAction(onClick = { onVote(true) }) {
                    Icon(
                        VeneraIcons.VoteUp.forState(comment.voteStatus == 1),
                        contentDescription = stringResource(Res.string.upvote),
                        modifier = Modifier.size(16.dp),
                        tint = if (comment.voteStatus == 1) colors.primary else muted,
                    )
                }
                Text(
                    (comment.score ?: 0).toString(),
                    modifier = Modifier.padding(horizontal = 4.dp),
                    color = muted,
                    style = MiuixTheme.textStyles.footnote1,
                )
                CommentAction(onClick = { onVote(false) }) {
                    Icon(
                        VeneraIcons.VoteDown.forState(comment.voteStatus == -1),
                        contentDescription = stringResource(Res.string.downvote),
                        modifier = Modifier.size(16.dp),
                        tint = if (comment.voteStatus == -1) colors.error else muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentAction(
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            Modifier
                .heightIn(min = 36.dp)
                .widthIn(min = 32.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
private fun ReplyThreadToggle(
    replyCount: Int,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    CommentAction(onClick = onClick) {
        Text(
            text =
                if (expanded) {
                    stringResource(Res.string.collapse)
                } else {
                    stringResource(Res.string.view_all_replies, replyCount)
                },
            color = MiuixTheme.colorScheme.primary,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
        )
        AppMoveIcon(
            up = expanded,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = MiuixTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun ReplyThreadContent(
    state: ReplyThreadState,
    sourceKey: String,
    fontSize: TextUnit,
    canReply: Boolean,
    hasLike: Boolean,
    hasVote: Boolean,
    onOpenLink: (String) -> Unit,
    onReply: (Comment) -> Unit,
    onLike: (Comment) -> Unit,
    onVote: (Comment, Boolean) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.items.forEachIndexed { index, reply ->
                if (index > 0) {
                    HorizontalDivider(color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06F))
                }
                val canReplyToItem = canReply && reply.id != null
                CommentBody(
                    comment = reply,
                    sourceKey = sourceKey,
                    fontSize = fontSize,
                    onOpenLink = onOpenLink,
                    modifier =
                        Modifier.fillMaxWidth().then(
                            if (canReplyToItem) {
                                Modifier.clickable { onReply(reply) }
                            } else {
                                Modifier
                            },
                        ),
                    metadata = reply.time?.takeIf(String::isNotBlank)?.let { time -> { CommentTime(time) } },
                    footer = {
                        CommentActionRow(
                            comment = reply,
                            canReply = canReplyToItem,
                            onReply = if (canReplyToItem) ({ onReply(reply) }) else null,
                            onLike = if (hasLike && reply.id != null) ({ onLike(reply) }) else null,
                            onVote =
                                if (hasVote && reply.id != null) {
                                    { up -> onVote(reply, up) }
                                } else {
                                    null
                                },
                        )
                    },
                )
            }
            if (state.loading) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    InfiniteProgressIndicator(size = 24.dp)
                }
            }
            state.error?.let { failure ->
                Card(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = failure,
                        modifier = Modifier.padding(bottom = 8.dp),
                        color = MiuixTheme.colorScheme.error,
                        style = MiuixTheme.textStyles.footnote1,
                    )
                    ReplyThreadTextAction(
                        text = stringResource(Res.string.retry),
                        onClick = onRetry,
                    )
                }
            }
            if (!state.loading && state.error == null && state.items.isEmpty()) {
                Text(
                    text = stringResource(Res.string.no_comments_yet),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                )
            }
            if (!state.loading && state.error == null && state.items.isNotEmpty() && state.canLoadMore) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    ReplyThreadTextAction(
                        text = stringResource(Res.string.load_more),
                        onClick = onLoadMore,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReplyThreadTextAction(
    text: String,
    onClick: () -> Unit,
) {
    AppInlineAction(text = text, onClick = onClick)
}

@Composable
private fun ReaderAdvanceButton(
    direction: ReaderAdvanceDirection,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(Res.string.next_chapter)
    val tint = MiuixTheme.colorScheme.onPrimary
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        when (direction) {
            ReaderAdvanceDirection.Down -> {
                AppMoveIcon(up = false, contentDescription = label, modifier = Modifier.size(26.dp), tint = tint)
            }

            else -> {
                Icon(
                    imageVector =
                        if (direction == ReaderAdvanceDirection.Left) {
                            MiuixIcons.Symbol.ChevronBackward.vector
                        } else {
                            MiuixIcons.Symbol.ChevronForward.vector
                        },
                    contentDescription = label,
                    modifier = Modifier.size(26.dp),
                    tint = tint,
                )
            }
        }
    }
}

internal fun shouldLoadNextCommentPage(
    currentPage: Int,
    receivedCount: Int,
    maxPage: Int?,
): Boolean = receivedCount > 0 && (maxPage == null || currentPage < maxPage)

internal data class CommentPaginationRequest(
    val page: Int,
    val initialized: Boolean,
    val nearEnd: Boolean,
    val canLoadMore: Boolean,
    val loading: Boolean,
    val hasError: Boolean,
    val pageVisible: Boolean = true,
) {
    val shouldLoad: Boolean
        get() = initialized && nearEnd && canLoadMore && !loading && !hasError && pageVisible
}

internal class CommentPageRequestGuard {
    private val requestedPages = mutableSetOf<Int>()

    fun tryAcquire(page: Int): Boolean = requestedPages.add(page)

    fun release(page: Int) = requestedPages.remove(page)

    fun reset() = requestedPages.clear()
}

internal fun Comment.paginationKey(): String =
    id?.takeIf(String::isNotBlank)
        ?: listOf(userName, time.orEmpty(), content).joinToString(separator = "\u0000")

internal fun shouldPrefetchComments(
    commentCount: Int,
    lastVisibleIndex: Int,
    lastVisibleKey: Any?,
): Boolean =
    commentCount > 0 &&
        (lastVisibleKey as? String)?.startsWith(COMMENT_ITEM_KEY_PREFIX) == true &&
        lastVisibleIndex >= (commentCount - 1 - COMMENT_PREFETCH_DISTANCE)

private val COMMENT_COMPOSER_RADIUS = 24.dp
private const val COMMENT_ITEM_KEY_PREFIX = "comment:"
private const val COMMENT_PREFETCH_DISTANCE = 3

@Composable
private fun CommentComposer(
    state: TextFieldState,
    replyTo: Comment?,
    onCancelReply: () -> Unit,
    enabled: Boolean,
    sending: Boolean,
    onSend: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    var displayedReply by remember { mutableStateOf(replyTo) }
    val replyPreview = replyTo ?: displayedReply
    LaunchedEffect(replyTo) {
        val current = replyTo ?: return@LaunchedEffect
        displayedReply = current
        runCatching { focusRequester.requestFocus() }
            .onFailure { throwable ->
                AppLogger.warning("Comments", "Failed to focus the comment composer", throwable)
            }
    }
    val backdrop = LocalVeneraPageBackdrop.current
    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5F
    val corner = CornerSize(COMMENT_COMPOSER_RADIUS)
    val shape = remember { GlassShape(corner, corner, corner, corner) }
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .glassPanel(
                        backdrop = backdrop,
                        shape = shape,
                        material = GlassMaterials.puredThinGlass(dark),
                        stroke = GlassEdgeStrokes.forTheme(dark),
                        shadow = GlassShadows.Float,
                        shading = false,
                        fallback =
                            Modifier
                                .clip(RoundedCornerShape(COMMENT_COMPOSER_RADIUS))
                                .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                    ).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AnimatedVisibility(
                visible = replyTo != null,
                enter = fadeIn(tween(180)) + expandVertically(tween(220), expandFrom = Alignment.Top),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(190), shrinkTowards = Alignment.Top),
            ) {
                replyPreview?.let { comment ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1F)) {
                            Text(
                                text = stringResource(Res.string.reply_to_user, comment.userName),
                                color = MiuixTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                style = MiuixTheme.textStyles.footnote1,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = comment.content,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                style = MiuixTheme.textStyles.footnote1,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onCancelReply, modifier = Modifier.size(40.dp)) {
                            Icon(
                                MiuixIcons.Symbol.Close1.vector,
                                contentDescription = stringResource(Res.string.cancel),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                TextField(
                    state = state,
                    modifier = Modifier.weight(1F).heightIn(max = 128.dp).focusRequester(focusRequester),
                    insideMargin = DpSize(14.dp, 10.dp),
                    // The glass is the field; a second fill and a focus ring would only box the text in.
                    colors =
                        TextFieldDefaults.textFieldColors(
                            backgroundColor = Color.Transparent,
                            borderColor = Color.Transparent,
                        ),
                    label = stringResource(Res.string.write_a_comment),
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                    textStyle = MiuixTheme.textStyles.body2,
                    cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                )
                IconButton(
                    enabled = enabled,
                    onClick = onSend,
                    modifier = Modifier.size(40.dp),
                    backgroundColor = if (enabled) MiuixTheme.colorScheme.primary else Color.Transparent,
                ) {
                    if (sending) {
                        InfiniteProgressIndicator(size = 20.dp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    } else {
                        Icon(
                            MiuixIcons.Symbol.Send.vector,
                            contentDescription = stringResource(Res.string.send),
                            modifier = Modifier.size(20.dp),
                            tint =
                                if (enabled) {
                                    MiuixTheme.colorScheme.onPrimary
                                } else {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                                },
                        )
                    }
                }
            }
        }
    }
}
