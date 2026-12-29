package com.lings.venera.ui.pages

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.lings.venera.AppContainer
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.getOrNull
import com.lings.venera.data.FavoriteFolderRenameException
import com.lings.venera.data.dartStringHash
import com.lings.venera.data.renameFolderWithSettings
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.all
import com.lings.venera.generated.resources.all_local_favorites
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.cancelled
import com.lings.venera.generated.resources.chapter_order_unavailable_history
import com.lings.venera.generated.resources.collection_empty
import com.lings.venera.generated.resources.comic_display
import com.lings.venera.generated.resources.confirm
import com.lings.venera.generated.resources.copied
import com.lings.venera.generated.resources.copied_count_comics
import com.lings.venera.generated.resources.copy_title
import com.lings.venera.generated.resources.copy_to_folder
import com.lings.venera.generated.resources.count_comics
import com.lings.venera.generated.resources.create_folder
import com.lings.venera.generated.resources.default
import com.lings.venera.generated.resources.delete
import com.lings.venera.generated.resources.delete_c_comics
import com.lings.venera.generated.resources.delete_comic
import com.lings.venera.generated.resources.delete_folder_28807e
import com.lings.venera.generated.resources.delete_folder_f
import com.lings.venera.generated.resources.down
import com.lings.venera.generated.resources.download
import com.lings.venera.generated.resources.export
import com.lings.venera.generated.resources.filter
import com.lings.venera.generated.resources.folder_already_exists
import com.lings.venera.generated.resources.folder_created
import com.lings.venera.generated.resources.folder_is_not_linked
import com.lings.venera.generated.resources.folder_renamed
import com.lings.venera.generated.resources.folders
import com.lings.venera.generated.resources.follow_scope_rename_recovery_needed
import com.lings.venera.generated.resources.import
import com.lings.venera.generated.resources.imported_a_comics_loaded_b_pages_received_c_comics
import com.lings.venera.generated.resources.imported_count_comics_into_folder
import com.lings.venera.generated.resources.imported_favorites
import com.lings.venera.generated.resources.invalid_favorite_folder_file
import com.lings.venera.generated.resources.invert_selection
import com.lings.venera.generated.resources.jump_to_detail
import com.lings.venera.generated.resources.linked
import com.lings.venera.generated.resources.long_press_and_drag_to_reorder
import com.lings.venera.generated.resources.manage_favorite_folders
import com.lings.venera.generated.resources.more_4bab2d
import com.lings.venera.generated.resources.move_to_folder
import com.lings.venera.generated.resources.moved_count_comics
import com.lings.venera.generated.resources.multi_select
import com.lings.venera.generated.resources.new_folder_name
import com.lings.venera.generated.resources.new_name
import com.lings.venera.generated.resources.no_favorite_folders
import com.lings.venera.generated.resources.no_items
import com.lings.venera.generated.resources.no_results
import com.lings.venera.generated.resources.pages
import com.lings.venera.generated.resources.read
import com.lings.venera.generated.resources.refresh_completed_success_success_failed_failed_skipped_skipped
import com.lings.venera.generated.resources.refresh_info
import com.lings.venera.generated.resources.refreshing
import com.lings.venera.generated.resources.remove_c_comics_from_all_favorite_folders
import com.lings.venera.generated.resources.rename
import com.lings.venera.generated.resources.reverse
import com.lings.venera.generated.resources.saved_to_path
import com.lings.venera.generated.resources.search
import com.lings.venera.generated.resources.select_all
import com.lings.venera.generated.resources.selected_c_comics
import com.lings.venera.generated.resources.set_as_default
import com.lings.venera.generated.resources.source_folder
import com.lings.venera.generated.resources.started_count_downloads
import com.lings.venera.generated.resources.sync
import com.lings.venera.generated.resources.sync_failed_error
import com.lings.venera.generated.resources.target_folder
import com.lings.venera.generated.resources.the_folder_is_linked_to_source
import com.lings.venera.generated.resources.unable_to_import_favorite_folder
import com.lings.venera.generated.resources.unable_to_save_folder
import com.lings.venera.generated.resources.unfavorite
import com.lings.venera.generated.resources.up
import com.lings.venera.generated.resources.update_comics_info
import com.lings.venera.i18n.ChineseConverter
import com.lings.venera.i18n.localizedString
import com.lings.venera.model.COLLECTION_SOURCE_KEY
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicKey
import com.lings.venera.model.FavoriteFolder
import com.lings.venera.model.FavoriteItem
import com.lings.venera.platform.FilePickerFilter
import com.lings.venera.platform.PickedFile
import com.lings.venera.settings.chapterOrderFor
import com.lings.venera.settings.chapterReadingStart
import com.lings.venera.settings.favoriteFolderDisplayMode
import com.lings.venera.settings.hasFavoriteFolderDisplayMode
import com.lings.venera.settings.initializeFavoriteFolderDisplayMode
import com.lings.venera.settings.toggleFavoriteFolderDisplayMode
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.components.AppBackHandler
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppDropdownPreference
import com.lings.venera.ui.components.AppMenuPopup
import com.lings.venera.ui.components.AppMoveIcon
import com.lings.venera.ui.components.AppSearchField
import com.lings.venera.ui.components.AppTopBarActions
import com.lings.venera.ui.components.ComicGrid
import com.lings.venera.ui.components.LocalAppFeedback
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SectionTitle
import com.lings.venera.ui.components.TopBarNavigation
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.navigation.LocalRootNavigationBottomPadding
import com.lings.venera.ui.navigation.withRootNavigationBottomPadding
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Import
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.MoveFile
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Remove2
import top.yukonga.miuix.kmp.icon.symbol.SelectAll
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.icon.symbol.Update
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.time.Clock
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun FavoriteFolderPage(
    container: AppContainer,
    folderName: String,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
    onFolderRenamed: (String) -> Unit = {},
    embedded: Boolean = false,
    navigation: TopBarNavigation? = TopBarNavigation.Back,
    locationBar: @Composable () -> Unit = {},
    rootTitle: String? = null,
) {
    val isAllFolder = folderName == ALL_FAVORITES_FOLDER
    val itemFlow =
        remember(folderName) {
            if (isAllFolder) {
                container.database.favorites.allItems
            } else {
                container.database.favorites.items(folderName)
            }
        }
    val storedItems by itemFlow.collectAsState(emptyList())
    val folders by container.database.favorites.folders
        .collectAsState(emptyList())
    val settings by container.settingsStore.settings.collectAsState()
    val implicitData by container.implicitDataStore.data.collectAsState()
    val sources by container.sourceService.sources.collectAsState()
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current
    val displayMode = settings.favoriteFolderDisplayMode(folderName)
    val hasStoredDisplayMode = settings.hasFavoriteFolderDisplayMode(folderName)
    LaunchedEffect(folderName, hasStoredDisplayMode) {
        if (!hasStoredDisplayMode) {
            container.settingsStore.update { current ->
                current.initializeFavoriteFolderDisplayMode(folderName)
            }
        }
    }
    val baseItems =
        remember(storedItems, isAllFolder) {
            if (isAllFolder) {
                storedItems.distinctBy { item -> item.key }
            } else {
                storedItems
            }
        }
    var refreshing by remember(folderName) { mutableStateOf(false) }
    var query by remember(folderName) { mutableStateOf("") }
    var searchExpanded by remember(folderName) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var selecting by remember(folderName) { mutableStateOf(false) }
    var selectedKeys by remember(folderName) { mutableStateOf<Set<Pair<String, String>>>(emptySet()) }
    var readFilter by
        remember {
            mutableStateOf(
                (implicitData[FAVORITES_READ_FILTER_KEY] as? JsonPrimitive)
                    ?.contentOrNull
                    ?.takeIf(FAVORITE_READ_FILTERS::contains)
                    ?: FAVORITE_READ_FILTERS.first(),
            )
        }
    var sortType by
        remember {
            mutableStateOf(
                (implicitData[FAVORITES_SORT_KEY] as? JsonPrimitive)
                    ?.contentOrNull
                    ?.takeIf(FAVORITE_SORTS::contains)
                    ?: FAVORITE_SORTS.first(),
            )
        }
    var targetFolder by remember(folderName) { mutableStateOf<String?>(null) }
    var reordering by remember(folderName) { mutableStateOf(false) }
    var showSyncOptions by remember(folderName) { mutableStateOf(false) }
    var syncing by remember(folderName) { mutableStateOf(false) }
    var showRenameFolder by remember(folderName) { mutableStateOf(false) }
    val renameFolderName = remember(folderName) { TextFieldState(folderName) }
    var renamingFolder by remember(folderName) { mutableStateOf(false) }
    var pendingDeleteFolder by remember(folderName) { mutableStateOf(false) }
    var deletingFolder by remember(folderName) { mutableStateOf(false) }
    var pendingTransfer by remember(folderName) { mutableStateOf<Boolean?>(null) }
    var pendingUnfavoriteAll by remember(folderName) { mutableStateOf<Boolean?>(null) }
    AppBackHandler(enabled = selecting || reordering) {
        if (selecting) {
            selecting = false
            selectedKeys = emptySet()
        } else {
            reordering = false
        }
    }
    val gridState = rememberLazyGridState()
    val reorderListState = rememberLazyListState()
    var syncPageLimit by
        remember {
            mutableIntStateOf(
                (implicitData[FAVORITES_SYNC_PAGE_LIMIT_KEY] as? JsonPrimitive)
                    ?.contentOrNull
                    ?.toIntOrNull()
                    .normalizedFavoriteSyncPageLimit(),
            )
        }
    val completedKeys: Set<ComicKey> =
        if (readFilter == "All") {
            emptySet()
        } else {
            val historyFlow =
                remember(container.database, folderName) {
                    container.database.history.forFavorites(folderName.takeUnless { isAllFolder })
                }
            val histories by historyFlow.collectAsState(emptyList())
            remember(histories) {
                buildSet {
                    for (item in histories) {
                        val max = item.maxPage ?: continue
                        if (max > 0 && item.pageIndex + 1 >= max) add(item.key)
                    }
                }
            }
        }
    val linkedFolder =
        folders
            .firstOrNull { folder -> folder.name == folderName }
            ?.takeIf { folder -> folder.sourceKey != null }
    val targetFolders = folders.map(FavoriteFolder::name).filter { isAllFolder || it != folderName }
    LaunchedEffect(targetFolders) {
        if (targetFolder !in targetFolders) targetFolder = targetFolders.firstOrNull()
    }
    LaunchedEffect(folderName) {
        gridState.scrollToItem(0)
    }
    val displayedItems =
        remember(baseItems, query, completedKeys, readFilter, sortType, isAllFolder) {
            val filtered =
                if (query.isBlank() && readFilter == "All") {
                    baseItems
                } else {
                    val keywords = query.trim().split(Regex("\\s+")).filter(String::isNotBlank)
                    baseItems.filter { item ->
                        val matchesFilter =
                            when (readFilter) {
                                "UnCompleted" -> item.key !in completedKeys
                                "Completed" -> item.key in completedKeys
                                else -> true
                            }
                        matchesFilter && keywords.all { keyword -> item.matchesFavoriteKeyword(keyword) }
                    }
                }
            when (sortType) {
                "Name Asc" -> filtered.sortedBy { item -> item.title.lowercase() }
                "Name Desc" -> filtered.sortedByDescending { item -> item.title.lowercase() }
                "Time Newest" -> filtered.sortedByDescending(FavoriteItem::createdAt)
                "Time Oldest" -> filtered.sortedBy(FavoriteItem::createdAt)
                "Author" -> filtered.sortedBy { item -> item.author.orEmpty().lowercase() }
                else -> if (isAllFolder) filtered.sortedBy(FavoriteItem::displayOrder) else filtered
            }
        }
    val itemByKey = remember(baseItems) { baseItems.associateBy { item -> item.comicId to item.sourceKey } }
    LaunchedEffect(baseItems) {
        if (selectedKeys.isNotEmpty()) selectedKeys = selectedKeys.intersect(itemByKey.keys)
    }
    val displayedComics = remember(displayedItems) { displayedItems.map(FavoriteItem::toComic) }
    val selectedItems =
        remember(baseItems, selectedKeys) {
            if (selectedKeys.isEmpty()) {
                emptyList()
            } else {
                baseItems.filter { item -> item.comicId to item.sourceKey in selectedKeys }
            }
        }
    val movedSelectedMessage = stringResource(Res.string.moved_count_comics, selectedItems.size)
    val copiedSelectedMessage = stringResource(Res.string.copied_count_comics, selectedItems.size)

    suspend fun read(item: FavoriteItem) {
        val local = container.database.localComics.get(item.comicId, item.sourceKey)
        val history = container.database.history.get(item.comicId, item.sourceKey)
        val preference = settings.chapterOrderFor(item.comicId, item.sourceKey)
        if (local != null && item.sourceKey != COLLECTION_SOURCE_KEY) {
            val start = local.chapterReadingStart(preference, history)
            if (start.unavailableHistory) {
                feedback.show(getString(Res.string.chapter_order_unavailable_history))
                return
            }
            navigate(
                AppRoute.LocalReader(
                    local,
                    start.chapterId,
                    start.pageIndex,
                    showEntryLoadingHero = true,
                ),
            )
            return
        }
        when (val result = container.sourceService.loadDetails(item.sourceKey, item.comicId)) {
            is AppResult.Success -> {
                val start =
                    if (item.sourceKey ==
                        COLLECTION_SOURCE_KEY
                    ) {
                        collectionReadingStart(
                            result.value.chapters
                                ?.all
                                .orEmpty(),
                            history,
                        )
                    } else {
                        chapterReadingStart(
                            result.value.chapters
                                ?.groups
                                .orEmpty(),
                            preference,
                            history,
                        )
                    }
                if (start.unavailableHistory) {
                    feedback.show(getString(Res.string.chapter_order_unavailable_history))
                    return
                }
                navigate(
                    AppRoute.Reader(
                        result.value,
                        start.chapterId.orEmpty(),
                        start.pageIndex,
                        showEntryLoadingHero = true,
                    ),
                )
            }

            is AppResult.Failure -> {
                feedback.show(result.message)
            }
        }
    }

    suspend fun refresh(targets: List<FavoriteItem>) {
        if (refreshing) return
        refreshing = true
        var success = 0
        var failed = 0
        var skipped = 0
        try {
            targets.distinctBy { item -> item.comicId to item.sourceKey }.forEach { item ->
                if (item.sourceKey == "local" || sources.none { source -> source.key == item.sourceKey }) {
                    skipped++
                    return@forEach
                }
                when (val result = container.sourceService.loadDetails(item.sourceKey, item.comicId)) {
                    is AppResult.Success -> {
                        val details = result.value
                        container.database.favorites
                            .foldersContaining(item.comicId, item.sourceKey)
                            .forEach { folder ->
                                val stored =
                                    container.database.favorites
                                        .allNow(folder)
                                        .firstOrNull { value ->
                                            value.comicId == item.comicId &&
                                                value.sourceKey == item.sourceKey
                                        }
                                        ?: return@forEach
                                container.database.favorites.add(
                                    stored.copy(
                                        title = details.title.ifBlank { stored.title },
                                        subtitle = details.subtitle.ifBlank { stored.subtitle.orEmpty() },
                                        author =
                                            details.firstAuthor(container.contentLocalization.authorNamespaces())
                                                ?: stored.author,
                                        tags = details.plainTags.ifEmpty { stored.tags },
                                        cover = details.cover.ifBlank { stored.cover },
                                        lastUpdateTime = details.findUpdateTime() ?: stored.lastUpdateTime,
                                    ),
                                )
                            }
                        success++
                    }

                    is AppResult.Failure -> {
                        failed++
                    }
                }
            }
        } finally {
            refreshing = false
        }
        feedback.show(
            getString(
                Res.string.refresh_completed_success_success_failed_failed_skipped_skipped,
                success,
                failed,
                skipped,
            ),
        )
    }

    fun transferSelected(move: Boolean) {
        val target = targetFolder ?: return
        val timestamp = Clock.System.now().toEpochMilliseconds()
        selectedItems.forEachIndexed { index, item ->
            container.database.favorites.addAt(
                item.copy(folderName = target, displayOrder = timestamp + index),
                settings.newFavoriteAddTo,
            )
            if (move) {
                val sourceFolders =
                    if (isAllFolder) {
                        container.database.favorites.foldersContaining(item.comicId, item.sourceKey)
                    } else {
                        listOf(folderName)
                    }
                sourceFolders.filterNot { folder -> folder == target }.forEach { sourceFolder ->
                    container.database.favorites.remove(sourceFolder, item.comicId, item.sourceKey)
                }
            }
        }
        val resultMessage = if (move) movedSelectedMessage else copiedSelectedMessage
        selectedKeys = emptySet()
        selecting = false
        scope.launch { feedback.show(resultMessage) }
    }

    fun unfavoriteSelected(allFolders: Boolean) {
        selectedItems.forEach { item ->
            val removingFrom =
                if (allFolders || isAllFolder) {
                    container.database.favorites.foldersContaining(item.comicId, item.sourceKey)
                } else {
                    listOf(folderName)
                }
            removingFrom.forEach { folder ->
                container.database.favorites.remove(folder, item.comicId, item.sourceKey)
            }
        }
        selectedKeys = emptySet()
        selecting = false
    }

    var pendingCollectionDownloads by remember { mutableStateOf<List<Pair<String, List<String>>>>(emptyList()) }
    var preparingDownloads by remember { mutableStateOf(false) }
    pendingCollectionDownloads.firstOrNull()?.let { first ->
        CollectionDownloadDialog(
            container,
            first.first,
            first.second,
            onDismissRequest = { pendingCollectionDownloads = emptyList() },
            selections = pendingCollectionDownloads,
        )
    }

    fun downloadSelected() {
        if (preparingDownloads || pendingCollectionDownloads.isNotEmpty()) return
        val downloading = selectedItems.toList()
        preparingDownloads = true
        scope.launch {
            var started = 0
            val collectionSelections = mutableListOf<Pair<String, List<String>>>()
            val failures = mutableListOf<String>()
            try {
                downloading.forEach { item ->
                    try {
                        val details =
                            when (val result = container.sourceService.loadDetails(item.sourceKey, item.comicId)) {
                                is AppResult.Success -> {
                                    result.value
                                }

                                is AppResult.Failure -> {
                                    failures += "${item.title}: ${result.message}"
                                    return@forEach
                                }
                            }
                        val chapters = details.chapters?.all.orEmpty()
                        if (item.sourceKey == COLLECTION_SOURCE_KEY) {
                            if (chapters.isNotEmpty()) {
                                collectionSelections += item.comicId to chapters.map { it.id }
                            } else {
                                failures += "${item.title}: ${getString(Res.string.collection_empty)}"
                            }
                        } else if (chapters.isNotEmpty()) {
                            container.downloadManager.enqueue(details, chapters.map { it.id })
                            started++
                        }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        failures += "${item.title}: ${failure.message.orEmpty()}"
                    }
                }
                pendingCollectionDownloads = collectionSelections
                if (started > 0 || failures.isNotEmpty() || collectionSelections.isEmpty()) {
                    feedback.show(
                        (listOf(getString(Res.string.started_count_downloads, started)) + failures).joinToString("\n"),
                    )
                }
            } finally {
                preparingDownloads = false
            }
        }
    }

    pendingUnfavoriteAll?.let { allFolders ->
        AppConfirmDialog(
            show = true,
            title = localizedString(if (allFolders) "Unfavorite" else "Delete Comic"),
            message =
                if (allFolders) {
                    stringResource(Res.string.remove_c_comics_from_all_favorite_folders, selectedItems.size)
                } else {
                    stringResource(Res.string.delete_c_comics, selectedItems.size)
                },
            destructive = true,
            onDismissRequest = { pendingUnfavoriteAll = null },
            onConfirm = {
                unfavoriteSelected(allFolders)
                pendingUnfavoriteAll = null
            },
        )
    }

    val filterMenuEntries =
        listOf(
            DropdownEntry(
                items =
                    FAVORITE_READ_FILTERS.map { value ->
                        DropdownItem(text = localizedString(value), selected = value == readFilter, onClick = {
                            readFilter = value
                            scope.launch {
                                container.implicitDataStore.put(
                                    FAVORITES_READ_FILTER_KEY,
                                    JsonPrimitive(value),
                                )
                            }
                        })
                    },
            ),
            DropdownEntry(
                items =
                    FAVORITE_SORTS.map { value ->
                        DropdownItem(text = localizedString(value), selected = value == sortType, onClick = {
                            sortType = value
                            scope.launch {
                                container.implicitDataStore.put(
                                    FAVORITES_SORT_KEY,
                                    JsonPrimitive(value),
                                )
                            }
                        })
                    },
            ),
        )

    val unknownErrorMessage = localizedString("Unknown error")

    if (showSyncOptions && linkedFolder != null) {
        val sourceName =
            sources.firstOrNull { source -> source.key == linkedFolder.sourceKey }?.name
                ?: linkedFolder.sourceKey.orEmpty()
        AppDialog(
            show = true,
            title = stringResource(Res.string.sync),
            summary = stringResource(Res.string.the_folder_is_linked_to_source, sourceName),
            onDismissRequest = { showSyncOptions = false },
            dismissText = stringResource(Res.string.cancel),
            confirmText = stringResource(Res.string.sync),
            confirmEnabled = !syncing,
            onConfirm = {
                showSyncOptions = false
                scope.launch {
                    syncing = true
                    val message =
                        try {
                            syncLinkedFavoriteFolder(
                                container,
                                linkedFolder,
                                syncPageLimit,
                            ).message()
                        } catch (throwable: Throwable) {
                            if (throwable is CancellationException) throw throwable
                            AppLogger.warning("FavoriteFolder", "Could not sync favorite folder", throwable)
                            getString(
                                Res.string.sync_failed_error,
                                throwable.message ?: unknownErrorMessage,
                            )
                        } finally {
                            syncing = false
                        }
                    feedback.show(message)
                }
            },
        ) {
            linkedFolder.sourceFolder
                ?.takeIf(String::isNotBlank)
                ?.let { sourceFolder ->
                    BasicComponent(
                        title = stringResource(Res.string.source_folder),
                        summary = sourceFolder,
                    )
                }
            AppDropdownPreference(
                items =
                    FAVORITE_SYNC_PAGE_LIMITS.map { limit ->
                        if (limit == Int.MAX_VALUE) stringResource(Res.string.all) else limit.toString()
                    },
                selectedIndex = FAVORITE_SYNC_PAGE_LIMITS.indexOf(syncPageLimit).coerceAtLeast(0),
                title = stringResource(Res.string.pages),
                onSelectedIndexChange = { index ->
                    syncPageLimit = FAVORITE_SYNC_PAGE_LIMITS[index]
                    scope.launch {
                        container.implicitDataStore.put(
                            FAVORITES_SYNC_PAGE_LIMIT_KEY,
                            JsonPrimitive(syncPageLimit),
                        )
                    }
                },
            )
        }
    }

    if (showRenameFolder && !isAllFolder) {
        val normalizedName = renameFolderName.text.toString().trim()
        val folderNameExists =
            normalizedName == ALL_FAVORITES_FOLDER ||
                folders.any { folder -> folder.name == normalizedName && folder.name != folderName }
        AppDialog(
            show = true,
            title = stringResource(Res.string.rename),
            onDismissRequest = { if (!renamingFolder) showRenameFolder = false },
            dismissText = stringResource(Res.string.cancel),
            confirmText = stringResource(Res.string.confirm),
            confirmEnabled =
                !renamingFolder &&
                    normalizedName.isNotBlank() &&
                    normalizedName != folderName &&
                    !folderNameExists,
            onConfirm = {
                renamingFolder = true
                scope.launch {
                    val renameResult =
                        runCatching {
                            container.database.favorites.renameFolderWithSettings(
                                container.settingsStore,
                                folderName,
                                normalizedName,
                            )
                        }
                    if (renameResult.isFailure) {
                        val throwable = renameResult.exceptionOrNull() ?: return@launch
                        if (throwable is CancellationException) throw throwable
                        AppLogger.warning("FavoriteFolder", "Could not rename favorite folder", throwable)
                        val rollbackFailed = (throwable as? FavoriteFolderRenameException)?.rollbackFailed == true
                        feedback.show(
                            getString(
                                if (rollbackFailed) {
                                    Res.string.follow_scope_rename_recovery_needed
                                } else {
                                    Res.string.unable_to_save_folder
                                },
                            ),
                        )
                        renamingFolder = false
                        if (rollbackFailed) {
                            showRenameFolder = false
                            onFolderRenamed(normalizedName)
                        }
                        return@launch
                    }
                    renamingFolder = false
                    showRenameFolder = false
                    feedback.show(
                        getString(Res.string.folder_renamed),
                    )
                    onFolderRenamed(normalizedName)
                }
            },
        ) {
            TextField(
                state = renameFolderName,
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(Res.string.new_name),
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            if (folderNameExists) {
                Text(
                    text = stringResource(Res.string.folder_already_exists),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    color = MiuixTheme.colorScheme.error,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
        }
    }

    if (pendingDeleteFolder && !isAllFolder) {
        AppConfirmDialog(
            show = true,
            title = stringResource(Res.string.delete_folder_28807e),
            message = stringResource(Res.string.delete_folder_f, folderName),
            destructive = true,
            onDismissRequest = { if (!deletingFolder) pendingDeleteFolder = false },
            onConfirm = {
                pendingDeleteFolder = false
                deletingFolder = true
                scope.launch {
                    val deleteResult = runCatching { container.database.favorites.deleteFolder(folderName) }
                    if (deleteResult.isFailure) {
                        val throwable = deleteResult.exceptionOrNull() ?: return@launch
                        if (throwable is CancellationException) throw throwable
                        AppLogger.warning("FavoriteFolder", "Could not delete favorite folder", throwable)
                        feedback.show(
                            throwable.message ?: getString(Res.string.unable_to_save_folder),
                        )
                        deletingFolder = false
                        return@launch
                    }
                    if (settings.quickFavorite == folderName) {
                        runCatching {
                            container.settingsStore.update { current -> current.copy(quickFavorite = null) }
                        }.onFailure { throwable ->
                            if (throwable is CancellationException) throw throwable
                            AppLogger.warning(
                                "FavoriteFolder",
                                "Could not clear the default folder after deleting it",
                                throwable,
                            )
                        }
                    }
                    deletingFolder = false
                    onBack()
                }
            },
        )
    }

    val selectionMenuEntries =
        listOf(
            DropdownEntry(
                items =
                    buildList {
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.SelectAll.vector,
                                text = stringResource(Res.string.select_all),
                                onClick = {
                                    selectedKeys =
                                        displayedItems
                                            .map { it.comicId to it.sourceKey }
                                            .toSet()
                                },
                            ),
                        )
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.SelectAll.vector,
                                text = stringResource(Res.string.invert_selection),
                                onClick = {
                                    val visible =
                                        displayedItems
                                            .map { it.comicId to it.sourceKey }
                                            .toSet()
                                    selectedKeys = (selectedKeys - visible) + (visible - selectedKeys)
                                },
                            ),
                        )
                    },
            ),
            DropdownEntry(
                items =
                    buildList {
                        if (selectedItems.isNotEmpty()) {
                            if (targetFolders.isNotEmpty()) {
                                add(
                                    appMenuItem(
                                        icon = MiuixIcons.Symbol.MoveFile.vector,
                                        text = stringResource(Res.string.move_to_folder),
                                        onClick = {
                                            pendingTransfer = true
                                        },
                                    ),
                                )
                                add(
                                    appMenuItem(
                                        icon = MiuixIcons.Symbol.Copy.vector,
                                        text = stringResource(Res.string.copy_to_folder),
                                        onClick = {
                                            pendingTransfer = false
                                        },
                                    ),
                                )
                            }
                            if (!isAllFolder) {
                                add(
                                    appMenuItem(
                                        destructive = true,
                                        icon = MiuixIcons.Symbol.Delete.vector,
                                        text = stringResource(Res.string.delete_comic),
                                        onClick = {
                                            pendingUnfavoriteAll = false
                                        },
                                    ),
                                )
                            }
                            add(
                                appMenuItem(
                                    destructive = true,
                                    icon = MiuixIcons.Symbol.Remove2.vector,
                                    text = stringResource(Res.string.unfavorite),
                                    onClick = {
                                        pendingUnfavoriteAll = true
                                    },
                                ),
                            )
                            add(
                                appMenuItem(
                                    icon = MiuixIcons.Symbol.Download.vector,
                                    text = stringResource(Res.string.download),
                                    onClick = {
                                        downloadSelected()
                                    },
                                ),
                            )
                            add(
                                appMenuItem(
                                    icon = MiuixIcons.Symbol.Refresh.vector,
                                    text = stringResource(Res.string.refresh_info),
                                    onClick = {
                                        scope.launch { refresh(selectedItems) }
                                    },
                                ),
                            )
                            if (selectedItems.size == 1) {
                                val selected = selectedItems.single()
                                add(
                                    appMenuItem(
                                        icon = MiuixIcons.Symbol.Copy.vector,
                                        text = stringResource(Res.string.copy_title),
                                        onClick = {
                                            scope.launch {
                                                container.platformServices.writeClipboardText(selected.title)
                                                feedback.show(getString(Res.string.copied))
                                            }
                                        },
                                    ),
                                )
                                add(
                                    appMenuItem(
                                        icon = MiuixIcons.Symbol.Play.vector,
                                        text = stringResource(Res.string.read),
                                        onClick = {
                                            scope.launch { read(selected) }
                                        },
                                    ),
                                )
                                add(
                                    appMenuItem(
                                        icon = MiuixIcons.Symbol.Info.vector,
                                        text = stringResource(Res.string.jump_to_detail),
                                        onClick = {
                                            navigate(AppRoute.Details(selected.toComic()))
                                        },
                                    ),
                                )
                            }
                        }
                    },
            ),
        )

    val operationFailedMessage = localizedString("Operation failed")

    fun launchFolderAction(
        logMessage: String,
        action: suspend () -> Unit,
    ) {
        scope.launch {
            runCatching { action() }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    AppLogger.warning("FavoriteFolder", logMessage, throwable)
                    feedback.show(
                        throwable.message ?: operationFailedMessage,
                    )
                }
        }
    }

    val folderActionEntries =
        if (reordering && !isAllFolder) {
            listOf(
                DropdownEntry(
                    items =
                        listOf(
                            appMenuItem(
                                text = localizedString("Done"),
                                onClick = { reordering = false },
                                icon = MiuixIcons.Symbol.Ok.vector,
                            ),
                            appMenuItem(
                                text = stringResource(Res.string.reverse),
                                enabled = baseItems.size > 1,
                                onClick = {
                                    launchFolderAction("Could not reverse favorite order") {
                                        container.database.favorites.reorder(
                                            folderName,
                                            baseItems.sortedBy(FavoriteItem::displayOrder).reversed(),
                                        )
                                    }
                                },
                                icon = MiuixIcons.Symbol.Update.vector,
                            ),
                        ),
                ),
            )
        } else {
            buildList {
                add(
                    DropdownEntry(
                        items =
                            listOf(
                                appMenuItem(
                                    text = stringResource(Res.string.update_comics_info),
                                    summary = if (refreshing) stringResource(Res.string.refreshing) else null,
                                    enabled = !refreshing && baseItems.isNotEmpty(),
                                    onClick = {
                                        launchFolderAction("Could not update favorite comic information") {
                                            refresh(baseItems)
                                        }
                                    },
                                    icon = MiuixIcons.Symbol.Update.vector,
                                ),
                                appMenuItem(
                                    text = stringResource(Res.string.comic_display),
                                    summary = localizedString(if (displayMode == "detailed") "Detailed" else "Brief"),
                                    onClick = {
                                        launchFolderAction("Could not change favorite display mode") {
                                            container.settingsStore.update { current ->
                                                current.toggleFavoriteFolderDisplayMode(folderName)
                                            }
                                        }
                                    },
                                    icon =
                                        if (displayMode == "detailed") {
                                            MiuixIcons.Symbol.GridView.vector
                                        } else {
                                            MiuixIcons.Symbol.ListView.vector
                                        },
                                ),
                                appMenuItem(
                                    text = stringResource(Res.string.multi_select),
                                    enabled = displayedItems.isNotEmpty(),
                                    onClick = { selecting = true },
                                    icon = MiuixIcons.Symbol.SelectAll.vector,
                                ),
                            ),
                    ),
                )
                if (!isAllFolder) {
                    add(
                        DropdownEntry(
                            items =
                                buildList {
                                    add(
                                        appMenuItem(
                                            text = stringResource(Res.string.rename),
                                            onClick = {
                                                renameFolderName.setTextAndPlaceCursorAtEnd(folderName)
                                                showRenameFolder = true
                                            },
                                            icon = MiuixIcons.Symbol.Edit.vector,
                                        ),
                                    )
                                    add(
                                        appMenuItem(
                                            text = stringResource(Res.string.set_as_default),
                                            enabled = settings.quickFavorite != folderName,
                                            selected = settings.quickFavorite == folderName,
                                            onClick = {
                                                launchFolderAction("Could not update the default favorite folder") {
                                                    container.settingsStore.update { current ->
                                                        current.copy(quickFavorite = folderName)
                                                    }
                                                }
                                            },
                                            icon = MiuixIcons.Symbol.Favorites.vector,
                                        ),
                                    )
                                    add(
                                        appMenuItem(
                                            text = localizedString("Reorder"),
                                            enabled = baseItems.size > 1,
                                            onClick = { reordering = true },
                                            icon = MiuixIcons.Symbol.Sort1.vector,
                                        ),
                                    )
                                    add(
                                        appMenuItem(
                                            text = stringResource(Res.string.export),
                                            enabled = baseItems.isNotEmpty(),
                                            onClick = {
                                                launchFolderAction("Could not export favorite folder") {
                                                    feedback.show(
                                                        exportFavoriteFolder(container, folderName),
                                                    )
                                                }
                                            },
                                            icon = MiuixIcons.Symbol.Share.vector,
                                        ),
                                    )
                                    add(
                                        appMenuItem(
                                            destructive = true,
                                            text = stringResource(Res.string.delete_folder_28807e),
                                            enabled = !deletingFolder,
                                            onClick = { pendingDeleteFolder = true },
                                            icon = MiuixIcons.Symbol.Delete.vector,
                                        ),
                                    )
                                },
                        ),
                    )
                }
                add(
                    DropdownEntry(
                        items =
                            listOf(
                                appMenuItem(
                                    text = stringResource(Res.string.manage_favorite_folders),
                                    onClick = { navigate(AppRoute.FavoriteFolders) },
                                    icon = MiuixIcons.Symbol.Folder.vector,
                                ),
                            ),
                    ),
                )
            }
        }

    AppDialog(
        show = pendingTransfer != null && targetFolders.isNotEmpty(),
        title = stringResource(if (pendingTransfer == true) Res.string.move_to_folder else Res.string.copy_to_folder),
        onDismissRequest = { pendingTransfer = null },
        dismissText = stringResource(Res.string.cancel),
        confirmText = stringResource(Res.string.confirm),
        confirmEnabled = targetFolder in targetFolders && selectedItems.isNotEmpty(),
        onConfirm = {
            pendingTransfer?.let(::transferSelected)
            pendingTransfer = null
        },
    ) {
        AppDropdownPreference(
            title = stringResource(Res.string.target_folder),
            items = targetFolders,
            selectedIndex = targetFolders.indexOf(targetFolder).coerceAtLeast(0),
            onSelectedIndexChange = { index -> targetFolder = targetFolders.getOrNull(index) },
        )
    }

    val filterActive = readFilter != FAVORITE_READ_FILTERS.first() || sortType != FAVORITE_SORTS.first()
    val pageActions: @Composable RowScope.() -> Unit = {
        if (selecting) {
            AppTopBarActions(
                actions =
                    listOf(
                        appMenuItem(
                            text = stringResource(Res.string.select_all),
                            icon = MiuixIcons.Symbol.SelectAll.vector,
                            onClick = { selectedKeys = displayedItems.map { it.comicId to it.sourceKey }.toSet() },
                        ),
                    ),
                menuEntries = selectionMenuEntries,
            )
        } else if (reordering) {
            AppTopBarActions(actions = folderActionEntries.flatMap { it.items })
        } else {
            val filterAction =
                appMenuItem(
                    text = stringResource(Res.string.filter),
                    icon = MiuixIcons.Symbol.Filter.vector,
                    selected = filterActive,
                    onClick = {},
                ).copy(children = filterMenuEntries.flatMap { it.items })
            AppTopBarActions(
                actions = listOf(filterAction),
                menuEntries =
                    buildList {
                        if (linkedFolder != null) {
                            add(
                                DropdownEntry(
                                    items =
                                        listOf(
                                            appMenuItem(
                                                text = stringResource(Res.string.sync),
                                                icon = MiuixIcons.Symbol.Refresh.vector,
                                                enabled = !syncing,
                                                onClick = { showSyncOptions = true },
                                            ),
                                        ),
                                ),
                            )
                        }
                        addAll(folderActionEntries)
                    },
            )
        }
    }
    val pageContent: @Composable (PaddingValues) -> Unit = { padding ->
        val pageListContentPadding =
            PaddingValues(
                start = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                end = 16.dp,
                bottom =
                    (padding.calculateBottomPadding() - LocalRootNavigationBottomPadding.current)
                        .coerceAtLeast(0.dp) + 16.dp,
            )
        Column(
            modifier =
                (if (embedded) modifier else Modifier)
                    .fillMaxSize(),
        ) {
            val summary =
                if (selecting) {
                    stringResource(Res.string.selected_c_comics, selectedKeys.size)
                } else {
                    buildString {
                        append(stringResource(Res.string.count_comics, displayedItems.size))
                        if (filterActive) {
                            append(" · ")
                            append(localizedString(readFilter))
                            append(" · ")
                            append(localizedString(sortType))
                        }
                        if (refreshing) {
                            append(" · ")
                            append(stringResource(Res.string.refreshing))
                        }
                    }
                }
            if (reordering && !isAllFolder) {
                LazyColumn(
                    state = reorderListState,
                    modifier = Modifier.weight(1F),
                    contentPadding = pageListContentPadding.withRootNavigationBottomPadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        Text(
                            text = summary,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    items(
                        baseItems.sortedBy(FavoriteItem::displayOrder),
                        key = { item ->
                            "${item.sourceKey}:${item.comicId}"
                        },
                    ) { item ->
                        val ordered = baseItems.sortedBy(FavoriteItem::displayOrder)
                        val index =
                            ordered.indexOfFirst { value ->
                                value.comicId == item.comicId &&
                                    value.sourceKey == item.sourceKey
                            }
                        Card(modifier = Modifier.fillMaxWidth()) {
                            BasicComponent(
                                title = item.title,
                                summary = item.author.orEmpty(),
                                endActions = {
                                    IconButton(
                                        enabled = index > 0,
                                        onClick = {
                                            val changed = ordered.toMutableList()
                                            changed.add(index - 1, changed.removeAt(index))
                                            container.database.favorites.reorder(folderName, changed)
                                        },
                                    ) {
                                        AppMoveIcon(up = true, contentDescription = stringResource(Res.string.up))
                                    }
                                    IconButton(
                                        enabled = index in 0 until ordered.lastIndex,
                                        onClick = {
                                            val changed = ordered.toMutableList()
                                            changed.add(index + 1, changed.removeAt(index))
                                            container.database.favorites.reorder(folderName, changed)
                                        },
                                    ) {
                                        AppMoveIcon(up = false, contentDescription = stringResource(Res.string.down))
                                    }
                                },
                            )
                        }
                    }
                }
            } else {
                ComicGrid(
                    comics = displayedComics,
                    onOpenComic = { comic -> navigate(AppRoute.Details(comic)) },
                    modifier = Modifier.weight(1F),
                    contentPadding = pageListContentPadding,
                    selectedKeys = selectedKeys,
                    state = gridState,
                    showFavoriteBadge = false,
                    displayMode = displayMode,
                    emptyTitle =
                        if (baseItems.isEmpty()) {
                            stringResource(Res.string.no_items)
                        } else {
                            stringResource(Res.string.no_results)
                        },
                    header = {
                        Column {
                            if (!selecting) {
                                AppSearchField(
                                    query = query,
                                    onQueryChange = { query = it },
                                    onSearch = {
                                        focusManager.clearFocus()
                                        searchExpanded = false
                                    },
                                    expanded = searchExpanded,
                                    onExpandedChange = { searchExpanded = it },
                                    label = stringResource(Res.string.search),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Text(
                                text = summary,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                style = MiuixTheme.textStyles.footnote1,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    onComicLongClick = { comic ->
                        selecting = true
                        selectedKeys += comic.id to comic.sourceKey
                    },
                    onComicClick = { comic ->
                        val item = itemByKey[comic.id to comic.sourceKey]
                        if (selecting) {
                            val key = comic.id to comic.sourceKey
                            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                        } else if (settings.onClickFavorite == "read" && item != null) {
                            scope.launch { read(item) }
                        } else {
                            navigate(AppRoute.Details(comic))
                        }
                    },
                )
            }
        }
    }
    val contentTitle =
        when {
            selecting -> stringResource(Res.string.selected_c_comics, selectedKeys.size)
            isAllFolder -> stringResource(Res.string.all)
            else -> folderName
        }
    val largeRootTitle = rootTitle?.takeUnless { selecting || reordering }
    if (embedded) {
        pageContent(PaddingValues())
    } else {
        PageScaffold(
            isContentScrolled =
                if (reordering &&
                    !isAllFolder
                ) {
                    reorderListState.canScrollBackward
                } else {
                    gridState.canScrollBackward
                },
            modifier = modifier,
            title = largeRootTitle ?: contentTitle,
            largeTopBar = largeRootTitle != null,
            onBack = {
                when {
                    selecting -> {
                        selecting = false
                        selectedKeys = emptySet()
                    }

                    reordering -> {
                        reordering = false
                    }

                    else -> {
                        onBack()
                    }
                }
            },
            navigation = if (selecting || reordering) TopBarNavigation.Close else navigation,
            actions = pageActions,
            bottomContent = { if (!selecting && !reordering) locationBar() },
            content = pageContent,
        )
    }
}

@Composable
fun FavoriteFoldersPage(
    container: AppContainer,
    onBack: () -> Unit,
    openFolder: (String) -> Unit,
) {
    val folders by container.database.favorites.folders
        .collectAsState(emptyList())
    val settings by container.settingsStore.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val orderedFolders = remember { folders.toMutableStateList() }
    val latestFolders by rememberUpdatedState(folders)
    val name = remember { TextFieldState() }
    var editingName by remember { mutableStateOf<String?>(null) }
    var showFolderEditor by remember { mutableStateOf(false) }
    var savingFolder by remember { mutableStateOf(false) }
    var actionFolderName by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var draggingFolderName by remember { mutableStateOf<String?>(null) }
    var draggedOffset by remember { mutableFloatStateOf(0F) }

    fun resetFolderEditor() {
        showFolderEditor = false
        editingName = null
        name.clearText()
    }

    fun saveFolder() {
        val normalized = name.text.toString().trim()
        val oldName = editingName
        if (
            savingFolder || normalized.isBlank() ||
            normalized == ALL_FAVORITES_FOLDER ||
            folders.any { folder -> folder.name == normalized && folder.name != oldName }
        ) {
            return
        }
        savingFolder = true
        scope.launch {
            try {
                if (oldName == null) {
                    container.database.favorites.createFolder(normalized)
                } else {
                    container.database.favorites.renameFolderWithSettings(container.settingsStore, oldName, normalized)
                }
                resetFolderEditor()
                feedback.show(
                    getString(if (oldName == null) Res.string.folder_created else Res.string.folder_renamed),
                )
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                AppLogger.warning("FavoriteFolders", "Could not save favorite folder", throwable)
                val rollbackFailed = (throwable as? FavoriteFolderRenameException)?.rollbackFailed == true
                if (rollbackFailed) resetFolderEditor()
                feedback.show(
                    getString(
                        if (rollbackFailed) {
                            Res.string.follow_scope_rename_recovery_needed
                        } else {
                            Res.string.unable_to_save_folder
                        },
                    ),
                )
            } finally {
                savingFolder = false
            }
        }
    }

    fun finishDrag() {
        val changed = orderedFolders.toList()
        val source = latestFolders
        draggingFolderName = null
        draggedOffset = 0F
        val changedNames = changed.map(FavoriteFolder::name)
        val sourceNames = source.map(FavoriteFolder::name)
        if (changedNames == sourceNames) {
            orderedFolders.replaceWith(source)
            return
        }
        if (changedNames.toSet() != sourceNames.toSet()) {
            orderedFolders.replaceWith(source)
            return
        }
        runCatching {
            container.database.favorites.reorderFolders(changed)
        }.onFailure { throwable ->
            orderedFolders.replaceWith(source)
            AppLogger.warning("FavoriteFolders", "Could not reorder favorite folders", throwable)
            scope.launch {
                feedback.show(
                    throwable.message ?: getString(Res.string.unable_to_save_folder),
                )
            }
        }
    }

    fun moveDraggedFolderIfNeeded() {
        val currentName = draggingFolderName ?: return
        val fromIndex = orderedFolders.indexOfFirst { folder -> folder.name == currentName }
        if (fromIndex < 0) return
        val layoutInfo = listState.layoutInfo
        val draggedInfo =
            layoutInfo.visibleItemsInfo.firstOrNull { item ->
                item.key == favoriteFolderItemKey(currentName)
            } ?: return
        val draggedCenter = draggedInfo.offset + draggedInfo.size / 2F + draggedOffset
        val target =
            layoutInfo.visibleItemsInfo
                .mapNotNull { item ->
                    val index =
                        orderedFolders.indexOfFirst { folder ->
                            item.key == favoriteFolderItemKey(folder.name)
                        }
                    if (index < 0 || index == fromIndex) return@mapNotNull null
                    val center = item.offset + item.size / 2F
                    if (
                        (index > fromIndex && draggedCenter > center) ||
                        (index < fromIndex && draggedCenter < center)
                    ) {
                        Triple(item, index, abs(draggedCenter - center))
                    } else {
                        null
                    }
                }.minByOrNull { candidate -> candidate.third }
                ?: return
        val targetInfo = target.first
        val targetIndex = target.second
        val newItemOffset =
            if (targetIndex > fromIndex) {
                targetInfo.offset + targetInfo.size - draggedInfo.size
            } else {
                targetInfo.offset
            }
        orderedFolders.add(targetIndex, orderedFolders.removeAt(fromIndex))
        draggedOffset += draggedInfo.offset - newItemOffset
    }

    LaunchedEffect(folders) {
        if (draggingFolderName == null) orderedFolders.replaceWith(folders)
    }
    AppBackHandler(enabled = draggingFolderName != null) {
        draggingFolderName = null
        draggedOffset = 0F
        orderedFolders.replaceWith(latestFolders)
    }

    val autoScrollEdge = with(density) { 72.dp.toPx() }
    val maxAutoScrollStep = with(density) { 24.dp.toPx() }
    LaunchedEffect(draggingFolderName) {
        while (draggingFolderName != null) {
            withFrameNanos {}
            val currentName = draggingFolderName ?: break
            val layoutInfo = listState.layoutInfo
            val draggedInfo =
                layoutInfo.visibleItemsInfo.firstOrNull { item ->
                    item.key == favoriteFolderItemKey(currentName)
                } ?: continue
            val draggedCenter = draggedInfo.offset + draggedInfo.size / 2F + draggedOffset
            val startEdge = layoutInfo.viewportStartOffset + autoScrollEdge
            val endEdge = layoutInfo.viewportEndOffset - autoScrollEdge
            val scrollDistance =
                when {
                    draggedCenter < startEdge -> {
                        (draggedCenter - startEdge).coerceAtLeast(-maxAutoScrollStep)
                    }

                    draggedCenter > endEdge -> {
                        (draggedCenter - endEdge).coerceAtMost(maxAutoScrollStep)
                    }

                    else -> {
                        0F
                    }
                }
            if (scrollDistance != 0F) {
                val consumed = listState.scrollBy(scrollDistance)
                if (consumed != 0F) {
                    draggedOffset += consumed
                    moveDraggedFolderIfNeeded()
                }
            }
        }
    }

    val normalizedName = name.text.toString().trim()
    val folderNameExists =
        normalizedName == ALL_FAVORITES_FOLDER ||
            folders.any { folder -> folder.name == normalizedName && folder.name != editingName }
    val canSaveFolder =
        normalizedName.isNotBlank() &&
            !folderNameExists &&
            (editingName == null || normalizedName != editingName)

    AppDialog(
        show = showFolderEditor,
        title = stringResource(if (editingName == null) Res.string.create_folder else Res.string.rename),
        onDismissRequest = { if (!savingFolder) resetFolderEditor() },
        dismissText = stringResource(Res.string.cancel),
        dismissEnabled = !savingFolder,
        confirmText = stringResource(if (editingName == null) Res.string.create_folder else Res.string.rename),
        confirmEnabled = canSaveFolder && !savingFolder,
        onConfirm = ::saveFolder,
    ) {
        TextField(
            state = name,
            enabled = !savingFolder,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(if (editingName == null) Res.string.new_folder_name else Res.string.new_name),
            lineLimits = TextFieldLineLimits.SingleLine,
        )
        if (folderNameExists) {
            Text(
                text = stringResource(Res.string.folder_already_exists),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                color = MiuixTheme.colorScheme.error,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
    }

    val folderMenuEntries: @Composable (FavoriteFolder) -> List<DropdownEntry> = { folder ->
        listOf(
            DropdownEntry(
                items =
                    buildList {
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.Edit.vector,
                                text = stringResource(Res.string.rename),
                                onClick = {
                                    actionFolderName = null
                                    editingName = folder.name
                                    name.setTextAndPlaceCursorAtEnd(folder.name)
                                    showFolderEditor = true
                                },
                            ),
                        )
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.Favorites.vector,
                                text = stringResource(Res.string.set_as_default),
                                summary =
                                    if (settings.quickFavorite == folder.name) {
                                        stringResource(Res.string.default)
                                    } else {
                                        null
                                    },
                                enabled = settings.quickFavorite != folder.name,
                                selected = settings.quickFavorite == folder.name,
                                onClick = {
                                    actionFolderName = null
                                    scope.launch {
                                        runCatching {
                                            container.settingsStore.update { current ->
                                                current.copy(quickFavorite = folder.name)
                                            }
                                        }.onFailure { throwable ->
                                            AppLogger.warning(
                                                "FavoriteFolders",
                                                "Could not update the default favorite folder",
                                                throwable,
                                            )
                                            feedback.show(
                                                throwable.message ?: getString(Res.string.unable_to_save_folder),
                                            )
                                        }
                                    }
                                },
                            ),
                        )
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.Share.vector,
                                text = stringResource(Res.string.export),
                                onClick = {
                                    actionFolderName = null
                                    scope.launch {
                                        feedback.show(
                                            exportFavoriteFolder(container, folder.name),
                                        )
                                    }
                                },
                            ),
                        )
                    },
            ),
            DropdownEntry(
                items =
                    buildList {
                        add(
                            appMenuItem(
                                destructive = true,
                                icon = MiuixIcons.Symbol.Delete.vector,
                                text = stringResource(Res.string.delete),
                                onClick = {
                                    actionFolderName = null
                                    pendingDelete = folder.name
                                },
                            ),
                        )
                    },
            ),
        )
    }

    pendingDelete?.let { folderName ->
        AppConfirmDialog(
            show = true,
            title = stringResource(Res.string.delete_folder_28807e),
            message = stringResource(Res.string.delete_folder_f, folderName),
            destructive = true,
            onDismissRequest = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                runCatching {
                    container.database.favorites.deleteFolder(folderName)
                }.onSuccess {
                    if (settings.quickFavorite == folderName) {
                        scope.launch {
                            container.settingsStore.update { current ->
                                current.copy(quickFavorite = null)
                            }
                        }
                    }
                }.onFailure { throwable ->
                    AppLogger.warning("FavoriteFolders", "Could not delete favorite folder", throwable)
                    scope.launch {
                        feedback.show(
                            throwable.message ?: getString(Res.string.unable_to_save_folder),
                        )
                    }
                }
            },
        )
    }
    PageScaffold(
        isContentScrolled = listState.canScrollBackward,
        title = stringResource(Res.string.manage_favorite_folders),
        onBack = onBack,
        actions = {
            IconButton(
                onClick = {
                    scope.launch {
                        val file = container.platformServices.pickFiles(listOf(FAVORITE_FOLDER_FILTER)).firstOrNull()
                        if (file != null) {
                            try {
                                feedback.show(
                                    importFavoriteFolder(container, file),
                                )
                            } finally {
                                container.platformServices.releasePickedFile(file)
                            }
                        }
                    }
                },
            ) {
                Icon(
                    MiuixIcons.Symbol.Import.vector,
                    contentDescription = stringResource(Res.string.import),
                )
            }
            IconButton(
                onClick = {
                    editingName = null
                    name.clearText()
                    showFolderEditor = true
                },
            ) {
                Icon(
                    MiuixIcons.Symbol.Add.vector,
                    contentDescription = stringResource(Res.string.create_folder),
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 16.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "favorite-folders-all") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = stringResource(Res.string.all),
                        summary = stringResource(Res.string.all_local_favorites),
                        startAction = {
                            Icon(
                                MiuixIcons.Symbol.Favorites.vector,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                            )
                        },
                        onClick = { openFolder(ALL_FAVORITES_FOLDER) },
                    )
                }
            }
            item(key = "favorite-folders-title") {
                Column {
                    SectionTitle(stringResource(Res.string.folders))
                    if (orderedFolders.size > 1) {
                        Text(
                            text = stringResource(Res.string.long_press_and_drag_to_reorder),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            style = MiuixTheme.textStyles.footnote1,
                        )
                    }
                }
            }
            if (orderedFolders.isEmpty()) {
                item(key = "favorite-folders-empty") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        BasicComponent(title = stringResource(Res.string.no_favorite_folders))
                    }
                }
            }
            items(
                items = orderedFolders,
                key = { folder -> favoriteFolderItemKey(folder.name) },
            ) { folder ->
                val isDragging = draggingFolderName == folder.name
                Card(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .then(if (isDragging) Modifier else Modifier.animateItem())
                            .zIndex(if (isDragging) 1F else 0F)
                            .then(
                                if (isDragging) {
                                    Modifier
                                        .graphicsLayer { translationY = draggedOffset }
                                        .shadow(8.dp, RoundedCornerShape(16.dp), clip = false)
                                } else {
                                    Modifier
                                },
                            ).pointerInput(folder.name) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingFolderName = folder.name
                                        draggedOffset = 0F
                                    },
                                    onDragCancel = ::finishDrag,
                                    onDragEnd = ::finishDrag,
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        draggedOffset += dragAmount.y
                                        moveDraggedFolderIfNeeded()
                                    },
                                )
                            },
                ) {
                    BasicComponent(
                        title = folder.name,
                        summary = favoriteFolderSummary(folder, settings.quickFavorite == folder.name),
                        startAction = {
                            Icon(
                                MiuixIcons.Symbol.Folder.vector,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                            )
                        },
                        endActions = {
                            Box {
                                IconButton(onClick = { actionFolderName = folder.name }) {
                                    Icon(
                                        MiuixIcons.Symbol.More.vector,
                                        contentDescription = stringResource(Res.string.more_4bab2d),
                                    )
                                }
                                AppMenuPopup(
                                    entries = folderMenuEntries(folder),
                                    show = actionFolderName == folder.name,
                                    onDismiss = { actionFolderName = null },
                                    collapseOnSelection = true,
                                )
                            }
                        },
                        onClick = { openFolder(folder.name) },
                    )
                }
            }
        }
    }
}

