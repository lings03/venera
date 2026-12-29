package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.LogEntry
import com.lings.venera.core.LogLevel
import com.lings.venera.data.APP_SOURCE_URL
import com.lings.venera.data.missingPageCount
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.add_to_favorites
import com.lings.venera.generated.resources.added_count_comics_to_favorites
import com.lings.venera.generated.resources.all
import com.lings.venera.generated.resources.also_remove_files_on_disk
import com.lings.venera.generated.resources.archive_selected
import com.lings.venera.generated.resources.archive_to_webdav
import com.lings.venera.generated.resources.archived_count_comics
import com.lings.venera.generated.resources.are_you_sure_you_want_to_clear_your_history
import com.lings.venera.generated.resources.are_you_sure_you_want_to_clear_your_read_later_list
import com.lings.venera.generated.resources.are_you_sure_you_want_to_delete_the_selected_comics
import com.lings.venera.generated.resources.are_you_sure_you_want_to_delete_this_comic
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.cancelled
import com.lings.venera.generated.resources.chapter_ep
import com.lings.venera.generated.resources.chapter_order_title
import com.lings.venera.generated.resources.chapter_order_unavailable_history
import com.lings.venera.generated.resources.chapters
import com.lings.venera.generated.resources.clear
import com.lings.venera.generated.resources.clear_all_logs
import com.lings.venera.generated.resources.clear_finished
import com.lings.venera.generated.resources.clear_history
import com.lings.venera.generated.resources.clear_logs
import com.lings.venera.generated.resources.clear_unfavorited
import com.lings.venera.generated.resources.collection_add_to
import com.lings.venera.generated.resources.completed
import com.lings.venera.generated.resources.copied
import com.lings.venera.generated.resources.copy
import com.lings.venera.generated.resources.copy_to_app_local_path
import com.lings.venera.generated.resources.count_chapters
import com.lings.venera.generated.resources.count_errors
import com.lings.venera.generated.resources.count_pages
import com.lings.venera.generated.resources.date
import com.lings.venera.generated.resources.date_desc
import com.lings.venera.generated.resources.default
import com.lings.venera.generated.resources.delete
import com.lings.venera.generated.resources.delete_chapters
import com.lings.venera.generated.resources.delete_comic
import com.lings.venera.generated.resources.delete_count_selected_chapters
import com.lings.venera.generated.resources.delete_count_selected_items
import com.lings.venera.generated.resources.delete_selected
import com.lings.venera.generated.resources.deleted_count_comics
import com.lings.venera.generated.resources.deselect_all
import com.lings.venera.generated.resources.disable_length_limitation
import com.lings.venera.generated.resources.download_missing_pages
import com.lings.venera.generated.resources.download_speed
import com.lings.venera.generated.resources.downloading
import com.lings.venera.generated.resources.earlier
import com.lings.venera.generated.resources.export
import com.lings.venera.generated.resources.export_cancelled
import com.lings.venera.generated.resources.exported_to_path
import com.lings.venera.generated.resources.exporting
import com.lings.venera.generated.resources.help_92005e
import com.lings.venera.generated.resources.history
import com.lings.venera.generated.resources.import
import com.lings.venera.generated.resources.import_cbz_zip_7z_or_cb7_files_or_download_chapters_from_comic_details
import com.lings.venera.generated.resources.import_comics
import com.lings.venera.generated.resources.import_method
import com.lings.venera.generated.resources.import_migrated_comics
import com.lings.venera.generated.resources.imported_count_comics
import com.lings.venera.generated.resources.imported_imported_and_skipped_skipped
import com.lings.venera.generated.resources.importing
import com.lings.venera.generated.resources.invert_selection
import com.lings.venera.generated.resources.keep_an_independent_copy_in_the_configured_local_library
import com.lings.venera.generated.resources.local_comics
import com.lings.venera.generated.resources.logs
import com.lings.venera.generated.resources.migration_file_saved_path
import com.lings.venera.generated.resources.more_4bab2d
import com.lings.venera.generated.resources.move_to_first
import com.lings.venera.generated.resources.multi_select
import com.lings.venera.generated.resources.name_709a23
import com.lings.venera.generated.resources.no_download_tasks
import com.lings.venera.generated.resources.no_local_comics
import com.lings.venera.generated.resources.no_logs
import com.lings.venera.generated.resources.no_results
import com.lings.venera.generated.resources.no_valid_comics_found
import com.lings.venera.generated.resources.none
import com.lings.venera.generated.resources.ok
import com.lings.venera.generated.resources.only_valid_for_this_run
import com.lings.venera.generated.resources.open_folder
import com.lings.venera.generated.resources.open_folder_is_not_supported_on_this_platform
import com.lings.venera.generated.resources.page_page
import com.lings.venera.generated.resources.pause
import com.lings.venera.generated.resources.pause_all
import com.lings.venera.generated.resources.read
import com.lings.venera.generated.resources.read_later
import com.lings.venera.generated.resources.reading_statistics
import com.lings.venera.generated.resources.refresh
import com.lings.venera.generated.resources.refresh_completed_success_success_failed_failed_skipped_skipped
import com.lings.venera.generated.resources.remove_all_finished_download_records
import com.lings.venera.generated.resources.remove_local_favorite_and_history
import com.lings.venera.generated.resources.remove_record
import com.lings.venera.generated.resources.remove_this_download_record
import com.lings.venera.generated.resources.restored_count_local_comics
import com.lings.venera.generated.resources.resume_all
import com.lings.venera.generated.resources.retry
import com.lings.venera.generated.resources.same_work_title
import com.lings.venera.generated.resources.saved_to_path
import com.lings.venera.generated.resources.scan
import com.lings.venera.generated.resources.scanning_local_comic_directory
import com.lings.venera.generated.resources.search_history
import com.lings.venera.generated.resources.search_local_comics
import com.lings.venera.generated.resources.search_logs
import com.lings.venera.generated.resources.select
import com.lings.venera.generated.resources.select_all
import com.lings.venera.generated.resources.select_chapters_from_comic_details_to_download_them
import com.lings.venera.generated.resources.selected_c_chapters
import com.lings.venera.generated.resources.single_chapter
import com.lings.venera.generated.resources.skipped
import com.lings.venera.generated.resources.text_continue
import com.lings.venera.generated.resources.this_week
import com.lings.venera.generated.resources.today
import com.lings.venera.generated.resources.view_detail
import com.lings.venera.generated.resources.yesterday
import com.lings.venera.i18n.localizedString
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicReference
import com.lings.venera.model.DownloadState
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.LocalComic
import com.lings.venera.platform.FilePickerFilter
import com.lings.venera.platform.PickedFile
import com.lings.venera.settings.availableChapterGroups
import com.lings.venera.settings.chapterOrderFor
import com.lings.venera.settings.chapterReadingStart
import com.lings.venera.settings.sourceChapterGroups
import com.lings.venera.settings.withChapterOrder
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.comicCoverSharedKey
import com.lings.venera.ui.comicTitleSharedKey
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppBackHandler
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppDropdownPreference
import com.lings.venera.ui.components.AppImage
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppMenuButton
import com.lings.venera.ui.components.AppMenuPopup
import com.lings.venera.ui.components.AppSearchField
import com.lings.venera.ui.components.AppTopBarActions
import com.lings.venera.ui.components.ComicGrid
import com.lings.venera.ui.components.LocalAppFeedback
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.RefreshContainer
import com.lings.venera.ui.components.TopBarNavigation
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.navigation.LocalRootNavigationBottomPadding
import com.lings.venera.ui.sharedComicCoverElement
import com.lings.venera.ui.sharedComicElement
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okio.Path
import okio.Path.Companion.toPath
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Backup
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.ConvertFile
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.DigitalStatistics
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Import
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.SelectAll
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Clock
import kotlin.time.Instant
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun HistoryPage(
    container: AppContainer,
    onBack: () -> Unit,
    openComic: (Comic) -> Unit,
    openStatistics: (() -> Unit)? = null,
) {
    val items by container.database.history.items
        .collectAsState(emptyList())
    val sources by container.sourceService.sources.collectAsState()
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current
    var query by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var selecting by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<Pair<String, String>>>(emptySet()) }
    var pendingClear by remember { mutableStateOf(false) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    AppBackHandler(enabled = selecting) {
        selecting = false
        selectedKeys = emptySet()
    }
    val sourceNames = remember(sources) { sources.associate { source -> source.key to source.name } }
    val filteredItems =
        remember(items, query, sourceNames) {
            if (query.isBlank()) return@remember items
            items.filter { item ->
                item.title.contains(query, ignoreCase = true) ||
                    item.subtitle.orEmpty().contains(query, ignoreCase = true) ||
                    sourceNames[item.sourceKey].orEmpty().contains(query, ignoreCase = true)
            }
        }
    val chapterTemplate = stringResource(Res.string.chapter_ep, "{n}")
    val pageTemplate = stringResource(Res.string.page_page, "{n}")
    val comics =
        remember(filteredItems, sourceNames, chapterTemplate, pageTemplate) {
            filteredItems.map { item ->
                val chapter = chapterTemplate.replace("{n}", (item.chapterIndex + 1).toString())
                val page = pageTemplate.replace("{n}", (item.pageIndex + 1).toString())
                val progress = "$chapter · $page · ${sourceNames[item.sourceKey] ?: item.sourceKey}"
                Comic(
                    item.comicId,
                    item.sourceKey,
                    item.title,
                    item.cover,
                    progress,
                    tags = listOfNotNull(item.subtitle),
                )
            }
        }
    LaunchedEffect(items) {
        if (selectedKeys.isNotEmpty()) {
            selectedKeys = selectedKeys.intersect(items.map { it.comicId to it.sourceKey }.toSet())
        }
    }
    val timeZone = TimeZoneContext.System.currentTimeZone()
    val today =
        Clock.System
            .now()
            .toLocalDateTime(timeZone)
            .date
            .toEpochDays()
    val todayLabel = stringResource(Res.string.today)
    val yesterdayLabel = stringResource(Res.string.yesterday)
    val weekLabel = stringResource(Res.string.this_week)
    val earlierLabel = stringResource(Res.string.earlier)
    val groupByKey =
        remember(items, today, timeZone, todayLabel, yesterdayLabel, weekLabel, earlierLabel) {
            items.associate { item ->
                val itemDay =
                    runCatching {
                        Instant
                            .fromEpochMilliseconds(item.updatedAt)
                            .toLocalDateTime(timeZone)
                            .date
                            .toEpochDays()
                    }.getOrDefault(today)
                val age = today - itemDay
                item.key to
                    when {
                        age <= 0L -> todayLabel
                        age == 1L -> yesterdayLabel
                        age < 7L -> weekLabel
                        else -> earlierLabel
                    }
            }
        }

    suspend fun refresh(targets: List<com.lings.venera.model.HistoryItem>) {
        if (refreshing) return
        refreshing = true
        var success = 0
        var failed = 0
        var skipped = 0
        try {
            targets.forEach { item ->
                if (item.sourceKey == "local" || sources.none { source -> source.key == item.sourceKey }) {
                    skipped++
                    return@forEach
                }
                when (val result = container.sourceService.loadDetails(item.sourceKey, item.comicId)) {
                    is AppResult.Success -> {
                        val details = result.value
                        container.database.history.put(
                            item.copy(
                                title = details.title.ifBlank { item.title },
                                subtitle = details.subtitle.ifBlank { item.subtitle.orEmpty() },
                                cover = details.cover.ifBlank { item.cover },
                                maxPage = details.maxPage ?: item.maxPage,
                            ),
                        )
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

    if (pendingClear) {
        AppDialog(
            show = true,
            title = stringResource(Res.string.clear_history),
            onDismissRequest = { pendingClear = false },
            dismissText = stringResource(Res.string.cancel),
            confirmText = stringResource(Res.string.clear),
            destructive = true,
            onConfirm = {
                container.database.history.clear()
                pendingClear = false
            },
        ) {
            Text(stringResource(Res.string.are_you_sure_you_want_to_clear_your_history))
            AppInlineAction(
                text = stringResource(Res.string.clear_unfavorited),
                modifier = Modifier.padding(top = 4.dp),
                onClick = {
                    container.database.history.clearUnfavorited()
                    pendingClear = false
                },
            )
        }
    }
    AppConfirmDialog(
        show = confirmDeleteSelected,
        title = stringResource(Res.string.delete),
        message = stringResource(Res.string.delete_count_selected_items, selectedKeys.size),
        destructive = true,
        onDismissRequest = { confirmDeleteSelected = false },
        onConfirm = {
            selectedKeys.forEach { (comicId, sourceKey) ->
                container.database.history.remove(comicId, sourceKey)
            }
            selectedKeys = emptySet()
            selecting = false
            confirmDeleteSelected = false
        },
    )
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
                                        filteredItems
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
                                    val visibleKeys =
                                        filteredItems
                                            .map { it.comicId to it.sourceKey }
                                            .toSet()
                                    selectedKeys = (selectedKeys - visibleKeys) + (visibleKeys - selectedKeys)
                                },
                            ),
                        )
                    },
            ),
        )

    val gridState = rememberLazyGridState()
    PageScaffold(
        isContentScrolled = comics.isNotEmpty() && gridState.canScrollBackward,
        title = if (selecting) selectedKeys.size.toString() else stringResource(Res.string.history),
        onBack = {
            if (selecting) {
                selecting = false
                selectedKeys = emptySet()
            } else {
                onBack()
            }
        },
        navigation = if (selecting) TopBarNavigation.Close else TopBarNavigation.Back,
        actions = {
            AppTopBarActions(
                actions =
                    listOf(
                        if (selecting) {
                            appMenuItem(
                                text = stringResource(Res.string.select_all),
                                icon = MiuixIcons.Symbol.SelectAll.vector,
                                onClick = { selectedKeys = filteredItems.map { it.comicId to it.sourceKey }.toSet() },
                            )
                        } else {
                            appMenuItem(
                                text = stringResource(Res.string.refresh),
                                icon = MiuixIcons.Symbol.Refresh.vector,
                                enabled = !refreshing && items.isNotEmpty(),
                                onClick = { scope.launch { refresh(items) } },
                            )
                        },
                    ),
                menuEntries =
                    if (selecting) {
                        selectionMenuEntries +
                            DropdownEntry(
                                items =
                                    listOf(
                                        appMenuItem(
                                            text = stringResource(Res.string.refresh),
                                            icon = MiuixIcons.Symbol.Refresh.vector,
                                            enabled = selectedKeys.isNotEmpty() && !refreshing,
                                            onClick = {
                                                scope.launch {
                                                    refresh(
                                                        items.filter { item ->
                                                            (item.comicId to item.sourceKey) in selectedKeys
                                                        },
                                                    )
                                                }
                                            },
                                        ),
                                        appMenuItem(
                                            text = stringResource(Res.string.delete),
                                            icon = MiuixIcons.Symbol.Delete.vector,
                                            enabled = selectedKeys.isNotEmpty(),
                                            destructive = true,
                                            onClick = { confirmDeleteSelected = true },
                                        ),
                                    ),
                            )
                    } else {
                        listOfNotNull(
                            openStatistics?.let { open ->
                                DropdownEntry(
                                    items =
                                        listOf(
                                            appMenuItem(
                                                text = stringResource(Res.string.reading_statistics),
                                                icon = MiuixIcons.Symbol.DigitalStatistics.vector,
                                                onClick = open,
                                            ),
                                        ),
                                )
                            },
                            DropdownEntry(
                                items =
                                    listOf(
                                        appMenuItem(
                                            text = stringResource(Res.string.multi_select),
                                            icon = MiuixIcons.Symbol.SelectAll.vector,
                                            enabled = comics.isNotEmpty(),
                                            onClick = { selecting = true },
                                        ),
                                        appMenuItem(
                                            text = stringResource(Res.string.clear),
                                            icon = MiuixIcons.Symbol.Delete.vector,
                                            enabled = items.isNotEmpty(),
                                            destructive = true,
                                            onClick = { pendingClear = true },
                                        ),
                                    ),
                            ),
                        )
                    },
            )
        },
        bottomContent = {
            AppSearchField(
                query = query,
                onQueryChange = { query = it },
                onSearch = {
                    focusManager.clearFocus()
                    searchExpanded = false
                },
                expanded = searchExpanded,
                onExpandedChange = { searchExpanded = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                label = stringResource(Res.string.search_history),
            )
        },
    ) { padding ->
        RefreshContainer(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { refresh(items) } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding()),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                ComicGrid(
                    state = gridState,
                    comics = comics,
                    onOpenComic = openComic,
                    onComicClick = { comic ->
                        if (selecting) {
                            val key = comic.id to comic.sourceKey
                            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                        } else {
                            openComic(comic)
                        }
                    },
                    modifier = Modifier.weight(1F),
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            top = padding.calculateTopPadding() + 8.dp,
                            end = 16.dp,
                            bottom =
                                (padding.calculateBottomPadding() - LocalRootNavigationBottomPadding.current)
                                    .coerceAtLeast(0.dp) + 16.dp,
                        ),
                    selectedKeys = selectedKeys,
                    groupForComic = { comic -> groupByKey[comic.key] },
                    onComicLongClick = { comic ->
                        selecting = true
                        selectedKeys += comic.id to comic.sourceKey
                    },
                )
            }
        }
    }
}