@Composable
private fun favoriteFolderSummary(
    folder: FavoriteFolder,
    isDefault: Boolean,
): String =
    buildString {
        append(stringResource(Res.string.count_comics, folder.itemCount))
        if (isDefault) {
            append(" · ").append(stringResource(Res.string.default))
        }
        if (folder.sourceKey != null) {
            append(" · ").append(stringResource(Res.string.linked))
        }
    }

private fun favoriteFolderItemKey(name: String): String = "favorite-folder:$name"

private fun <T> SnapshotStateList<T>.replaceWith(values: List<T>) {
    if (toList() == values) return
    clear()
    addAll(values)
}

internal suspend fun syncLinkedFavoriteFolder(
    container: AppContainer,
    folder: FavoriteFolder,
    requestLimit: Int =
        (container.implicitDataStore.data.value[FAVORITES_SYNC_PAGE_LIMIT_KEY] as? JsonPrimitive)
            ?.contentOrNull
            ?.toIntOrNull()
            .normalizedFavoriteSyncPageLimit(),
): FavoriteSyncResult {
    val sourceKey =
        folder.sourceKey
            ?: return FavoriteSyncResult(error = getString(Res.string.folder_is_not_linked))
    val sourceFolder = folder.sourceFolder.orEmpty().ifBlank { null }
    var page = 1
    var next: String? = null
    var requests = 0
    var received = 0
    var imported = 0
    val paginationRequestGuard = PaginationRequestGuard()
    val seenComicKeys = mutableSetOf<ComicKey>()
    while (requests < requestLimit) {
        if (!paginationRequestGuard.tryAcquire(page, next)) break
        val previousNext = next
        val response =
            container.sourceService.networkFavorites(
                sourceKey = sourceKey,
                folderId = sourceFolder,
                page = page,
                next = next,
            )
        val result =
            when (response) {
                is AppResult.Success -> response.value
                is AppResult.Failure -> return FavoriteSyncResult(imported, requests, received, response.message)
            }
        requests++
        received += result.comics.size
        val pageComicKeys = result.comics.map(Comic::key)
        val hasNovelContent = pageComicKeys.any { key -> key !in seenComicKeys }
        seenComicKeys += pageComicKeys
        if (!hasNovelContent) break
        result.comics.forEach { comic ->
            val exists =
                container.database.favorites
                    .allNow(folder.name)
                    .any { item -> item.comicId == comic.id && item.sourceKey == comic.sourceKey }
            if (!exists) {
                container.database.favorites.addAt(
                    FavoriteItem(
                        folderName = folder.name,
                        comicId = comic.id,
                        sourceKey = comic.sourceKey,
                        title = comic.title,
                        cover = comic.cover,
                        subtitle = comic.subtitle,
                        author = comic.subtitle,
                        tags = comic.tags,
                        createdAt = Clock.System.now().toEpochMilliseconds(),
                        displayOrder = Clock.System.now().toEpochMilliseconds(),
                    ),
                    container.settingsStore.settings.value.newFavoriteAddTo,
                )
                imported++
            }
        }
        if (result.comics.isEmpty()) break
        next = result.next
        if (next != null && next == previousNext) break
        if (next == null) {
            val maxPage = result.maxPage
            if (maxPage == null || page >= maxPage) break
            page++
        }
    }
    return FavoriteSyncResult(imported, requests, received)
}

internal suspend fun importNetworkFavoriteFolder(
    container: AppContainer,
    sourceKey: String,
    sourceFolder: String?,
    requestedName: String,
    requestLimit: Int,
): FavoriteSyncResult {
    val folders = container.database.favorites.allFoldersNow()
    val existing = folders.firstOrNull { folder -> folder.name == requestedName }
    val folder =
        when {
            existing == null -> {
                container.database.favorites.createFolder(
                    name = requestedName,
                    sourceKey = sourceKey,
                    sourceFolder = sourceFolder.orEmpty(),
                )
                container.database.favorites
                    .allFoldersNow()
                    .first { it.name == requestedName }
            }

            existing.sourceKey == sourceKey && existing.sourceFolder.orEmpty() == sourceFolder.orEmpty() -> {
                existing
            }

            else -> {
                return FavoriteSyncResult(error = getString(Res.string.folder_already_exists))
            }
        }
    container.implicitDataStore.put(
        FAVORITES_SYNC_PAGE_LIMIT_KEY,
        JsonPrimitive(requestLimit),
    )
    return syncLinkedFavoriteFolder(container, folder, requestLimit)
}

private suspend fun exportFavoriteFolder(
    container: AppContainer,
    folderName: String,
): String {
    val items = container.database.favorites.allNow(folderName)
    val data =
        buildJsonObject {
            put(
                "info",
                JsonPrimitive("Generated by Venera"),
            )
            put(
                "name",
                JsonPrimitive(folderName),
            )
            put(
                "comics",
                buildJsonArray {
                    items.forEach { item ->
                        add(
                            buildJsonObject {
                                put("name", JsonPrimitive(item.title))
                                put("author", JsonPrimitive(item.author.orEmpty()))
                                put("type", JsonPrimitive(item.legacyType()))
                                put("tags", JsonArray(item.tags.map(::JsonPrimitive)))
                                put("id", JsonPrimitive(item.comicId))
                                put("coverPath", JsonPrimitive(item.cover))
                                put("sourceKey", JsonPrimitive(item.sourceKey))
                                put("subtitle", JsonPrimitive(item.subtitle.orEmpty()))
                                put("createdAt", JsonPrimitive(item.createdAt))
                            },
                        )
                    }
                },
            )
        }
    val saved =
        container.platformServices.saveFile(
            suggestedName = "${folderName.safeFileName()}.json",
            bytes = data.toString().encodeToByteArray(),
            filter = FAVORITE_FOLDER_FILTER,
        )
    return if (saved == null) {
        getString(Res.string.cancelled)
    } else {
        getString(Res.string.saved_to_path, saved)
    }
}