@Composable
fun ReadLaterPage(
    container: AppContainer,
    onBack: () -> Unit,
    openComic: (Comic) -> Unit,
) {
    val items by container.database.readLater.items
        .collectAsState(emptyList())
    var selecting by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<Pair<String, String>>>(emptySet()) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var showSelectionActions by remember { mutableStateOf(false) }
    val comics =
        items.map { item ->
            Comic(item.comicId, item.sourceKey, item.title, item.cover, item.subtitle.orEmpty())
        }
    AppBackHandler(enabled = selecting) {
        selecting = false
        selectedKeys = emptySet()
    }
    LaunchedEffect(items) {
        selectedKeys = selectedKeys.intersect(items.map { it.comicId to it.sourceKey }.toSet())
    }
    AppConfirmDialog(
        show = confirmClear,
        title = stringResource(Res.string.read_later),
        message = stringResource(Res.string.are_you_sure_you_want_to_clear_your_read_later_list),
        destructive = true,
        confirmText = stringResource(Res.string.clear),
        onDismissRequest = { confirmClear = false },
        onConfirm = {
            container.database.readLater.clear()
            confirmClear = false
        },
    )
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
                                        items
                                            .map { it.comicId to it.sourceKey }
                                            .toSet()
                                    showSelectionActions = false
                                },
                            ),
                        )
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.SelectAll.vector,
                                text = stringResource(Res.string.invert_selection),
                                onClick = {
                                    val allKeys =
                                        items
                                            .map { it.comicId to it.sourceKey }
                                            .toSet()
                                    selectedKeys = allKeys - selectedKeys
                                    showSelectionActions = false
                                },
                            ),
                        )
                    },
            ),
        )
    AppConfirmDialog(
        show = confirmDeleteSelected,
        title = stringResource(Res.string.delete),
        message = stringResource(Res.string.delete_count_selected_items, selectedKeys.size),
        destructive = true,
        onDismissRequest = { confirmDeleteSelected = false },
        onConfirm = {
            selectedKeys.forEach { (comicId, sourceKey) ->
                container.database.readLater.remove(comicId, sourceKey)
            }
            selectedKeys = emptySet()
            selecting = false
            confirmDeleteSelected = false
        },
    )
    val gridState = rememberLazyGridState()
    PageScaffold(
        isContentScrolled = comics.isNotEmpty() && gridState.canScrollBackward,
        title = if (selecting) selectedKeys.size.toString() else stringResource(Res.string.read_later),
        onBack = {
            if (selecting) {
                selecting = false
                selectedKeys = emptySet()
            } else {
                onBack()
            }
        },
        navigation = if (selecting) TopBarNavigation.Close else TopBarNavigation.Back,
        actions = {
            if (selecting) {
                IconButton(
                    enabled = selectedKeys.isNotEmpty(),
                    onClick = { confirmDeleteSelected = true },
                ) {
                    Icon(
                        MiuixIcons.Symbol.Delete.vector,
                        contentDescription = stringResource(Res.string.delete),
                    )
                }
                Box {
                    IconButton(onClick = { showSelectionActions = true }) {
                        Icon(
                            MiuixIcons.Symbol.More.vector,
                            contentDescription = stringResource(Res.string.more_4bab2d),
                        )
                    }
                    AppMenuPopup(
                        entries = selectionMenuEntries,
                        show = showSelectionActions,
                        onDismiss = { showSelectionActions = false },
                        collapseOnSelection = true,
                    )
                }
            } else {
                IconButton(onClick = { selecting = true }) {
                    Icon(
                        MiuixIcons.Symbol.SelectAll.vector,
                        contentDescription = stringResource(Res.string.multi_select),
                    )
                }
                IconButton(onClick = { confirmClear = true }) {
                    Icon(
                        MiuixIcons.Symbol.Delete.vector,
                        contentDescription = stringResource(Res.string.clear),
                    )
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            ComicGrid(
                state = gridState,
                comics = comics,
                onOpenComic = openComic,
                onComicClick = { comic ->
                    if (selecting) {
                        val key = comic.id to comic.sourceKey
                        selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                    } else {
                        openComic(comic)
                    }
                },
                modifier = Modifier.weight(1F),
                contentPadding =
                    PaddingValues(
                        start = 16.dp,
                        top = padding.calculateTopPadding() + 8.dp,
                        end = 16.dp,
                        bottom =
                            (padding.calculateBottomPadding() - LocalRootNavigationBottomPadding.current)
                                .coerceAtLeast(0.dp) + 16.dp,
                    ),
                selectedKeys = selectedKeys,
                onComicLongClick = { comic ->
                    selecting = true
                    selectedKeys += comic.id to comic.sourceKey
                },
            )
        }
    }
}

@Composable
fun LocalComicsPage(
    container: AppContainer,
    onBack: () -> Unit,
    openLocal: (LocalComic) -> Unit,
    openSourceDetails: (LocalComic) -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val items by container.database.localComics.items
        .collectAsState(emptyList())
    val favoriteFolders by container.database.favorites.folders
        .collectAsState(emptyList())
    val implicitData by container.implicitDataStore.data.collectAsState()
    val sources by container.sourceService.sources.collectAsState()
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current
    var message by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var sortMode by
        remember {
            mutableStateOf(
                (implicitData["local_sort"] as? JsonPrimitive)
                    ?.contentOrNull
                    ?.takeIf { it in setOf("name", "time_asc", "time_desc") }
                    ?: "name",
            )
        }
    var selecting by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<Pair<String, String>>>(emptySet()) }
    var pendingDeleteKeys by remember { mutableStateOf<Set<Pair<String, String>>>(emptySet()) }
    var deleteFiles by remember { mutableStateOf(true) }
    var deleteReferences by remember { mutableStateOf(true) }
    var showImportOptions by remember { mutableStateOf(false) }
    AppBackHandler(enabled = selecting) {
        selecting = false
        selectedKeys = emptySet()
    }

    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        feedback.show(current)
        if (message == current) message = null
    }

    fun addToFavoriteFolder(
        comics: List<LocalComic>,
        folder: String?,
    ) {
        if (folder.isNullOrBlank() || comics.isEmpty()) return
        if (container.database.favorites
                .allFoldersNow()
                .none { current -> current.name == folder }
        ) {
            container.database.favorites.createFolder(folder)
        }
        comics.forEach { comic ->
            container.database.favorites.addAt(
                comic.toFavoriteItem(container, folder),
                settings.newFavoriteAddTo,
            )
        }
    }

    fun importLocalComics(
        mode: LocalImportMode,
        copyToLibrary: Boolean,
        favoriteFolder: String?,
    ) {
        showImportOptions = false
        scope.launch {
            message = getString(Res.string.importing)
            when (mode) {
                LocalImportMode.SingleDirectory,
                LocalImportMode.MultipleDirectories,
                -> {
                    val directory =
                        if (copyToLibrary) {
                            container.platformServices.pickDirectory()
                        } else {
                            container.platformServices.pickWritableDirectory()
                        } ?: return@launch
                    try {
                        when (
                            val result =
                                container.archiveService.importDirectories(
                                    directory = directory,
                                    multiple = mode == LocalImportMode.MultipleDirectories,
                                    copyToLibrary = copyToLibrary,
                                )
                        ) {
                            is AppResult.Success -> {
                                addToFavoriteFolder(result.value, favoriteFolder)
                                message =
                                    getString(Res.string.imported_count_comics, result.value.size)
                            }

                            is AppResult.Failure -> {
                                message = result.message
                            }
                        }
                    } finally {
                        if (copyToLibrary) container.platformServices.releasePickedDirectory(directory)
                    }
                }

                LocalImportMode.ArchiveFiles,
                LocalImportMode.ArchiveDirectory,
                -> {
                    var pickedDirectory: Path? = null
                    var pickedFiles = emptyList<PickedFile>()
                    try {
                        val files =
                            if (mode == LocalImportMode.ArchiveFiles) {
                                container.platformServices
                                    .pickFiles(listOf(COMIC_ARCHIVE_FILTER), allowMultiple = true)
                                    .also { pickedFiles = it }
                            } else {
                                val directory = container.platformServices.pickDirectory() ?: return@launch
                                pickedDirectory = directory
                                container.fileSystem
                                    .list(directory)
                                    .filter { file ->
                                        !container.fileSystem.metadata(file).isDirectory &&
                                            file.name.substringAfterLast('.', "").lowercase() in
                                            COMIC_ARCHIVE_EXTENSIONS
                                    }.sortedBy { file -> file.name.lowercase() }
                                    .map { file -> PickedFile(file.name, file) }
                            }
                        if (files.isEmpty()) {
                            message = getString(Res.string.no_valid_comics_found)
                            return@launch
                        }
                        when (val result = container.archiveService.importComics(files)) {
                            is AppResult.Success -> {
                                addToFavoriteFolder(result.value, favoriteFolder)
                                message =
                                    getString(Res.string.imported_count_comics, result.value.size)
                            }

                            is AppResult.Failure -> {
                                message = result.message
                            }
                        }
                    } finally {
                        pickedFiles.forEach(container.platformServices::releasePickedFile)
                        pickedDirectory?.let(container.platformServices::releasePickedDirectory)
                    }
                }

                LocalImportMode.EhViewer -> {
                    val database =
                        container.platformServices.pickFiles(listOf(EHVIEWER_DATABASE_FILTER)).firstOrNull()
                            ?: return@launch
                    try {
                        val downloads =
                            if (copyToLibrary) {
                                container.platformServices.pickDirectory()
                            } else {
                                container.platformServices.pickWritableDirectory()
                            } ?: return@launch
                        try {
                            when (
                                val result =
                                    container.archiveService.importEhViewer(
                                        database = database,
                                        downloadsDirectory = downloads,
                                        copyToLibrary = copyToLibrary,
                                    )
                            ) {
                                is AppResult.Success -> {
                                    result.value
                                        .groupBy { imported ->
                                            imported.label?.let { label -> "(EhViewer)$label" }
                                                ?: "(EhViewer)${getString(Res.string.default)}"
                                        }.forEach { (folder, imported) ->
                                            addToFavoriteFolder(imported.map { value -> value.comic }, folder)
                                        }
                                    message =
                                        getString(Res.string.imported_count_comics, result.value.size)
                                }

                                is AppResult.Failure -> {
                                    message = result.message
                                }
                            }
                        } finally {
                            if (copyToLibrary) container.platformServices.releasePickedDirectory(downloads)
                        }
                    } finally {
                        container.platformServices.releasePickedFile(database)
                    }
                }

                LocalImportMode.RestoreLibrary -> {
                    message =
                        when (val result = container.archiveService.scanLocalLibrary()) {
                            is AppResult.Success -> {
                                getString(Res.string.restored_count_local_comics, result.value.size)
                            }

                            is AppResult.Failure -> {
                                result.message
                            }
                        }
                }
            }
        }
    }

    val displayedItems =
        remember(items, query, sortMode) {
            val filtered =
                if (query.isBlank()) {
                    items
                } else {
                    items.filter { comic ->
                        comic.title.contains(query, ignoreCase = true) ||
                            comic.subtitle.contains(query, ignoreCase = true) ||
                            comic.tags.any { tag -> tag.contains(query, ignoreCase = true) }
                    }
                }
            when (sortMode) {
                "time_desc" -> filtered.sortedByDescending(LocalComic::createdAt)
                "time_asc" -> filtered.sortedBy(LocalComic::createdAt)
                else -> filtered.sortedBy { comic -> comic.title.lowercase() }
            }
        }
    LaunchedEffect(items) {
        selectedKeys = selectedKeys.intersect(items.map { it.comicId to it.sourceKey }.toSet())
    }
    val selectedItems =
        remember(items, selectedKeys) {
            items.filter { comic -> (comic.comicId to comic.sourceKey) in selectedKeys }
        }
    val defaultFolderName = stringResource(Res.string.default)
    val addedSelectedToFavoritesMessage =
        stringResource(Res.string.added_count_comics_to_favorites, selectedItems.size)
    val openFolderUnsupportedMessage = stringResource(Res.string.open_folder_is_not_supported_on_this_platform)
    val deletedSelectedMessage = stringResource(Res.string.deleted_count_comics, pendingDeleteKeys.size)
    val comics =
        remember(displayedItems, selectedKeys) {
            displayedItems.map { item ->
                Comic(
                    id = item.comicId,
                    sourceKey = item.sourceKey,
                    title = item.title,
                    cover = container.localLibrary.cover(item).toString(),
                    subtitle = item.subtitle,
                    tags = item.tags,
                )
            }
        }

    fun importMigratedComics() {
        scope.launch {
            val file =
                container.platformServices
                    .pickFiles(listOf(COMIC_MIGRATION_FILTER))
                    .firstOrNull() ?: return@launch
            try {
                message =
                    when (val result = container.archiveService.importComicMigration(file)) {
                        is AppResult.Success -> {
                            getString(
                                Res.string.imported_imported_and_skipped_skipped,
                                result.value.imported,
                                result.value.skipped,
                            ) +
                                if (result.value.errors.isEmpty()) {
                                    ""
                                } else {
                                    getString(Res.string.count_errors, result.value.errors.size)
                                }
                        }

                        is AppResult.Failure -> {
                            result.message
                        }
                    }
            } finally {
                container.platformServices.releasePickedFile(file)
            }
        }
    }

    fun migrateComics() {
        scope.launch {
            message = exportComicMigration(container, selectedItems.ifEmpty { items })
        }
    }

    val localSortOptions = listOf("name", "time_desc", "time_asc")
    val localSortLabels =
        listOf(
            stringResource(Res.string.name_709a23),
            stringResource(Res.string.date_desc),
            stringResource(Res.string.date),
        )
    val libraryMenuEntries =
        listOf(
            DropdownEntry(
                items =
                    localSortOptions.mapIndexed { index, value ->
                        DropdownItem(
                            text = localSortLabels[index],
                            selected = sortMode == value,
                            onClick = {
                                sortMode = value
                                scope.launch {
                                    container.implicitDataStore.put(
                                        "local_sort",
                                        JsonPrimitive(value),
                                    )
                                }
                            },
                        )
                    },
            ),
            DropdownEntry(
                items =
                    buildList {
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.Refresh.vector,
                                text = stringResource(Res.string.scan),
                                onClick = {
                                    scope.launch {
                                        message = getString(Res.string.scanning_local_comic_directory)
                                        message =
                                            when (val result = container.archiveService.scanLocalLibrary()) {
                                                is AppResult.Success -> {
                                                    getString(
                                                        Res.string.restored_count_local_comics,
                                                        result.value.size,
                                                    )
                                                }

                                                is AppResult.Failure -> {
                                                    result.message
                                                }
                                            }
                                    }
                                },
                            ),
                        )
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.Import.vector,
                                text = stringResource(Res.string.import_migrated_comics),
                                onClick = ::importMigratedComics,
                            ),
                        )
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.ConvertFile.vector,
                                text =
                                    localizedString(
                                        if (selectedItems.isEmpty()) {
                                            "Migrate All"
                                        } else {
                                            "Migrate Selected"
                                        },
                                    ),
                                onClick = ::migrateComics,
                            ),
                        )
                    },
            ),
        )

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
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.Favorites.vector,
                                text = stringResource(Res.string.add_to_favorites),
                                enabled = selectedItems.isNotEmpty(),
                                onClick = {
                                    val folder =
                                        settings.quickFavorite
                                            ?: container.database.favorites
                                                .allFoldersNow()
                                                .firstOrNull()
                                                ?.name
                                            ?: defaultFolderName
                                    selectedItems.forEach { comic ->
                                        container.database.favorites.addAt(
                                            comic.toFavoriteItem(container, folder),
                                            settings.newFavoriteAddTo,
                                        )
                                    }
                                    message = addedSelectedToFavoritesMessage
                                },
                            ),
                        )
                        if (selectedItems.size == 1) {
                            val selected = selectedItems.single()
                            add(
                                appMenuItem(
                                    icon = MiuixIcons.Symbol.Folder.vector,
                                    text = stringResource(Res.string.open_folder),
                                    onClick = {
                                        if (!container.platformServices.openPath(
                                                container.localLibrary.comicDirectory(selected),
                                            )
                                        ) {
                                            message = openFolderUnsupportedMessage
                                        }
                                    },
                                ),
                            )
                            if (sources.any { source -> source.key == selected.sourceKey }) {
                                add(
                                    appMenuItem(
                                        icon = MiuixIcons.Symbol.Info.vector,
                                        text = stringResource(Res.string.view_detail),
                                        onClick = {
                                            openSourceDetails(selected)
                                        },
                                    ),
                                )
                            }
                        }
                    },
            ),
            DropdownEntry(
                items =
                    buildList {
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.ConvertFile.vector,
                                text = localizedString("Migrate Selected"),
                                enabled = selectedItems.isNotEmpty(),
                                onClick = {
                                    migrateComics()
                                },
                            ),
                        )
                        LocalExportFormat.entries.forEach { format ->
                            add(
                                appMenuItem(
                                    icon = MiuixIcons.Symbol.Share.vector,
                                    text = localizedString(format.translationKey()),
                                    enabled = selectedItems.isNotEmpty(),
                                    onClick = {
                                        val exporting = selectedItems.toList()
                                        scope.launch {
                                            exporting.forEachIndexed { index, comic ->
                                                message =
                                                    "${getString(Res.string.exporting)} " +
                                                    "${index + 1}/${exporting.size}: " + comic.title
                                                message = exportLocalComic(container, comic, format, null)
                                            }
                                        }
                                    },
                                ),
                            )
                        }
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.Backup.vector,
                                text = stringResource(Res.string.archive_selected),
                                enabled = selectedItems.isNotEmpty(),
                                onClick = {
                                    scope.launch {
                                        message =
                                            when (
                                                val result =
                                                    container.comicArchiveService.backup(selectedItems)
                                            ) {
                                                is AppResult.Success -> {
                                                    getString(
                                                        Res.string.archived_count_comics,
                                                        result.value.succeeded,
                                                    )
                                                }

                                                is AppResult.Failure -> {
                                                    result.message
                                                }
                                            }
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
                                text = stringResource(Res.string.delete_selected),
                                enabled = selectedItems.isNotEmpty(),
                                onClick = {
                                    pendingDeleteKeys =
                                        selectedItems
                                            .map { it.comicId to it.sourceKey }
                                            .toSet()
                                },
                            ),
                        )
                    },
            ),
        )
    if (pendingDeleteKeys.isNotEmpty()) {
        AppDialog(
            show = true,
            title = stringResource(Res.string.delete_selected),
            onDismissRequest = { pendingDeleteKeys = emptySet() },
            dismissText = stringResource(Res.string.cancel),
            confirmText = stringResource(Res.string.delete),
            destructive = true,
            onConfirm = {
                val deleting = items.filter { (it.comicId to it.sourceKey) in pendingDeleteKeys }
                deleting.forEach { comic ->
                    deleteLocalComic(
                        container = container,
                        comic = comic,
                        deleteFiles = deleteFiles,
                        deleteReferences = deleteReferences,
                    )
                }
                pendingDeleteKeys = emptySet()
                selectedKeys = emptySet()
                selecting = false
                message = deletedSelectedMessage
            },
        ) {
            Text(stringResource(Res.string.are_you_sure_you_want_to_delete_the_selected_comics))
            SwitchPreference(
                checked = deleteFiles,
                onCheckedChange = { deleteFiles = it },
                title = stringResource(Res.string.also_remove_files_on_disk),
            )
            SwitchPreference(
                checked = deleteReferences,
                onCheckedChange = { deleteReferences = it },
                title = stringResource(Res.string.remove_local_favorite_and_history),
            )
        }
    }
    val gridState = rememberLazyGridState()
    PageScaffold(
        isContentScrolled = comics.isNotEmpty() && gridState.canScrollBackward,
        title = if (selecting) selectedKeys.size.toString() else stringResource(Res.string.local_comics),
        onBack = {
            if (selecting) {
                selecting = false
                selectedKeys = emptySet()
            } else {
                onBack()
            }
        },
        navigation = if (selecting) TopBarNavigation.Close else TopBarNavigation.Back,
        actions = {
            AppTopBarActions(
                actions =
                    listOf(
                        if (selecting) {
                            appMenuItem(
                                text = stringResource(Res.string.select_all),
                                icon = MiuixIcons.Symbol.SelectAll.vector,
                                onClick = { selectedKeys = comics.map { it.id to it.sourceKey }.toSet() },
                            )
                        } else {
                            appMenuItem(
                                text = stringResource(Res.string.import),
                                icon = MiuixIcons.Symbol.Import.vector,
                                onClick = { showImportOptions = true },
                            )
                        },
                    ),
                menuEntries =
                    if (selecting) {
                        selectionMenuEntries
                    } else {
                        listOf(
                            DropdownEntry(
                                items =
                                    listOf(
                                        appMenuItem(
                                            text = stringResource(Res.string.multi_select),
                                            icon = MiuixIcons.Symbol.SelectAll.vector,
                                            enabled = comics.isNotEmpty(),
                                            onClick = { selecting = true },
                                        ),
                                    ),
                            ),
                        ) + libraryMenuEntries
                    },
            )
        },
        bottomContent = {
            if (items.isNotEmpty()) {
                AppSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    onSearch = {
                        focusManager.clearFocus()
                        searchExpanded = false
                    },
                    expanded = searchExpanded,
                    onExpandedChange = { searchExpanded = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    label = stringResource(Res.string.search_local_comics),
                )
            }
        },
    ) { padding ->
        if (items.isEmpty()) {
            MessageState(
                title = stringResource(Res.string.no_local_comics),
                message =
                    message
                        ?: stringResource(
                            Res.string.import_cbz_zip_7z_or_cb7_files_or_download_chapters_from_comic_details,
                        ),
                modifier = Modifier.padding(padding),
                action = {
                    AppInlineAction(
                        text = stringResource(Res.string.import_comics),
                        tone = AppActionTone.Primary,
                        onClick = { showImportOptions = true },
                    )
                },
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                ComicGrid(
                    state = gridState,
                    comics = comics,
                    onOpenComic = { comic ->
                        items
                            .firstOrNull { it.comicId == comic.id && it.sourceKey == comic.sourceKey }
                            ?.let(openLocal)
                    },
                    onComicClick = { comic ->
                        val local = items.firstOrNull { it.comicId == comic.id && it.sourceKey == comic.sourceKey }
                        if (selecting) {
                            val key = comic.id to comic.sourceKey
                            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                        } else {
                            local?.let(openLocal)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            top = padding.calculateTopPadding() + 8.dp,
                            end = 16.dp,
                            bottom =
                                padding.calculateBottomPadding() + 16.dp,
                        ),
                    selectedKeys = selectedKeys,
                    onComicLongClick = { comic ->
                        selecting = true
                        selectedKeys += comic.id to comic.sourceKey
                    },
                )
            }
        }
    }
    if (showImportOptions) {
        LocalImportDialog(
            folders = favoriteFolders.map { folder -> folder.name },
            onDismiss = { showImportOptions = false },
            onHelp = { container.platformServices.openUrl("$APP_SOURCE_URL/blob/main/doc/import_comic.md") },
            onImport = ::importLocalComics,
        )
    }
}