private suspend fun importFavoriteFolder(
    container: AppContainer,
    file: PickedFile,
): String =
    runCatching {
        val root =
            AppJson.parseToJsonElement(container.fileSystem.read(file.path) { readUtf8() }) as? JsonObject
                ?: error(getString(Res.string.invalid_favorite_folder_file))
        val originalName = root.string("name").ifBlank { file.name.substringBeforeLast('.') }
        val existing =
            container.database.favorites
                .allFoldersNow()
                .map(FavoriteFolder::name)
                .toSet()
        val folderName =
            uniqueFolderName(
                originalName.ifBlank { getString(Res.string.imported_favorites) },
                existing,
            )
        val comics =
            root["comics"] as? JsonArray
                ?: error(getString(Res.string.invalid_favorite_folder_file))
        container.database.favorites.createFolder(folderName)
        var imported = 0
        comics.forEachIndexed { index, element ->
            val comic = element as? JsonObject ?: return@forEachIndexed
            val id = comic.string("id").ifBlank { comic.string("target") }
            val title = comic.string("name").ifBlank { comic.string("title") }
            if (id.isBlank() || title.isBlank()) return@forEachIndexed
            val sourceKey =
                comic.string("sourceKey").ifBlank {
                    resolveLegacyFavoriteSource(
                        comic.int("type") ?: 0,
                        container.sourceService.sources.value
                            .map { source -> source.key },
                    )
                }
            container.database.favorites.add(
                FavoriteItem(
                    folderName = folderName,
                    comicId = id,
                    sourceKey = sourceKey,
                    title = title,
                    cover = comic.string("coverPath").ifBlank { comic.string("cover") },
                    subtitle = comic.string("subtitle").ifBlank { comic.string("author") },
                    author = comic.string("author"),
                    tags = (comic["tags"] as? JsonArray).orEmpty().mapNotNull { value -> value.primitiveContent() },
                    createdAt = comic.long("createdAt") ?: Clock.System.now().toEpochMilliseconds(),
                    displayOrder = index.toLong(),
                ),
            )
            imported++
        }
        getString(Res.string.imported_count_comics_into_folder, imported, folderName)
    }.getOrElse { throwable ->
        throwable.message ?: getString(Res.string.unable_to_import_favorite_folder)
    }