@Composable
private fun LocalImportDialog(
    folders: List<String>,
    onDismiss: () -> Unit,
    onHelp: () -> Unit,
    onImport: (LocalImportMode, Boolean, String?) -> Unit,
) {
    var mode by remember { mutableStateOf(LocalImportMode.SingleDirectory) }
    var copyToLibrary by remember { mutableStateOf(true) }
    var favoriteIndex by remember(folders) { mutableIntStateOf(0) }
    val favoriteOptions = listOf<String?>(null) + folders
    val supportsFavorite = mode !in setOf(LocalImportMode.EhViewer, LocalImportMode.RestoreLibrary)
    val supportsCopy =
        mode in setOf(LocalImportMode.SingleDirectory, LocalImportMode.MultipleDirectories, LocalImportMode.EhViewer)
    AppDialog(
        show = true,
        title = stringResource(Res.string.import_comics),
        onDismissRequest = onDismiss,
        dismissText = stringResource(Res.string.cancel),
        confirmText = stringResource(Res.string.select),
        onConfirm = {
            onImport(
                mode,
                copyToLibrary,
                favoriteOptions.getOrNull(favoriteIndex).takeIf { supportsFavorite },
            )
        },
    ) {
        AppDropdownPreference(
            items = LocalImportMode.entries.map { value -> localizedString(value.translationKey) },
            selectedIndex = mode.ordinal,
            title = stringResource(Res.string.import_method),
            onSelectedIndexChange = { index ->
                mode = LocalImportMode.entries[index]
            },
        )
        Text(localizedString(mode.descriptionKey), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        if (supportsFavorite) {
            AppDropdownPreference(
                items = listOf(stringResource(Res.string.none)) + folders,
                selectedIndex = favoriteIndex.coerceIn(favoriteOptions.indices),
                title = stringResource(Res.string.add_to_favorites),
                onSelectedIndexChange = { index -> favoriteIndex = index },
            )
        }
        if (supportsCopy) {
            SwitchPreference(
                checked = copyToLibrary,
                onCheckedChange = { copyToLibrary = it },
                title = stringResource(Res.string.copy_to_app_local_path),
                summary = stringResource(Res.string.keep_an_independent_copy_in_the_configured_local_library),
            )
        }
        ArrowPreference(title = stringResource(Res.string.help_92005e), onClick = onHelp)
    }
}

@Composable
fun LocalDetailsPage(
    container: AppContainer,
    comic: LocalComic,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit = {},
    openReader: (LocalComic, String?) -> Unit,
) {
    val unavailableChapterMessage = stringResource(Res.string.chapter_order_unavailable_history)
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current
    val appSettings by container.settingsStore.settings.collectAsState()
    val chapterOrder = appSettings.chapterOrderFor(comic.comicId, comic.sourceKey)
    val chapterGroups = remember(comic, chapterOrder) { comic.availableChapterGroups(chapterOrder) }
    val chapters =
        remember(chapterGroups) {
            chapterGroups.flatMap { group ->
                group.chapters.map { it.id to it.title }
            }
        }
    var showChapterOrderEditor by remember(comic.key) { mutableStateOf(false) }
    var selectingChapters by remember(comic) { mutableStateOf(false) }
    var selectedChapterIds by remember(comic) { mutableStateOf<Set<String>>(emptySet()) }
    val allChapterIds = remember(chapters) { chapters.map { entry -> entry.first }.toSet() }
    val exportChapterIds = localComicExportChapterIds(allChapterIds, selectingChapters, selectedChapterIds)
    var message by remember { mutableStateOf<String?>(null) }
    var confirmDeleteChapters by remember { mutableStateOf(false) }
    var confirmDeleteComic by remember { mutableStateOf(false) }
    var deleteComicFiles by remember { mutableStateOf(true) }
    var deleteComicReferences by remember { mutableStateOf(true) }
    var pageCounts by remember(comic) { mutableStateOf<Map<String, Int>>(emptyMap()) }

    fun exitChapterSelection() {
        selectingChapters = false
        selectedChapterIds = emptySet()
        confirmDeleteChapters = false
    }

    fun toggleChapterSelection(id: String) {
        selectedChapterIds = if (id in selectedChapterIds) selectedChapterIds - id else selectedChapterIds + id
    }

    AppBackHandler(enabled = selectingChapters) { exitChapterSelection() }

    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        feedback.show(current)
        if (message == current) message = null
    }
    LaunchedEffect(container.localLibrary, comic, chapters) {
        try {
            pageCounts =
                withContext(Dispatchers.IO) {
                    chapters.associate { (id, _) -> id to container.localLibrary.pageCount(comic, id) }
                }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            AppLogger.warning("LocalComic", "Could not count local comic pages", throwable)
        }
    }

    fun deleteSelectedChapters() {
        if (!selectingChapters || selectedChapterIds.isEmpty()) {
            confirmDeleteChapters = false
            return
        }
        val deleting = selectedChapterIds.toSet()
        val remaining = localComicChapterIdsAfterRemoval(chapters.map { it.first }, deleting)
        if (remaining.isEmpty()) {
            deleteLocalComic(container, comic, deleteFiles = true)
        } else {
            runCatching { container.localLibrary.deleteChapters(comic, deleting) }
                .onFailure { throwable ->
                    AppLogger.warning(
                        "LocalComic",
                        "Could not delete local comic chapters",
                        throwable,
                    )
                }
            container.database.localComics.put(
                comic.copy(downloadedChapters = remaining),
            )
            container.database.history
                .get(comic.comicId, comic.sourceKey)
                ?.takeIf { history -> history.chapterId in deleting }
                ?.let { history ->
                    val nextChapter = remaining.firstOrNull()
                    container.database.history.put(
                        history.copy(
                            chapterId = nextChapter,
                            chapterIndex =
                                comic
                                    .chapterEntries()
                                    .indexOfFirst { (id, _) -> id == nextChapter }
                                    .coerceAtLeast(0),
                            pageIndex = 0,
                            maxPage = null,
                            readChapterIds = history.readChapterIds - deleting,
                        ),
                    )
                }
            container.database.imageFavorites
                .get(comic.comicId, comic.sourceKey)
                ?.let { favorite ->
                    val remainingFavorites =
                        JsonArray(
                            favorite.chapters.filterNot { element ->
                                (element as? JsonObject)?.stringValue("eid") in deleting
                            },
                        )
                    if (remainingFavorites.isEmpty()) {
                        container.database.imageFavorites.remove(comic.comicId, comic.sourceKey)
                    } else {
                        container.database.imageFavorites.put(
                            favorite.copy(chapters = remainingFavorites),
                        )
                    }
                }
        }
        confirmDeleteChapters = false
        onBack()
    }

    if (showChapterOrderEditor) {
        ChapterOrderEditor(
            sourceGroups = comic.sourceChapterGroups(),
            initialPreference = chapterOrder,
            onDismissRequest = { showChapterOrderEditor = false },
            onSave = { preference ->
                container.settingsStore.update { it.withChapterOrder(comic.comicId, comic.sourceKey, preference) }
            },
        )
    }

    if (confirmDeleteComic) {
        AppDialog(
            show = true,
            title = stringResource(Res.string.delete_comic),
            onDismissRequest = { confirmDeleteComic = false },
            dismissText = stringResource(Res.string.cancel),
            confirmText = stringResource(Res.string.delete),
            destructive = true,
            onConfirm = {
                deleteLocalComic(
                    container = container,
                    comic = comic,
                    deleteFiles = deleteComicFiles,
                    deleteReferences = deleteComicReferences,
                )
                confirmDeleteComic = false
                onBack()
            },
        ) {
            Text(stringResource(Res.string.are_you_sure_you_want_to_delete_this_comic))
            SwitchPreference(
                checked = deleteComicFiles,
                onCheckedChange = { deleteComicFiles = it },
                title = stringResource(Res.string.also_remove_files_on_disk),
            )
            SwitchPreference(
                checked = deleteComicReferences,
                onCheckedChange = { deleteComicReferences = it },
                title = stringResource(Res.string.remove_local_favorite_and_history),
            )
        }
    }
    AppConfirmDialog(
        show = confirmDeleteChapters,
        title = stringResource(Res.string.delete_chapters),
        message = stringResource(Res.string.delete_count_selected_chapters, selectedChapterIds.size),
        destructive = true,
        onDismissRequest = { confirmDeleteChapters = false },
        onConfirm = ::deleteSelectedChapters,
    )
    val exportActions =
        LocalExportFormat.entries.map { format ->
            ComicDetailAction(
                key = "export-${format.extension}",
                icon = MiuixIcons.Symbol.Share.vector,
                label = localizedString(format.translationKey()),
                enabled = exportChapterIds == null || exportChapterIds.isNotEmpty(),
                onClick = {
                    scope.launch {
                        message = exportLocalComic(container, comic, format, exportChapterIds)
                    }
                },
            )
        }
    val archiveAction =
        ComicDetailAction(
            key = "archive",
            icon = MiuixIcons.Symbol.Backup.vector,
            label = stringResource(Res.string.archive_to_webdav),
            onClick = {
                scope.launch {
                    message =
                        when (val result = container.comicArchiveService.backup(listOf(comic))) {
                            is AppResult.Success -> {
                                "${getString(Res.string.completed)}: ${result.value.succeeded}" +
                                    if (result.value.skipped > 0) {
                                        " · ${getString(Res.string.skipped)}: ${result.value.skipped}"
                                    } else {
                                        ""
                                    }
                            }

                            is AppResult.Failure -> {
                                result.message
                            }
                        }
                }
            },
        )

    val listState = rememberLazyListState()
    val reference = ComicReference(comic.key, comic.title, "", comic.subtitle, comic.sourceKey)
    val relatedSources = remember(comic.key) { RelatedSourcesState() }
    var addingToCollection by remember(comic.key) { mutableStateOf(false) }
    PageScaffold(
        isContentScrolled = listState.canScrollBackward,
        title = comic.title,
        onBack = { if (selectingChapters) exitChapterSelection() else onBack() },
        navigation = if (selectingChapters) TopBarNavigation.Close else TopBarNavigation.Back,
        actions = {
            AppTopBarActions(
                actions =
                    listOf(
                        appMenuItem(
                            text = stringResource(Res.string.delete),
                            icon = MiuixIcons.Symbol.Delete.vector,
                            onClick = { confirmDeleteComic = true },
                        ),
                    ),
                menuEntries =
                    listOf(
                        DropdownEntry(
                            items =
                                listOf(
                                    appMenuItem(
                                        text = stringResource(Res.string.collection_add_to),
                                        icon = MiuixIcons.Symbol.Layers.vector,
                                        onClick = { addingToCollection = true },
                                    ),
                                    appMenuItem(
                                        text = stringResource(Res.string.same_work_title),
                                        icon = MiuixIcons.Symbol.Link.vector,
                                        onClick = {
                                            relatedSources.open(appSettings.sameWorkLinksFor(comic.key).isNotEmpty())
                                        },
                                    ),
                                ),
                        ),
                    ),
            )
        },
    ) { padding ->
        RelatedSourcesOverlays(container, reference, relatedSources, navigate)
        if (addingToCollection) AddToCollectionDialog(container, reference) { addingToCollection = false }
        ComicDetailsList(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
        ) {
            item(key = "local-details-overview") {
                ComicDetailsHeaderLayout(
                    cover = { expanded ->
                        Card(
                            modifier =
                                Modifier
                                    .width(if (expanded) COMIC_DETAILS_EXPANDED_COVER_WIDTH else 112.dp)
                                    .height(if (expanded) COMIC_DETAILS_EXPANDED_COVER_HEIGHT else 160.dp),
                            cornerRadius = 14.dp,
                            insideMargin = PaddingValues(0.dp),
                        ) {
                            AppImage(
                                model = container.localLibrary.cover(comic).toString(),
                                contentDescription = comic.title,
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .sharedComicCoverElement(comicCoverSharedKey(comic.key)),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    },
                    metadata = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                comic.title,
                                modifier = Modifier.sharedComicElement(comicTitleSharedKey(comic.key)),
                                fontWeight = FontWeight.SemiBold,
                                style = MiuixTheme.textStyles.title4,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (comic.subtitle.isNotBlank()) {
                                Text(
                                    comic.subtitle,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    style = MiuixTheme.textStyles.body2,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (comic.tags.isNotEmpty()) {
                                Text(
                                    comic.tags.joinToString(" · "),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    style = MiuixTheme.textStyles.footnote1,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                if (chapters.isEmpty()) {
                                    stringResource(Res.string.single_chapter)
                                } else {
                                    stringResource(Res.string.count_chapters, chapters.size)
                                },
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                style = MiuixTheme.textStyles.body2,
                            )
                        }
                    },
                    actions = { expanded ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                text = stringResource(Res.string.read),
                                modifier =
                                    if (expanded) {
                                        Modifier.width(COMIC_DETAILS_READ_ACTION_WIDTH)
                                    } else {
                                        Modifier.fillMaxWidth()
                                    },
                                minHeight = COMIC_DETAILS_READ_ACTION_HEIGHT,
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = {
                                    val start = comic.chapterReadingStart(chapterOrder, null)
                                    if (start.unavailableHistory) {
                                        message = unavailableChapterMessage
                                    } else {
                                        openReader(comic, start.chapterId)
                                    }
                                },
                            )
                            ComicDetailActionToolbar(exportActions + archiveAction)
                        }
                    },
                )
            }
            if (
                appSettings.sameWorkLinksFor(comic.key).isNotEmpty() ||
                appSettings.collectionsContaining(comic.key).isNotEmpty()
            ) {
                item(key = "local-organized") {
                    ComicOrganizedRows(container, reference, relatedSources, navigate)
                }
            }
            if (chapters.isNotEmpty()) {
                item(key = "local-chapter-header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (selectingChapters) {
                                    stringResource(Res.string.selected_c_chapters, selectedChapterIds.size)
                                } else {
                                    stringResource(Res.string.chapters)
                                },
                                modifier = Modifier.weight(1F),
                                style = MiuixTheme.textStyles.subtitle,
                            )
                            if (!selectingChapters) {
                                IconButton(onClick = { showChapterOrderEditor = true }) {
                                    Icon(
                                        MiuixIcons.Symbol.Sort1.vector,
                                        contentDescription = stringResource(Res.string.chapter_order_title),
                                    )
                                }
                            }
                            AppInlineAction(
                                text = stringResource(if (selectingChapters) Res.string.cancel else Res.string.select),
                                onClick = {
                                    if (selectingChapters) exitChapterSelection() else selectingChapters = true
                                },
                            )
                        }
                        if (selectingChapters) {
                            val allSelected = selectedChapterIds == allChapterIds
                            ComicDetailActionToolbar(
                                listOf(
                                    ComicDetailAction(
                                        key = "select-all",
                                        icon = MiuixIcons.Symbol.SelectAll.vector,
                                        label =
                                            stringResource(
                                                if (allSelected) Res.string.deselect_all else Res.string.select_all,
                                            ),
                                        onClick = {
                                            selectedChapterIds = if (allSelected) emptySet() else allChapterIds
                                        },
                                    ),
                                ) + exportActions +
                                    ComicDetailAction(
                                        key = "delete-chapters",
                                        icon = MiuixIcons.Symbol.Delete.vector,
                                        label = stringResource(Res.string.delete_chapters),
                                        enabled = selectedChapterIds.isNotEmpty(),
                                        tint = MiuixTheme.colorScheme.error,
                                        onClick = { confirmDeleteChapters = true },
                                    ),
                            )
                        }
                    }
                }
                chapterGroups.forEachIndexed { groupIndex, group ->
                    if (chapterGroups.size > 1 && group.chapters.isNotEmpty()) {
                        item(key = "local-group:$groupIndex") {
                            Text(
                                group.title.ifBlank { stringResource(Res.string.default) },
                                style = MiuixTheme.textStyles.subtitle,
                            )
                        }
                    }
                    items(group.chapters, key = { chapter -> "local-chapter:$groupIndex:${chapter.id}" }) { chapter ->
                        val id = chapter.id
                        val title = chapter.title
                        val pageCount = pageCounts[id]
                        Card(modifier = Modifier.fillMaxWidth()) {
                            BasicComponent(
                                title =
                                    title.takeUnless { it.isBlank() || it == "." }
                                        ?: stringResource(Res.string.single_chapter),
                                summary =
                                    pageCount
                                        ?.let { count -> stringResource(Res.string.count_pages, count) }
                                        .orEmpty(),
                                onClick = {
                                    if (selectingChapters) toggleChapterSelection(id) else openReader(comic, id)
                                },
                                endActions = {
                                    if (selectingChapters) {
                                        Checkbox(
                                            state =
                                                if (id in
                                                    selectedChapterIds
                                                ) {
                                                    ToggleableState.On
                                                } else {
                                                    ToggleableState.Off
                                                },
                                            onClick = { toggleChapterSelection(id) },
                                        )
                                    } else {
                                        Icon(MiuixIcons.Symbol.ChevronForward.vector, contentDescription = null)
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
fun DownloadsPage(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val tasks by container.downloadManager.tasks.collectAsState(emptyList())
    val speed by container.downloadManager.speedBytesPerSecond.collectAsState()
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current
    val openFolderUnsupportedMessage = stringResource(Res.string.open_folder_is_not_supported_on_this_platform)
    var confirmClearFinished by remember { mutableStateOf(false) }
    var pendingRemoveTaskId by remember { mutableStateOf<String?>(null) }
    val sortedTasks =
        remember(tasks) {
            tasks.sortedWith(
                compareBy<com.lings.venera.model.DownloadTask> { task ->
                    when (task.state) {
                        DownloadState.Running -> 0
                        DownloadState.Queued -> 1
                        DownloadState.Paused -> 2
                        DownloadState.Failed -> 3
                        DownloadState.Completed -> 4
                        DownloadState.Cancelled -> 5
                    }
                }.thenBy { task -> task.createdAt },
            )
        }
    AppConfirmDialog(
        show = confirmClearFinished,
        title = stringResource(Res.string.clear_finished),
        message = stringResource(Res.string.remove_all_finished_download_records),
        destructive = true,
        onDismissRequest = { confirmClearFinished = false },
        onConfirm = {
            container.downloadManager.clearFinished()
            confirmClearFinished = false
        },
    )
    AppConfirmDialog(
        show = pendingRemoveTaskId != null,
        title = stringResource(Res.string.remove_record),
        message = stringResource(Res.string.remove_this_download_record),
        destructive = true,
        onDismissRequest = { pendingRemoveTaskId = null },
        onConfirm = {
            pendingRemoveTaskId?.let(container.downloadManager::remove)
            pendingRemoveTaskId = null
        },
    )
    val listState = rememberLazyListState()
    PageScaffold(
        isContentScrolled = tasks.isNotEmpty() && listState.canScrollBackward,
        title = stringResource(Res.string.downloading),
        onBack = onBack,
        actions = {
            val canPause = tasks.any { it.state == DownloadState.Running || it.state == DownloadState.Queued }
            val canResume = tasks.any { it.state == DownloadState.Paused || it.state == DownloadState.Failed }
            val canClear = tasks.any { it.state in setOf(DownloadState.Completed, DownloadState.Cancelled) }
            AppTopBarActions(
                actions =
                    listOf(
                        appMenuItem(
                            text = stringResource(if (canPause) Res.string.pause_all else Res.string.resume_all),
                            icon = if (canPause) MiuixIcons.Symbol.Pause.vector else MiuixIcons.Symbol.Play.vector,
                            enabled = canPause || canResume,
                            onClick = {
                                if (canPause) {
                                    container.downloadManager.pauseAll()
                                } else {
                                    container.downloadManager.resumeAll()
                                }
                            },
                        ),
                    ),
                menuEntries =
                    listOf(
                        DropdownEntry(
                            items =
                                listOf(
                                    appMenuItem(
                                        text = stringResource(Res.string.pause_all),
                                        icon = MiuixIcons.Symbol.Pause.vector,
                                        enabled = canPause,
                                        onClick = container.downloadManager::pauseAll,
                                    ),
                                    appMenuItem(
                                        text = stringResource(Res.string.resume_all),
                                        icon = MiuixIcons.Symbol.Play.vector,
                                        enabled = canResume,
                                        onClick = container.downloadManager::resumeAll,
                                    ),
                                    appMenuItem(
                                        text = stringResource(Res.string.clear_finished),
                                        icon = MiuixIcons.Symbol.Delete.vector,
                                        enabled = canClear,
                                        destructive = true,
                                        onClick = { confirmClearFinished = true },
                                    ),
                                ),
                        ),
                    ),
            )
        },
    ) { padding ->
        if (tasks.isEmpty()) {
            MessageState(
                stringResource(Res.string.no_download_tasks),
                message = stringResource(Res.string.select_chapters_from_comic_details_to_download_them),
                modifier = Modifier.padding(padding),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        start = 16.dp,
                        top = padding.calculateTopPadding() + 8.dp,
                        end = 16.dp,
                        bottom =
                            padding.calculateBottomPadding() + 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (sortedTasks.firstOrNull()?.state == DownloadState.Running) {
                    item {
                        Text(
                            text = "${stringResource(Res.string.download_speed)} · ${formatTransferSpeed(speed)}/s",
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                items(sortedTasks, key = { task -> task.taskId }) { task ->
                    val taskMenuEntries =
                        listOf(
                            DropdownEntry(
                                items =
                                    buildList {
                                        if (task.state !in
                                            setOf(
                                                DownloadState.Completed,
                                                DownloadState.Cancelled,
                                            )
                                        ) {
                                            add(
                                                appMenuItem(
                                                    text = stringResource(Res.string.cancel),
                                                    icon = MiuixIcons.Symbol.Close1.vector,
                                                    onClick = {
                                                        container.downloadManager.cancel(task.taskId)
                                                    },
                                                ),
                                            )
                                        }
                                        if (task.state in
                                            setOf(
                                                DownloadState.Queued,
                                                DownloadState.Paused,
                                                DownloadState.Failed,
                                            )
                                        ) {
                                            add(
                                                appMenuItem(
                                                    text = stringResource(Res.string.move_to_first),
                                                    icon = MiuixIcons.Symbol.ChevronForward.vector,
                                                    onClick = {
                                                        container.downloadManager.moveToFirst(
                                                            task.taskId,
                                                        )
                                                    },
                                                ),
                                            )
                                        }
                                        if (task.directory != null &&
                                            task.state == DownloadState.Completed
                                        ) {
                                            add(
                                                appMenuItem(
                                                    text = stringResource(Res.string.open_folder),
                                                    icon = MiuixIcons.Symbol.Folder.vector,
                                                    onClick = {
                                                        if (!container.platformServices.openPath(
                                                                task.directory.toPath(),
                                                            )
                                                        ) {
                                                            scope.launch {
                                                                feedback.show(
                                                                    openFolderUnsupportedMessage,
                                                                )
                                                            }
                                                        }
                                                    },
                                                ),
                                            )
                                        }
                                    },
                            ),
                            DropdownEntry(
                                items =
                                    listOf(
                                        appMenuItem(
                                            text = stringResource(Res.string.remove_record),
                                            icon = MiuixIcons.Symbol.Delete.vector,
                                            destructive = true,
                                            onClick = { pendingRemoveTaskId = task.taskId },
                                        ),
                                    ),
                            ),
                        )
                    val missingPages = task.missingPageCount
                    val missingPagesText =
                        missingPages?.let { count -> stringResource(Res.string.download_missing_pages, count) }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        BasicComponent(
                            title = task.title,
                            summary =
                                buildString {
                                    append(localizedString(task.state.translationKey()))
                                    if (task.totalItems > 0) append(" · ${task.completedItems}/${task.totalItems}")
                                    (missingPagesText ?: task.errorMessage)?.let { append(" · $it") }
                                },
                            endActions = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    when (downloadPrimaryAction(task.state)) {
                                        DownloadPrimaryAction.Pause -> {
                                            IconButton(
                                                onClick = { container.downloadManager.pause(task.taskId) },
                                                minHeight = 48.dp,
                                                minWidth = 48.dp,
                                            ) {
                                                Icon(
                                                    MiuixIcons.Symbol.Pause.vector,
                                                    contentDescription = stringResource(Res.string.pause),
                                                    modifier = Modifier.size(22.dp),
                                                    tint = MiuixTheme.colorScheme.primary,
                                                )
                                            }
                                        }

                                        DownloadPrimaryAction.Resume -> {
                                            IconButton(
                                                onClick = { container.downloadManager.resume(task.taskId) },
                                                minHeight = 48.dp,
                                                minWidth = 48.dp,
                                            ) {
                                                Icon(
                                                    MiuixIcons.Symbol.Play.vector,
                                                    contentDescription = stringResource(Res.string.text_continue),
                                                    modifier = Modifier.size(22.dp),
                                                    tint = MiuixTheme.colorScheme.primary,
                                                )
                                            }
                                        }

                                        DownloadPrimaryAction.Retry -> {
                                            // Resuming a failed task downloads only the pages that are still missing.
                                            AppInlineAction(
                                                text = stringResource(Res.string.retry),
                                                tone = AppActionTone.Primary,
                                                onClick = { container.downloadManager.resume(task.taskId) },
                                            )
                                        }

                                        null -> {}
                                    }
                                    AppMenuButton(
                                        entries = taskMenuEntries,
                                    ) {
                                        Box(
                                            modifier = Modifier.size(48.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                MiuixIcons.Symbol.More.vector,
                                                contentDescription = stringResource(Res.string.more_4bab2d),
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                }
                            },
                        )
                        if (task.totalItems > 0) {
                            val progress = (task.completedItems.toFloat() / task.totalItems).coerceIn(0F, 1F)
                            LinearProgressIndicator(
                                progress = progress,
                                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

internal enum class DownloadPrimaryAction {
    Pause,
    Resume,
    Retry,
}

internal fun downloadPrimaryAction(state: DownloadState): DownloadPrimaryAction? =
    when (state) {
        DownloadState.Running, DownloadState.Queued -> DownloadPrimaryAction.Pause
        DownloadState.Paused -> DownloadPrimaryAction.Resume
        DownloadState.Failed -> DownloadPrimaryAction.Retry
        DownloadState.Completed, DownloadState.Cancelled -> null
    }

private fun formatTransferSpeed(bytes: Long): String =
    when {
        bytes >= 1_073_741_824L -> "${(bytes / 1_073_741_824.0).formatOneDecimal()} GB"
        bytes >= 1_048_576L -> "${(bytes / 1_048_576.0).formatOneDecimal()} MB"
        bytes >= 1_024L -> "${(bytes / 1_024.0).formatOneDecimal()} KB"
        else -> "$bytes B"
    }

private fun Double.formatOneDecimal(): String = ((this * 10).toLong() / 10.0).toString()

@Composable
fun LogsPage(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val logs by AppLogger.entries.collectAsState()
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current
    var level by remember { mutableStateOf<LogLevel?>(null) }
    var query by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var confirmClear by remember { mutableStateOf(false) }
    var selectedEntry by remember { mutableStateOf<LogEntry?>(null) }
    val listState = rememberLazyListState()
    val filtered =
        remember(logs, level, query) {
            logs.filter { entry ->
                (level == null || entry.level == level) &&
                    (
                        query.isBlank() || entry.tag.contains(query, ignoreCase = true) ||
                            entry.message.contains(query, ignoreCase = true)
                    )
            }
        }
    LaunchedEffect(level, query) {
        if (filtered.isNotEmpty()) listState.scrollToItem(0)
    }
    AppConfirmDialog(
        show = confirmClear,
        title = stringResource(Res.string.clear_logs),
        message = stringResource(Res.string.clear_all_logs),
        destructive = true,
        confirmText = stringResource(Res.string.clear),
        onDismissRequest = { confirmClear = false },
        onConfirm = {
            AppLogger.clear()
            selectedEntry = null
            confirmClear = false
        },
    )
    val levels = remember { listOf(null, LogLevel.Info, LogLevel.Warning, LogLevel.Error) }
    val logMenuEntries =
        listOf(
            DropdownEntry(
                items =
                    levels.map { value ->
                        DropdownItem(
                            text = value?.let { localizedString(it.name) } ?: stringResource(Res.string.all),
                            selected = value == level,
                            onClick = { level = value },
                        )
                    },
            ),
            DropdownEntry(
                items =
                    buildList {
                        add(
                            appMenuItem(
                                icon = MiuixIcons.Symbol.Settings.vector,
                                text = stringResource(Res.string.disable_length_limitation),
                                summary = stringResource(Res.string.only_valid_for_this_run),
                                onClick = {
                                    AppLogger.disableLengthLimitForSession()
                                    scope.launch {
                                        feedback.show(
                                            getString(Res.string.only_valid_for_this_run),
                                        )
                                    }
                                },
                            ),
                        )
                    },
            ),
        )
    selectedEntry?.let { entry ->
        val levelLabel = localizedString(entry.level.name)
        val detailText = "${entry.timestamp.formatLogTime()} [$levelLabel] ${entry.tag}\n\n${entry.message}"
        AppDialog(
            show = true,
            title = entry.logCardTitle(),
            onDismissRequest = { selectedEntry = null },
            dismissText = stringResource(Res.string.ok),
            confirmText = stringResource(Res.string.copy),
            onConfirm = {
                scope.launch {
                    container.platformServices.writeClipboardText(detailText)
                    feedback.show(getString(Res.string.copied))
                }
            },
        ) {
            SelectionContainer {
                Text(
                    text = detailText,
                    color = MiuixTheme.colorScheme.onSurface,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                )
            }
        }
    }
    PageScaffold(
        isContentScrolled = filtered.isNotEmpty() && listState.canScrollBackward,
        title = stringResource(Res.string.logs),
        onBack = onBack,
        actions = {
            AppTopBarActions(
                actions =
                    listOf(
                        appMenuItem(
                            text = stringResource(Res.string.export),
                            icon = MiuixIcons.Symbol.Share.vector,
                            enabled = filtered.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    val text =
                                        filtered.joinToString("\n\n") { entry ->
                                            "${entry.timestamp.formatLogTime()} [${entry.level}] ${entry.tag}\n${entry.message}"
                                        }
                                    val saved =
                                        container.platformServices.saveFile(
                                            suggestedName = "venera-log.txt",
                                            bytes = text.encodeToByteArray(),
                                            filter =
                                                FilePickerFilter(
                                                    description = "Text",
                                                    extensions = listOf("txt"),
                                                    mimeTypes = listOf("text/plain"),
                                                ),
                                        )
                                    feedback.show(
                                        if (saved == null) {
                                            getString(Res.string.cancelled)
                                        } else {
                                            getString(Res.string.saved_to_path, saved)
                                        },
                                    )
                                }
                            },
                        ),
                    ),
                menuEntries =
                    listOf(
                        DropdownEntry(
                            items =
                                listOf(
                                    appMenuItem(
                                        text = stringResource(Res.string.clear),
                                        icon = MiuixIcons.Symbol.Delete.vector,
                                        enabled = logs.isNotEmpty(),
                                        destructive = true,
                                        onClick = { confirmClear = true },
                                    ),
                                ),
                        ),
                    ) + logMenuEntries,
            )
        },
        bottomContent = {
            AppSearchField(
                query = query,
                onQueryChange = { query = it },
                onSearch = {
                    focusManager.clearFocus()
                    searchExpanded = false
                },
                expanded = searchExpanded,
                onExpandedChange = { searchExpanded = it },
                label = stringResource(Res.string.search_logs),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            if (filtered.isEmpty()) {
                MessageState(
                    if (logs.isEmpty()) stringResource(Res.string.no_logs) else stringResource(Res.string.no_results),
                    modifier = Modifier.weight(1F).padding(padding),
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1F),
                    contentPadding =
                        PaddingValues(
                            top = padding.calculateTopPadding() + 8.dp,
                            bottom = padding.calculateBottomPadding() + 16.dp,
                        ),
                ) {
                    items(filtered.asReversed()) { entry ->
                        LogEntryCard(entry = entry, onClick = { selectedEntry = entry })
                    }
                }
            }
        }
    }
}

@Composable
private fun LogEntryCard(
    entry: LogEntry,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp),
        insideMargin = PaddingValues(16.dp),
        showIndication = true,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.weight(1F),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = entry.logCardTitle(),
                    color = MiuixTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                entry.logCardDescription()?.let { description ->
                    Text(
                        text = description,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.footnote1,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = entry.timestamp.formatLogTime(),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val levelColors =
                        when (entry.level) {
                            LogLevel.Error -> {
                                MiuixTheme.colorScheme.errorContainer to
                                    MiuixTheme.colorScheme.onErrorContainer
                            }

                            LogLevel.Warning -> {
                                MiuixTheme.colorScheme.tertiaryContainer to
                                    MiuixTheme.colorScheme.onTertiaryContainer
                            }

                            LogLevel.Info -> {
                                MiuixTheme.colorScheme.primary to MiuixTheme.colorScheme.onPrimary
                            }
                        }
                    LogStatusTag(
                        label = localizedString(entry.level.name),
                        backgroundColor = levelColors.first,
                        contentColor = levelColors.second,
                    )
                    LogStatusTag(
                        label = entry.tag,
                        backgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                        contentColor = MiuixTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            Icon(
                imageVector = MiuixIcons.Symbol.ChevronForward.vector,
                contentDescription = stringResource(Res.string.view_detail),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 8.dp).size(width = 10.dp, height = 16.dp),
            )
        }
    }
}

@Composable
private fun LogStatusTag(
    label: String,
    backgroundColor: Color,
    contentColor: Color,
) {
    Badge(containerColor = backgroundColor, contentColor = contentColor) {
        Text(
            text = label,
            color = contentColor,
            style = MiuixTheme.textStyles.footnote2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun LogEntry.logCardTitle(): String =
    message
        .lineSequence()
        .firstOrNull()
        .orEmpty()
        .trim()
        .ifBlank { tag }
        .take(LOG_CARD_TEXT_LIMIT)

private fun LogEntry.logCardDescription(): String? =
    message
        .substringAfter('\n', "")
        .trim()
        .take(LOG_CARD_TEXT_LIMIT)
        .takeIf(String::isNotBlank)

private const val LOG_CARD_TEXT_LIMIT = 300

private fun DownloadState.translationKey(): String =
    when (this) {
        DownloadState.Queued -> "Queued"
        DownloadState.Running -> "Downloading"
        DownloadState.Paused -> "Paused"
        DownloadState.Completed -> "Completed"
        DownloadState.Failed -> "Failed"
        DownloadState.Cancelled -> "Cancelled"
    }

private suspend fun exportLocalComic(
    container: AppContainer,
    comic: LocalComic,
    format: LocalExportFormat,
    chapterIds: Set<String>?,
): String {
    val extension = format.extension
    val result =
        when (format) {
            LocalExportFormat.Cbz -> container.archiveService.exportCbz(comic, chapterIds)
            LocalExportFormat.Epub -> container.archiveService.exportEpub(comic, chapterIds)
            LocalExportFormat.Pdf -> container.archiveService.exportPdf(comic, chapterIds)
        }
    return when (result) {
        is AppResult.Success -> {
            val path =
                container.platformServices.saveFile(
                    suggestedName = "${comic.title.safeFileName()}.$extension",
                    bytes = result.value,
                    filter =
                        FilePickerFilter(
                            description = extension.uppercase(),
                            extensions = listOf(extension),
                            mimeTypes =
                                listOf(
                                    format.mimeType,
                                ),
                        ),
                )
            if (path == null) {
                getString(Res.string.export_cancelled)
            } else {
                getString(Res.string.exported_to_path, path)
            }
        }

        is AppResult.Failure -> {
            result.message
        }
    }
}

private enum class LocalExportFormat(
    val extension: String,
    val mimeType: String,
) {
    Cbz("cbz", "application/vnd.comicbook+zip"),
    Epub("epub", "application/epub+zip"),
    Pdf("pdf", "application/pdf"),
}

private fun LocalExportFormat.translationKey(): String =
    when (this) {
        LocalExportFormat.Cbz -> "Export as cbz"
        LocalExportFormat.Epub -> "Export as epub"
        LocalExportFormat.Pdf -> "Export as pdf"
    }

private enum class LocalImportMode(
    val translationKey: String,
    val descriptionKey: String,
) {
    SingleDirectory(
        "Single Comic",
        "Select a directory which contains the comic files.",
    ),
    MultipleDirectories(
        "Multiple Comics",
        "Select a directory which contains the comic directories.",
    ),
    ArchiveFiles(
        "Archive files",
        "Select one or more archive files (cbz, zip, 7z, cb7).",
    ),
    ArchiveDirectory(
        "Multiple archive files",
        "Select a directory which contains multiple archive files.",
    ),
    EhViewer(
        "EhViewer downloads",
        "Select an EhViewer database and a download folder.",
    ),
    RestoreLibrary(
        "Restore local downloads",
        "Scan the current local path and restore the local database.",
    ),
}

private fun LocalComic.chapterEntries(): List<Pair<String, String>> =
    chapters.flatMap { (key, value) ->
        if (value is JsonObject) {
            value.map { (id, title) -> id to ((title as? JsonPrimitive)?.contentOrNull ?: id) }
        } else {
            listOf(key to ((value as? JsonPrimitive)?.contentOrNull ?: key))
        }
    }

private fun JsonObject.stringValue(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun String.safeFileName(): String = replace(Regex("""[\\/:*?"<>|\p{Cc}]"""), "_").ifBlank { "comic" }

private suspend fun exportComicMigration(
    container: AppContainer,
    comics: List<LocalComic>,
): String =
    when (val result = container.archiveService.exportComicMigration(comics)) {
        is AppResult.Success -> {
            val path =
                container.platformServices.saveFile(
                    suggestedName = "comics.venera-comics",
                    bytes = result.value,
                    filter = COMIC_MIGRATION_FILTER,
                )
            if (path == null) {
                getString(Res.string.cancelled)
            } else {
                getString(Res.string.migration_file_saved_path, path)
            }
        }

        is AppResult.Failure -> {
            result.message
        }
    }

private fun LocalComic.toFavoriteItem(
    container: AppContainer,
    folder: String,
): FavoriteItem =
    FavoriteItem(
        folderName = folder,
        comicId = comicId,
        sourceKey = sourceKey,
        title = title,
        subtitle = subtitle,
        author = subtitle,
        tags = tags,
        cover = container.localLibrary.cover(this).toString(),
        createdAt =
            Clock.System
                .now()
                .toEpochMilliseconds(),
        displayOrder =
            Clock.System
                .now()
                .toEpochMilliseconds(),
    )

private fun deleteLocalComic(
    container: AppContainer,
    comic: LocalComic,
    deleteFiles: Boolean,
    deleteReferences: Boolean = true,
) {
    if (deleteFiles) {
        runCatching { container.localLibrary.delete(comic) }
            .onFailure { throwable -> AppLogger.warning("LocalComic", "Could not delete local comic files", throwable) }
    }
    if (deleteReferences) {
        container.database.favorites.foldersContaining(comic.comicId, comic.sourceKey).forEach { folder ->
            container.database.favorites.remove(folder, comic.comicId, comic.sourceKey)
        }
        container.database.history.remove(comic.comicId, comic.sourceKey)
        container.database.readLater.remove(comic.comicId, comic.sourceKey)
        container.database.imageFavorites.remove(comic.comicId, comic.sourceKey)
    }
    container.database.localComics.remove(comic.comicId, comic.sourceKey)
}

private fun Long.formatLogTime(): String =
    runCatching {
        Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZoneContext.System.currentTimeZone()).toString()
    }.getOrDefault(toString())

private val COMIC_MIGRATION_FILTER =
    FilePickerFilter(
        description = "Venera Comic Migration",
        extensions = listOf("venera-comics"),
        mimeTypes = listOf("application/zip", "application/octet-stream"),
    )

private val COMIC_ARCHIVE_EXTENSIONS = setOf("cbz", "zip", "7z", "cb7")

private val COMIC_ARCHIVE_FILTER =
    FilePickerFilter(
        description = "Comic Archives",
        extensions = COMIC_ARCHIVE_EXTENSIONS.toList(),
        mimeTypes =
            listOf(
                "application/zip",
                "application/x-7z-compressed",
                "application/vnd.comicbook+zip",
                "application/vnd.comicbook-rar",
            ),
    )

private val EHVIEWER_DATABASE_FILTER =
    FilePickerFilter(
        description = "EhViewer Database",
        extensions = listOf("db"),
        mimeTypes = listOf("application/vnd.sqlite3", "application/octet-stream"),
    )