private suspend fun FavoriteSyncResult.message(): String =
    if (error == null) {
        getString(Res.string.imported_a_comics_loaded_b_pages_received_c_comics, imported, requests, received)
    } else {
        getString(Res.string.sync_failed_error, error)
    }

private fun FavoriteItem.matchesFavoriteKeyword(keyword: String): Boolean =
    ChineseConverter.searchVariants(keyword).any { variant ->
        val caseSensitive = variant.any(Char::isUpperCase)

        fun String.matches(): Boolean = contains(variant, ignoreCase = !caseSensitive)
        title.matches() || subtitle.orEmpty().matches() || author.orEmpty().matches() ||
            tags.any { tag -> tag.matches() || tag.substringAfter(':').matches() } ||
            translatedTags.orEmpty().matches()
    }

private fun FavoriteItem.toComic(): Comic =
    Comic(
        id = comicId,
        sourceKey = sourceKey,
        title = title,
        cover = cover,
        subtitle = subtitle ?: author.orEmpty(),
        tags = tags,
    )

private fun FavoriteItem.legacyType(): Int =
    when {
        sourceKey == "local" -> 0
        sourceKey.startsWith("Unknown:") -> sourceKey.substringAfter(':').toIntOrNull() ?: dartStringHash(sourceKey)
        else -> dartStringHash(sourceKey)
    }

private fun resolveLegacyFavoriteSource(
    type: Int,
    sourceKeys: List<String>,
): String =
    when (type) {
        0 -> "local"
        1 -> "ehentai"
        2 -> "jm"
        3 -> "hitomi"
        4 -> "wnacg"
        6 -> "nhentai"
        else -> sourceKeys.firstOrNull { key -> dartStringHash(key) == type } ?: "Unknown:$type"
    }

private fun uniqueFolderName(
    requested: String,
    existing: Set<String>,
): String {
    val base = requested.trim().ifBlank { "favorites" }
    if (base !in existing && base != ALL_FAVORITES_FOLDER) return base
    var index = 0
    while ("$base($index)" in existing) index++
    return "$base($index)"
}

private fun JsonObject.string(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

private fun JsonElement.primitiveContent(): String? = (this as? JsonPrimitive)?.contentOrNull

private fun String.safeFileName(): String =
    replace(Regex("""[\\/:*?"<>|\p{Cc}]"""), "_").trim().take(96).ifBlank { "favorites" }

internal data class FavoriteSyncResult(
    val imported: Int = 0,
    val requests: Int = 0,
    val received: Int = 0,
    val error: String? = null,
)

internal const val ALL_FAVORITES_FOLDER = "^_^[%local_all%]^_^"
private const val FAVORITES_READ_FILTER_KEY = "local_favorites_read_filter"
private const val FAVORITES_SORT_KEY = "local_favorites_sort"
internal const val FAVORITES_SYNC_PAGE_LIMIT_KEY = "local_favorites_update_page_num"
internal val FAVORITE_SYNC_PAGE_LIMITS = listOf(1, 2, 3, 5, 10, 20, 50, 100, 200, Int.MAX_VALUE)

internal fun Int?.normalizedFavoriteSyncPageLimit(): Int =
    takeIf { value -> value in FAVORITE_SYNC_PAGE_LIMITS } ?: Int.MAX_VALUE

private val FAVORITE_READ_FILTERS = listOf("All", "UnCompleted", "Completed")
private val FAVORITE_SORTS = listOf("Default", "Name Asc", "Name Desc", "Time Newest", "Time Oldest", "Author")
private val FAVORITE_FOLDER_FILTER =
    FilePickerFilter(
        description = "Venera Favorite Folder",
        extensions = listOf("json"),
        mimeTypes = listOf("application/json"),
    )
