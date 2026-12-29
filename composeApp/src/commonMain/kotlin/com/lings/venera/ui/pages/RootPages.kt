package com.lings.venera.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.data.DataSyncPhase
import com.lings.venera.data.HOME_LIBRARY_LIMIT
import com.lings.venera.data.followedUpdateCount
import com.lings.venera.data.homeHistoryLimit
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.about
import com.lings.venera.generated.resources.add_comic_source
import com.lings.venera.generated.resources.add_update_and_manage_comic_sources
import com.lings.venera.generated.resources.all
import com.lings.venera.generated.resources.app_data_import_export_data_sync_and_comic_archive_backup
import com.lings.venera.generated.resources.appearance
import com.lings.venera.generated.resources.appearance_and_security
import com.lings.venera.generated.resources.application_lock
import com.lings.venera.generated.resources.application_settings
import com.lings.venera.generated.resources.archive_to_webdav
import com.lings.venera.generated.resources.backup_and_webdav
import com.lings.venera.generated.resources.c_updates
import com.lings.venera.generated.resources.check_for_updates_on_startup
import com.lings.venera.generated.resources.checking_updates
import com.lings.venera.generated.resources.collections_title
import com.lings.venera.generated.resources.comic_archive
import com.lings.venera.generated.resources.comic_source
import com.lings.venera.generated.resources.content
import com.lings.venera.generated.resources.content_and_favorites
import com.lings.venera.generated.resources.continue_reading
import com.lings.venera.generated.resources.count_comics
import com.lings.venera.generated.resources.count_favorite_images
import com.lings.venera.generated.resources.create_a_folder_and_add_comics_from_the_comic_details_page
import com.lings.venera.generated.resources.data_and_diagnostics
import com.lings.venera.generated.resources.data_sync
import com.lings.venera.generated.resources.debug
import com.lings.venera.generated.resources.disabled_set_a_pin_to_enable
import com.lings.venera.generated.resources.download
import com.lings.venera.generated.resources.download_data
import com.lings.venera.generated.resources.downloading_data
import com.lings.venera.generated.resources.edit_home
import com.lings.venera.generated.resources.enabled_with_system_authentication_and_pin_fallback
import com.lings.venera.generated.resources.explore
import com.lings.venera.generated.resources.explore_pages_categories_and_rankings_appear_here_after_a_source_is_installed
import com.lings.venera.generated.resources.explore_search_and_local_favorites
import com.lings.venera.generated.resources.favorite_individual_pages
import com.lings.venera.generated.resources.favorites
import com.lings.venera.generated.resources.folders
import com.lings.venera.generated.resources.follow_updates
import com.lings.venera.generated.resources.history
import com.lings.venera.generated.resources.home
import com.lings.venera.generated.resources.image_favorites
import com.lings.venera.generated.resources.install_a_comic_source_then_start_from_explore_or_search
import com.lings.venera.generated.resources.installed_count_comic_sources
import com.lings.venera.generated.resources.language_initial_page_and_automatic_history_cleanup
import com.lings.venera.generated.resources.last_sync_failed
import com.lings.venera.generated.resources.last_synced
import com.lings.venera.generated.resources.local
import com.lings.venera.generated.resources.local_comics
import com.lings.venera.generated.resources.logs
import com.lings.venera.generated.resources.manage_comic_sources
import com.lings.venera.generated.resources.manage_favorite_folders
import com.lings.venera.generated.resources.manage_special_settings_summary
import com.lings.venera.generated.resources.network
import com.lings.venera.generated.resources.network_and_storage
import com.lings.venera.generated.resources.new_version_available_version
import com.lings.venera.generated.resources.no_content
import com.lings.venera.generated.resources.no_favorite_folders
import com.lings.venera.generated.resources.no_updates
import com.lings.venera.generated.resources.not_configured
import com.lings.venera.generated.resources.not_synced_yet
import com.lings.venera.generated.resources.open_release_page
import com.lings.venera.generated.resources.proxy_dns_downloads_cache_and_local_comic_storage
import com.lings.venera.generated.resources.read_later
import com.lings.venera.generated.resources.reader
import com.lings.venera.generated.resources.reader_settings
import com.lings.venera.generated.resources.reading_modes_page_turning_and_reader_display
import com.lings.venera.generated.resources.reload_sources_and_evaluate_javascript
import com.lings.venera.generated.resources.search
import com.lings.venera.generated.resources.search_all_comic_sources
import com.lings.venera.generated.resources.settings
import com.lings.venera.generated.resources.special_settings
import com.lings.venera.generated.resources.start_exploring_comics
import com.lings.venera.generated.resources.updates_available_count
import com.lings.venera.generated.resources.upload_data
import com.lings.venera.generated.resources.uploading_data
import com.lings.venera.generated.resources.view_and_export_application_logs
import com.lings.venera.i18n.localizedString
import com.lings.venera.model.Comic
import com.lings.venera.model.HistoryItem
import com.lings.venera.settings.HomeMode
import com.lings.venera.settings.HomeSection
import com.lings.venera.settings.explorePageDisplayMode
import com.lings.venera.settings.homeMode
import com.lings.venera.settings.toggleExplorePageDisplayMode
import com.lings.venera.settings.withHomeEdits
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.LocalNavigationPageVisible
import com.lings.venera.ui.LocalVeneraPageBackdrop
import com.lings.venera.ui.LocalVisualEffectsEnabled
import com.lings.venera.ui.LocalWindowBackdropEnabled
import com.lings.venera.ui.VeneraIcons
import com.lings.venera.ui.captureVeneraBackdrop
import com.lings.venera.ui.comicCoverSharedKey
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppImage
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppOverlayPresence
import com.lings.venera.ui.components.AppTabRow
import com.lings.venera.ui.components.AppTopBarActions
import com.lings.venera.ui.components.ComicGridSkeleton
import com.lings.venera.ui.components.ComicShelfEntry
import com.lings.venera.ui.components.GroupedListSkeleton
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.components.rememberSettingsCoroutineScope
import com.lings.venera.ui.navigation.LocalRootNavigationBottomPadding
import com.lings.venera.ui.navigation.withRootNavigationBottomPadding
import com.lings.venera.ui.rememberVeneraBackdrop
import com.lings.venera.ui.sharedComicCoverElement
import com.lings.venera.ui.vector
import com.lings.venera.ui.windowChromeMaterialColor
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AddBookmark
import top.yukonga.miuix.kmp.icon.symbol.Album1
import top.yukonga.miuix.kmp.icon.symbol.Backup
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.Notifications
import top.yukonga.miuix.kmp.icon.symbol.Scan
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Store
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.icon.symbol.Update
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import kotlin.time.Instant
import com.lings.venera.ui.components.VeneraIconButton as IconButton
import com.lings.venera.ui.components.VeneraTopAppBar as TopAppBar

@Composable
private fun RootPageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    isContentScrolled: Boolean? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop =
        rememberVeneraBackdrop(
            enabled = LocalVisualEffectsEnabled.current && LocalNavigationPageVisible.current,
        )
    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .imePadding()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = title,
                backdrop = backdrop,
                isContentScrolled = isContentScrolled,
                actions = actions,
                scrollBehavior = scrollBehavior,
                bottomContent = bottomContent,
            )
        },
        content = { padding ->
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .captureVeneraBackdrop(backdrop),
            ) {
                CompositionLocalProvider(LocalVeneraPageBackdrop provides backdrop) {
                    content(padding)
                }
            }
        },
    )
}

@Composable
fun HomePage(
    container: AppContainer,
    navigate: (AppRoute) -> Unit,
    openComic: (Comic) -> Unit,
    modifier: Modifier = Modifier,
    actions: List<DropdownItem> = emptyList(),
) {
    val initialDashboard = container.homeDashboardSnapshot
    val settings by container.settingsStore.settings.collectAsState()
    val settingsScope = rememberSettingsCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var edits by remember { mutableStateOf(emptyMap<HomeSection, HomeMode>()) }
    val modes = if (editing) settings.homeSectionModes.withHomeEdits(edits) else settings.homeSectionModes
    val continueMode = modes.homeMode(HomeSection.Continue)
    val historyMode = modes.homeMode(HomeSection.History)
    val readLaterMode = modes.homeMode(HomeSection.ReadLater)
    val localMode = modes.homeMode(HomeSection.Local)
    val historyStart = if (continueMode == HomeMode.Hidden) 0 else 1
    val historyLimit = modes.homeHistoryLimit()
    val histories =
        if (historyLimit == 0L) {
            emptyList()
        } else {
            remember(container.database, historyLimit) { container.database.history.recent(historyLimit) }
                .collectAsState(initialDashboard.histories)
                .value
        }
    val historyCount by container.database.history.count
        .collectAsState(initialDashboard.historyCount)
    val readLater =
        if (readLaterMode == HomeMode.Hidden) {
            emptyList()
        } else {
            remember(container.database) { container.database.readLater.recent(HOME_LIBRARY_LIMIT) }
                .collectAsState(initialDashboard.readLater)
                .value
        }
    val readLaterCount by container.database.readLater.count
        .collectAsState(initialDashboard.readLaterCount)
    val localComics =
        if (localMode == HomeMode.Hidden) {
            emptyList()
        } else {
            remember(container.database) { container.database.localComics.recent(HOME_LIBRARY_LIMIT) }
                .collectAsState(initialDashboard.localComics)
                .value
        }
    val localComicCount by container.database.localComics.count
        .collectAsState(initialDashboard.localComicCount)
    val imageFavoriteCount by
        container.database.imageFavorites.count
            .collectAsState(initialDashboard.imageFavoriteCount)
    val followedUpdateCountFlow =
        remember(settings.followUpdatesFolder, settings.followUpdatesFolders, settings.followUpdatesAllFolders) {
            container.database.favorites.followedUpdateCount(settings)
        }
    val followedUpdateCount by followedUpdateCountFlow.collectAsState(initialDashboard.followedUpdateCount)
    val sourceCount by container.database.sources.count
        .collectAsState(initialDashboard.sourceCount)
    val sourceUpdates by container.sourceService.availableUpdates.collectAsState()
    val syncStatus by container.dataSyncService.status.collectAsState()
    val availableAppUpdate by container.appUpdateService.availableUpdate.collectAsState()
    val followUpdatesTask by container.followUpdatesTask.state.collectAsState()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val syncConfigured = settings.webdav.firstOrNull()?.isNotBlank() == true
    val syncSummary =
        when {
            syncStatus.phase == DataSyncPhase.Uploading -> {
                stringResource(Res.string.uploading_data)
            }

            syncStatus.phase == DataSyncPhase.Downloading -> {
                stringResource(Res.string.downloading_data)
            }

            syncStatus.lastError != null -> {
                "${stringResource(Res.string.last_sync_failed)}: ${syncStatus.lastError}"
            }

            syncStatus.lastSyncTime > 0 -> {
                "${stringResource(Res.string.last_synced)}: ${syncStatus.lastSyncTime.formatHomeTime()}"
            }

            else -> {
                stringResource(Res.string.not_synced_yet)
            }
        }
    val followUpdatesBadge =
        when {
            followUpdatesTask.isActive -> followUpdatesTask.progress?.let { "${it.current}/${it.total}" }
            followedUpdateCount > 0L -> stringResource(Res.string.c_updates, followedUpdateCount)
            else -> null
        }
    val shortcuts =
        listOf(
            HomeShortcut(
                title = stringResource(Res.string.follow_updates),
                icon = MiuixIcons.Symbol.Notifications.vector,
                badge = followUpdatesBadge,
                highlighted = followedUpdateCount > 0L || followUpdatesTask.isActive,
                onClick = { navigate(AppRoute.FollowUpdates) },
            ),
            HomeShortcut(
                title = stringResource(Res.string.history),
                icon = VeneraIcons.History,
                badge = historyCount.takeIf { it > 0 }?.toString(),
                onClick = { navigate(AppRoute.History) },
            ),
            HomeShortcut(
                title = stringResource(Res.string.download),
                icon = MiuixIcons.Symbol.Download.vector,
                onClick = { navigate(AppRoute.Downloads) },
            ),
            HomeShortcut(
                title = stringResource(Res.string.local_comics),
                icon = MiuixIcons.Symbol.Folder.vector,
                badge = localComicCount.takeIf { it > 0 }?.toString(),
                onClick = { navigate(AppRoute.LocalComics) },
            ),
            HomeShortcut(
                title = stringResource(Res.string.read_later),
                icon = MiuixIcons.Symbol.AddBookmark.vector,
                badge = readLaterCount.takeIf { it > 0 }?.toString(),
                onClick = { navigate(AppRoute.ReadLater) },
            ),
            HomeShortcut(
                title = stringResource(Res.string.image_favorites),
                icon = MiuixIcons.Symbol.Image.vector,
                badge = imageFavoriteCount.takeIf { it > 0 }?.toString(),
                onClick = { navigate(AppRoute.ImageFavorites) },
            ),
            HomeShortcut(
                title = stringResource(Res.string.collections_title),
                icon = MiuixIcons.Symbol.Album1.vector,
                badge =
                    settings.comicCollections.size
                        .takeIf { it > 0 }
                        ?.toString(),
                onClick = { navigate(AppRoute.Collections) },
            ),
            HomeShortcut(
                title = stringResource(Res.string.comic_source),
                icon = MiuixIcons.Symbol.Store.vector,
                badge = sourceCount.takeIf { it > 0 }?.toString(),
                onClick = { navigate(AppRoute.Sources) },
            ),
        )
    RootPageScaffold(
        title = stringResource(Res.string.home),
        modifier = modifier,
        isContentScrolled = listState.canScrollBackward,
        actions = {
            val edit =
                appMenuItem(stringResource(Res.string.edit_home), MiuixIcons.Symbol.Tune.vector) {
                    edits = emptyMap()
                    editing = true
                }
            AppTopBarActions(actions = listOf(edit) + actions)
        },
    ) { padding ->
        val gutter = Modifier.padding(horizontal = 16.dp)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = 24.dp,
                ).withRootNavigationBottomPadding(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            availableAppUpdate?.let { update ->
                item(key = "home-app-update") {
                    HomeNotice(
                        title = stringResource(Res.string.new_version_available_version, update.version),
                        summary = update.name,
                        modifier = gutter,
                        onClick = { container.platformServices.openUrl(update.releaseUrl) },
                    )
                }
            }
            if (sourceUpdates.isNotEmpty()) {
                item(key = "home-source-updates") {
                    HomeNotice(
                        title = stringResource(Res.string.updates_available_count, sourceUpdates.size),
                        summary = stringResource(Res.string.comic_source),
                        modifier = gutter,
                        onClick = { navigate(AppRoute.Sources) },
                    )
                }
            }
            if (
                shouldShowHomeGettingStarted(
                    hasHistory = historyCount > 0L,
                    hasLocalComics = localComicCount > 0L,
                    hasReadLater = readLaterCount > 0L,
                )
            ) {
                item(key = "home-start-reading") {
                    HomeGettingStarted(
                        needsSource = sourceCount == 0L,
                        modifier = gutter,
                        onClick = {
                            navigate(if (sourceCount == 0L) AppRoute.Sources else AppRoute.Search())
                        },
                    )
                }
            }
            item(key = "home-lead") {
                HomeLead(
                    latest = histories.firstOrNull()?.takeUnless { continueMode == HomeMode.Hidden },
                    showCover = continueMode == HomeMode.Covers,
                    shortcuts = shortcuts,
                    modifier = gutter,
                    onContinueReading = { item -> openComic(item.toComic()) },
                )
            }
            if (historyMode != HomeMode.Hidden && histories.size > historyStart) {
                item(key = "home-history") {
                    HomeShelf(
                        mode = historyMode,
                        title = stringResource(Res.string.history),
                        scale = settings.comicTileScale,
                        onSeeAll = { navigate(AppRoute.History) },
                        entries =
                            histories.drop(historyStart).map { item ->
                                ComicShelfEntry(
                                    comic = item.toComic(),
                                    caption = homeReadingProgress(item.pageIndex, item.maxPage),
                                    progress = homeReadingFraction(item.pageIndex, item.maxPage),
                                    onClick = { openComic(item.toComic()) },
                                )
                            },
                    )
                }
            }
            if (readLaterMode != HomeMode.Hidden && readLater.isNotEmpty()) {
                item(key = "home-read-later") {
                    HomeShelf(
                        mode = readLaterMode,
                        title = stringResource(Res.string.read_later),
                        scale = settings.comicTileScale,
                        onSeeAll = { navigate(AppRoute.ReadLater) },
                        entries =
                            readLater.map { item ->
                                val comic =
                                    Comic(
                                        id = item.comicId,
                                        sourceKey = item.sourceKey,
                                        title = item.title,
                                        cover = item.cover,
                                        subtitle = item.subtitle.orEmpty(),
                                    )
                                ComicShelfEntry(comic = comic, onClick = { openComic(comic) })
                            },
                    )
                }
            }
            if (localMode != HomeMode.Hidden && localComics.isNotEmpty()) {
                item(key = "home-local-comics") {
                    HomeShelf(
                        mode = localMode,
                        title = stringResource(Res.string.local_comics),
                        scale = settings.comicTileScale,
                        onSeeAll = { navigate(AppRoute.LocalComics) },
                        entries =
                            localComics.map { comic ->
                                ComicShelfEntry(
                                    comic =
                                        Comic(
                                            id = comic.comicId,
                                            sourceKey = comic.sourceKey,
                                            title = comic.title,
                                            cover = container.localLibrary.cover(comic).toString(),
                                            subtitle = comic.subtitle,
                                            tags = comic.tags,
                                        ),
                                    onClick = { navigate(AppRoute.LocalDetails(comic)) },
                                )
                            },
                    )
                }
            }
            if (syncConfigured) {
                item(key = "home-sync") {
                    HomeSyncCard(
                        summary = syncSummary,
                        enabled = syncStatus.phase == DataSyncPhase.Idle,
                        modifier = gutter,
                        onClick = { navigate(AppRoute.Backup) },
                        onUpload = { scope.launch { container.dataSyncService.upload() } },
                        onDownload = { scope.launch { container.dataSyncService.download() } },
                    )
                }
            }
        }
    }
    AppOverlayPresence(editing) { visible ->
        HomeSectionsSheet(
            show = visible,
            modes = modes,
            saving = saving,
            onEdit = { section, mode -> edits = edits + (section to mode) },
            onReset = { edits = HomeSection.entries.associateWith { HomeMode.Covers } },
            onDismiss = { if (!saving) editing = false },
            onConfirm = {
                if (!saving) {
                    saving = true
                    val changes = edits
                    settingsScope.launch {
                        try {
                            container.settingsStore.update {
                                it.copy(homeSectionModes = it.homeSectionModes.withHomeEdits(changes))
                            }
                            editing = false
                        } finally {
                            saving = false
                        }
                    }
                }
            },
        )
    }
}

private fun HistoryItem.toComic(): Comic =
    Comic(
        id = comicId,
        sourceKey = sourceKey,
        title = title,
        cover = cover,
        subtitle = subtitle.orEmpty(),
    )

internal fun shouldShowHomeGettingStarted(
    hasHistory: Boolean,
    hasLocalComics: Boolean,
    hasReadLater: Boolean,
): Boolean = !hasHistory && !hasLocalComics && !hasReadLater

internal fun homeReadingProgress(pageIndex: Int, maxPage: Int?): String? =
    maxPage?.takeIf { it > 0 }?.let { total -> "${(pageIndex.toLong() + 1).coerceIn(1L, total.toLong())} / $total" }

internal fun homeReadingFraction(pageIndex: Int, maxPage: Int?): Float? =
    maxPage?.takeIf { it > 0 }?.let { total ->
        ((pageIndex.toLong() + 1).coerceIn(1L, total.toLong()).toFloat() / total)
    }

/** The one thing most people open the app for, so it leads the page and carries the cover's color. */
@Composable
private fun ContinueReadingCard(
    item: HistoryItem,
    showCover: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val progress = homeReadingFraction(item.pageIndex, item.maxPage)
    val progressLabel = homeReadingProgress(item.pageIndex, item.maxPage)
    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        insideMargin = PaddingValues(0.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onClick,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (showCover && LocalVisualEffectsEnabled.current) {
                AppImage(
                    model = item.cover,
                    sourceKey = item.sourceKey,
                    comicId = item.comicId,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize().blur(40.dp),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    modifier =
                        Modifier
                            .matchParentSize()
                            .background(MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.78F)),
                )
            }
            Row(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showCover) {
                    AppImage(
                        model = item.cover,
                        sourceKey = item.sourceKey,
                        comicId = item.comicId,
                        contentDescription = item.title,
                        modifier =
                            Modifier
                                .width(84.dp)
                                .aspectRatio(0.7F)
                                .clip(RoundedCornerShape(12.dp))
                                .sharedComicCoverElement(comicCoverSharedKey(item.key)),
                        contentScale = ContentScale.Crop,
                    )
                }
                Column(modifier = Modifier.weight(1F)) {
                    Text(
                        text = stringResource(Res.string.continue_reading),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = item.title,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MiuixTheme.textStyles.title4,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    item.subtitle?.takeIf(String::isNotBlank)?.let { subtitle ->
                        Text(
                            text = subtitle,
                            modifier = Modifier.padding(top = 2.dp),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (progress != null && progressLabel != null) {
                        Row(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LinearProgressIndicator(progress = progress, modifier = Modifier.weight(1F))
                            Text(
                                text = progressLabel,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Side by side once the page is wide enough, because a stretched reading card only adds empty space. */
@Composable
private fun HomeLead(
    latest: HistoryItem?,
    showCover: Boolean,
    shortcuts: List<HomeShortcut>,
    modifier: Modifier = Modifier,
    onContinueReading: (HistoryItem) -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale
        val stackedColumns = homeShortcutColumnCount(maxWidth, fontScale)
        if (latest != null && maxWidth >= HOME_LEAD_SPLIT_MIN_WIDTH * fontScale.coerceAtLeast(1F)) {
            // Measure the actual shortcut labels and badges first. A fixed grid
            // height clips the last row on some font families and display scales.
            Layout(
                modifier = Modifier.fillMaxWidth(),
                content = {
                    ContinueReadingCard(item = latest, showCover = showCover, onClick = { onContinueReading(latest) })
                    HomeShortcutGrid(shortcuts = shortcuts, columns = 4)
                },
            ) { children, constraints ->
                val gap = 12.dp.roundToPx()
                val gridWidth = (constraints.maxWidth - gap) / 2
                val grid =
                    children[1].measure(
                        Constraints(
                            minWidth = gridWidth,
                            maxWidth = gridWidth,
                            minHeight = (HOME_LEAD_SPLIT_HEIGHT * fontScale.coerceAtLeast(1F)).roundToPx(),
                        ),
                    )
                val lead = children[0].measure(Constraints.fixed(constraints.maxWidth - gridWidth - gap, grid.height))
                layout(constraints.maxWidth, grid.height) {
                    lead.placeRelative(0, 0)
                    grid.placeRelative(lead.width + gap, 0)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                latest?.let { item ->
                    ContinueReadingCard(item = item, showCover = showCover, onClick = { onContinueReading(item) })
                }
                HomeShortcutGrid(
                    shortcuts = shortcuts,
                    columns = stackedColumns,
                )
            }
        }
    }
}

private val HOME_LEAD_SPLIT_MIN_WIDTH = 720.dp
private val HOME_LEAD_SPLIT_HEIGHT = 168.dp

private data class HomeShortcut(
    val title: String,
    val icon: ImageVector,
    val badge: String? = null,
    val highlighted: Boolean = false,
    val onClick: () -> Unit,
)

internal fun homeShortcutColumnCount(availableWidth: Dp, fontScale: Float): Int {
    val minimumWidth = 72.dp * fontScale.coerceAtLeast(1F)
    return when {
        availableWidth >= minimumWidth * 8 -> 8
        availableWidth >= minimumWidth * 4 -> 4
        else -> 2
    }
}

@Composable
private fun HomeShortcutGrid(
    shortcuts: List<HomeShortcut>,
    columns: Int,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(vertical = 4.dp)) {
        shortcuts.chunked(columns).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                row.forEach { shortcut ->
                    Column(
                        modifier =
                            Modifier
                                .weight(1F)
                                .fillMaxHeight()
                                .heightIn(min = 72.dp)
                                .clickable(role = Role.Button, onClick = shortcut.onClick)
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = shortcut.icon,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint =
                                if (shortcut.highlighted) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.onSurface
                                },
                        )
                        Text(
                            text = shortcut.title,
                            modifier = Modifier.padding(top = 6.dp),
                            style = MiuixTheme.textStyles.footnote1,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        shortcut.badge?.let { badge ->
                            Text(
                                text = badge,
                                style = MiuixTheme.textStyles.footnote2,
                                color =
                                    if (shortcut.highlighted) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    },
                                maxLines = 1,
                            )
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1F)) }
            }
        }
    }
}

@Composable
private fun HomeNotice(
    title: String,
    summary: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        ArrowPreference(title = title, summary = summary, onClick = onClick)
    }
}

@Composable
private fun HomeGettingStarted(
    needsSource: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth(), cornerRadius = 24.dp, insideMargin = PaddingValues(20.dp)) {
        Text(
            text = stringResource(Res.string.start_exploring_comics),
            style = MiuixTheme.textStyles.title4,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text =
                stringResource(
                    if (needsSource) {
                        Res.string.install_a_comic_source_then_start_from_explore_or_search
                    } else {
                        Res.string.search_all_comic_sources
                    },
                ),
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        AppInlineAction(
            text = stringResource(if (needsSource) Res.string.add_comic_source else Res.string.search),
            tone = AppActionTone.Primary,
            onClick = onClick,
        )
    }
}

@Composable
private fun HomeSyncCard(
    summary: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onUpload: () -> Unit,
    onDownload: () -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        BasicComponent(
            title = stringResource(Res.string.data_sync),
            summary = summary,
            onClick = onClick,
            endActions = {
                IconButton(enabled = enabled, onClick = onUpload) {
                    Icon(
                        imageVector = VeneraIcons.Upload,
                        contentDescription = stringResource(Res.string.upload_data),
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(enabled = enabled, onClick = onDownload) {
                    Icon(
                        imageVector = VeneraIcons.Download,
                        contentDescription = stringResource(Res.string.download_data),
                        modifier = Modifier.size(24.dp),
                    )
                }
            },
        )
    }
}

private fun Long.formatHomeTime(): String =
    runCatching {
        Instant
            .fromEpochMilliseconds(this)
            .toLocalDateTime(TimeZoneContext.System.currentTimeZone())
            .let { time ->
                val minute = time.minute.toString().padStart(2, '0')
                "${time.month.number}-${time.day} ${time.hour}:$minute"
            }
    }.getOrDefault(toString())

@Composable
fun ExploreRootPage(
    container: AppContainer,
    navigate: (AppRoute) -> Unit,
    openComic: (Comic) -> Unit,
    modifier: Modifier = Modifier,
    categoriesOnly: Boolean = false,
) {
    val sources by container.sourceService.sources.collectAsState()
    val sourcesReady by container.sourcesReady.collectAsState()
    val settings by container.settingsStore.settings.collectAsState()
    val navigationPageVisible = LocalNavigationPageVisible.current
    val enabled = remember(sources) { sources.filter { it.enabled } }
    val selectedExplore = remember(settings.explorePages) { settings.explorePages.storedStringList() }
    val selectedCategories = remember(settings.categories) { settings.categories.storedStringList() }
    val defaultExploreTitle = stringResource(Res.string.explore)
    val tabs =
        remember(enabled, selectedExplore, selectedCategories, categoriesOnly, defaultExploreTitle) {
            val showAllExplore = selectedExplore.isEmpty()
            val showAllCategories = selectedCategories.isEmpty()
            if (categoriesOnly) {
                enabled
                    .filter { source ->
                        (source.hasCategories || source.hasRanking) &&
                            (showAllCategories || source.key in selectedCategories)
                    }.let { visibleSources ->
                        if (showAllCategories) {
                            visibleSources
                        } else {
                            visibleSources.sortedBy { source -> selectedCategories.configuredIndex(source.key) }
                        }
                    }.map { source ->
                        BrowserTab.Categories(
                            sourceKey = source.key,
                            label = source.name,
                        )
                    }
            } else {
                val visiblePages =
                    enabled
                        .flatMap { source ->
                            source.explorePages
                                .filter { page ->
                                    showAllExplore ||
                                        "${source.key}:${page.index}" in selectedExplore ||
                                        page.title in selectedExplore
                                }.map { page -> source to page }
                        }.let { pages ->
                            if (showAllExplore) {
                                pages
                            } else {
                                pages.sortedBy { (source, page) ->
                                    selectedExplore.configuredIndex("${source.key}:${page.index}", page.title)
                                }
                            }
                        }
                val titleCounts = visiblePages.groupingBy { (_, page) -> page.title }.eachCount()
                visiblePages.map { (source, page) ->
                    val title = page.title.ifBlank { defaultExploreTitle }
                    BrowserTab.Explore(
                        sourceKey = source.key,
                        pageIndex = page.index,
                        title = title,
                        label = if ((titleCounts[page.title] ?: 0) > 1) "${source.name} · $title" else title,
                    )
                }
            }
        }
    val pagerTabs = rememberUpdatedState(tabs)
    val pagerState = rememberPagerState(pageCount = { pagerTabs.value.size })
    val scope = rememberCoroutineScope()
    val exploreStates = remember { mutableMapOf<String, ExplorePageState>() }
    val pageScrollStates = remember { mutableStateMapOf<String, Boolean>() }
    val displayModeSupport = remember { mutableStateMapOf<String, Boolean>() }
    val selectedTab = tabs.getOrNull(pagerState.currentPage)
    val selectedExploreDisplayMode =
        (selectedTab as? BrowserTab.Explore)?.let { tab ->
            settings.explorePageDisplayMode(tab.sourceKey, tab.pageIndex)
        } ?: settings.comicDisplayMode
    LaunchedEffect(tabs.size) {
        if (tabs.isNotEmpty() && pagerState.currentPage > tabs.lastIndex) {
            pagerState.scrollToPage(tabs.lastIndex)
        }
    }
    RootPageScaffold(
        title = localizedString(if (categoriesOnly) "Categories" else "Explore"),
        modifier = modifier,
        isContentScrolled = selectedTab?.let { pageScrollStates[it.stableKey] } ?: false,
        actions = {
            AppTopBarActions(
                actions =
                    buildList {
                        if (selectedTab is BrowserTab.Explore && displayModeSupport[selectedTab.stableKey] == true) {
                            add(
                                appMenuItem(
                                    text =
                                        localizedString(
                                            if (selectedExploreDisplayMode ==
                                                "detailed"
                                            ) {
                                                "Brief"
                                            } else {
                                                "Detailed"
                                            },
                                        ),
                                    icon =
                                        if (selectedExploreDisplayMode ==
                                            "detailed"
                                        ) {
                                            MiuixIcons.Symbol.GridView.vector
                                        } else {
                                            MiuixIcons.Symbol.ListView.vector
                                        },
                                    onClick = {
                                        scope.launch {
                                            container.settingsStore.update { current ->
                                                current.toggleExplorePageDisplayMode(
                                                    selectedTab.sourceKey,
                                                    selectedTab.pageIndex,
                                                )
                                            }
                                        }
                                    },
                                ),
                            )
                        }
                    },
            )
        },
        bottomContent = {
            if (tabs.isNotEmpty()) {
                AppTabRow(
                    tabs = tabs.map(BrowserTab::label),
                    selectedTabIndex = pagerState.currentPage.coerceAtMost(tabs.lastIndex),
                    onTabSelected = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
                    modifier = Modifier.fillMaxWidth(),
                    edgePadding = GlassTopAppBarDefaults.HorizontalPadding,
                )
            }
        },
    ) { padding ->
        if (tabs.isEmpty()) {
            if (!sourcesReady) {
                if (categoriesOnly) {
                    GroupedListSkeleton(
                        modifier = Modifier.padding(top = padding.calculateTopPadding()),
                    )
                } else {
                    ComicGridSkeleton(
                        modifier = Modifier.padding(top = padding.calculateTopPadding()),
                        displayMode = settings.comicDisplayMode,
                    )
                }
                return@RootPageScaffold
            }
            MessageState(
                title = stringResource(Res.string.no_content),
                message =
                    stringResource(
                        Res.string.explore_pages_categories_and_rankings_appear_here_after_a_source_is_installed,
                    ),
                modifier = Modifier.padding(top = padding.calculateTopPadding()),
                action = {
                    AppInlineAction(
                        text = stringResource(Res.string.manage_comic_sources),
                        tone = AppActionTone.Primary,
                        onClick = { navigate(AppRoute.Sources) },
                    )
                },
            )
            return@RootPageScaffold
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 0,
            key = { index -> pagerTabs.value.getOrNull(index)?.stableKey ?: index },
        ) { index ->
            when (val tab = pagerTabs.value.getOrNull(index) ?: return@HorizontalPager) {
                is BrowserTab.Explore -> {
                    val retainedState =
                        remember(tab.stableKey) {
                            exploreStates.getOrPut(tab.stableKey) { ExplorePageState() }
                        }
                    ExplorePage(
                        container = container,
                        route = AppRoute.Explore(tab.sourceKey, tab.pageIndex, tab.title),
                        onBack = null,
                        openComic = openComic,
                        navigate = navigate,
                        retainedState = retainedState,
                        rootPadding = padding,
                        onContentScrolledChange = { pageScrollStates[tab.stableKey] = it },
                        active =
                            isBrowserTabActive(
                                navigationPageVisible = navigationPageVisible,
                                tabIndex = index,
                                settledPage = pagerState.settledPage,
                                scrollInProgress = pagerState.isScrollInProgress,
                            ),
                        onDisplayModeSupportChanged = { supported ->
                            displayModeSupport[tab.stableKey] = supported
                        },
                    )
                }

                is BrowserTab.Categories -> {
                    CategoriesPage(
                        container = container,
                        sourceKey = tab.sourceKey,
                        onBack = null,
                        navigate = navigate,
                        rootPadding = padding,
                        onContentScrolledChange = { pageScrollStates[tab.stableKey] = it },
                        active =
                            isBrowserTabActive(
                                navigationPageVisible = navigationPageVisible,
                                tabIndex = index,
                                settledPage = pagerState.settledPage,
                                scrollInProgress = pagerState.isScrollInProgress,
                            ),
                    )
                }
            }
        }
    }
}

internal fun isBrowserTabActive(
    navigationPageVisible: Boolean,
    tabIndex: Int,
    settledPage: Int,
    scrollInProgress: Boolean,
): Boolean = navigationPageVisible && !scrollInProgress && tabIndex == settledPage

private sealed interface BrowserTab {
    val label: String
    val stableKey: String
    val sourceKey: String

    data class Explore(
        override val sourceKey: String,
        val pageIndex: Int,
        val title: String,
        override val label: String,
    ) : BrowserTab {
        override val stableKey = "explore:$sourceKey:$pageIndex"
    }

    data class Categories(
        override val sourceKey: String,
        override val label: String,
    ) : BrowserTab {
        override val stableKey = "categories:$sourceKey"
    }
}

private sealed interface FavoriteLocation {
    val stableKey: String
    val label: String
    val itemCount: Long?

    data class Local(
        val folderName: String,
        override val label: String,
        override val itemCount: Long,
    ) : FavoriteLocation {
        override val stableKey: String = "local:$folderName"
    }

    data class Network(
        val sourceKey: String,
        override val label: String,
    ) : FavoriteLocation {
        override val stableKey: String = "network:$sourceKey"
        override val itemCount: Long? = null
    }
}

@Composable
private fun FavoriteLocationContent(
    container: AppContainer,
    location: FavoriteLocation?,
    navigate: (AppRoute) -> Unit,
    onLocalFolderRenamed: (String) -> Unit,
    modifier: Modifier = Modifier,
    locationBar: @Composable () -> Unit = {},
) {
    when (location) {
        is FavoriteLocation.Local -> {
            FavoriteFolderPage(
                container = container,
                folderName = location.folderName,
                onBack = {},
                navigate = navigate,
                onFolderRenamed = onLocalFolderRenamed,
                modifier = modifier,
                navigation = null,
                locationBar = locationBar,
                rootTitle = stringResource(Res.string.favorites),
            )
        }

        is FavoriteLocation.Network -> {
            NetworkFavoritesPage(
                container = container,
                route =
                    AppRoute.NetworkFavorites(
                        sourceKey = location.sourceKey,
                        title = location.label,
                    ),
                onBack = {},
                openComic = { comic -> navigate(AppRoute.Details(comic)) },
                modifier = modifier,
                navigation = null,
                locationBar = locationBar,
                rootTitle = stringResource(Res.string.favorites),
            )
        }

        null -> {
            PageScaffold(
                title = stringResource(Res.string.favorites),
                onBack = {},
                modifier = modifier,
                largeTopBar = true,
                navigation = null,
                actions = {
                    AppTopBarActions(
                        menuEntries =
                            listOf(
                                DropdownEntry(
                                    items =
                                        listOf(
                                            appMenuItem(
                                                text = stringResource(Res.string.manage_favorite_folders),
                                                icon = MiuixIcons.Symbol.Folder.vector,
                                                onClick = { navigate(AppRoute.FavoriteFolders) },
                                            ),
                                        ),
                                ),
                            ),
                    )
                },
            ) { padding ->
                MessageState(
                    title = stringResource(Res.string.no_favorite_folders),
                    message = stringResource(Res.string.create_a_folder_and_add_comics_from_the_comic_details_page),
                    modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                )
            }
        }
    }
}

@Composable
fun LibraryPage(
    container: AppContainer,
    navigate: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sources by container.sourceService.sources.collectAsState()
    val settings by container.settingsStore.settings.collectAsState()
    val implicitData by container.implicitDataStore.data.collectAsState()
    val favoriteItemCount by container.database.favorites.distinctItemCount
        .collectAsState(0L)
    val folders by container.database.favorites.folders
        .collectAsState(emptyList())
    val selectedNetworkFavorites = settings.favorites.storedStringList()
    val networkFavoriteSources =
        sources
            .filter {
                it.enabled && it.hasFavorites &&
                    (selectedNetworkFavorites.isEmpty() || it.key in selectedNetworkFavorites)
            }.let { visibleSources ->
                if (selectedNetworkFavorites.isEmpty()) {
                    visibleSources
                } else {
                    visibleSources.sortedBy { source -> selectedNetworkFavorites.configuredIndex(source.key) }
                }
            }.distinctBy { source -> source.key }
    val scope = rememberCoroutineScope()
    val localLocations =
        buildList {
            add(
                FavoriteLocation.Local(
                    folderName = ALL_FAVORITES_FOLDER,
                    label = stringResource(Res.string.all),
                    itemCount = favoriteItemCount,
                ),
            )
            folders.forEach { folder ->
                add(
                    FavoriteLocation.Local(
                        folderName = folder.name,
                        label = folder.name,
                        itemCount = folder.itemCount,
                    ),
                )
            }
        }
    val networkLocations =
        networkFavoriteSources.map { source -> FavoriteLocation.Network(source.key, source.name) }
    val locations =
        if (settings.localFavoritesFirst) {
            localLocations + networkLocations
        } else {
            networkLocations + localLocations
        }
    val locationKeys = locations.map(FavoriteLocation::stableKey)
    var selectedLocationKey by remember { mutableStateOf<String?>(null) }
    var locationSelectedByUser by remember { mutableStateOf(false) }
    val rememberedLocationKey = implicitData[FAVORITE_ROOT_SELECTION_KEY].favoriteLocationKey()
    LaunchedEffect(locationKeys, rememberedLocationKey) {
        selectedLocationKey =
            resolveFavoriteLocationSelection(
                currentKey = selectedLocationKey,
                rememberedKey = rememberedLocationKey,
                availableKeys = locationKeys,
                selectedByUser = locationSelectedByUser,
            )
    }
    val selectedLocation =
        locations.firstOrNull { location -> location.stableKey == selectedLocationKey }
            ?: locations.firstOrNull()

    fun selectLocationKey(stableKey: String) {
        locationSelectedByUser = true
        selectedLocationKey = stableKey
        scope.launch {
            container.implicitDataStore.put(
                FAVORITE_ROOT_SELECTION_KEY,
                JsonPrimitive(stableKey),
            )
        }
    }

    fun selectLocation(location: FavoriteLocation) = selectLocationKey(location.stableKey)

    fun selectRenamedLocalFolder(folderName: String) = selectLocationKey("local:$folderName")

    FavoriteLocationContent(
        container = container,
        location = selectedLocation,
        navigate = navigate,
        onLocalFolderRenamed = ::selectRenamedLocalFolder,
        locationBar = {
            if (locations.size > 1) {
                AppTabRow(
                    tabs = locations.map(FavoriteLocation::label),
                    selectedTabIndex = locations.indexOf(selectedLocation).coerceAtLeast(0),
                    onTabSelected = { index -> selectLocation(locations[index]) },
                    modifier = Modifier.fillMaxWidth(),
                    edgePadding = GlassTopAppBarDefaults.HorizontalPadding,
                )
            }
        },
        modifier = modifier.fillMaxSize(),
    )
}

private fun List<JsonElement>.storedStringList(): List<String> =
    mapNotNull { value -> (value as? JsonPrimitive)?.contentOrNull }
        .distinct()

private fun List<String>.configuredIndex(
    key: String,
    legacyKey: String = key,
): Int {
    val stableIndex = indexOf(key)
    if (stableIndex >= 0) return stableIndex
    val legacyIndex = indexOf(legacyKey)
    return legacyIndex.takeIf { index -> index >= 0 } ?: Int.MAX_VALUE
}

internal fun JsonElement?.favoriteLocationKey(): String? {
    val value = this ?: return null
    if (value is JsonPrimitive) return value.contentOrNull
    val objectValue = value as? JsonObject ?: return null
    val name = (objectValue["name"] as? JsonPrimitive)?.contentOrNull ?: return null
    val isNetwork =
        (objectValue["isNetwork"] as? JsonPrimitive)?.let { primitive ->
            primitive.booleanOrNull ?: primitive.contentOrNull?.toBooleanStrictOrNull()
        } == true
    return if (isNetwork) "network:$name" else "local:$name"
}

internal fun resolveFavoriteLocationSelection(
    currentKey: String?,
    rememberedKey: String?,
    availableKeys: List<String>,
    selectedByUser: Boolean,
): String? =
    when {
        !selectedByUser && rememberedKey != null && rememberedKey in availableKeys -> rememberedKey
        currentKey != null && currentKey in availableKeys -> currentKey
        else -> availableKeys.firstOrNull()
    }

private const val FAVORITE_ROOT_SELECTION_KEY = "favoriteFolder"

@Composable
fun SettingsPage(
    container: AppContainer,
    navigate: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val listState = rememberLazyListState()
    val resultsState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    val terms = remember(query) { settingTerms(query) }
    val searching = terms.isNotEmpty()
    val activeList = if (searching) resultsState else listState
    val index = if (searching) rememberSettingsIndex(settings, container.platformServices) else null
    val matches = remember(index, terms) { index?.matchingSettings(terms) }

    fun open(result: SettingResult) {
        focusManager.clearFocus()
        navigate(result.route)
    }

    val searchBar: @Composable () -> Unit = {
        SettingsSearchField(
            query = query,
            onChange = {
                if (it != query) resultsState.requestScrollToItem(0)
                query = it
            },
            onSubmit = { matches?.firstOrNull()?.let(::open) },
        )
    }
    val groups: @Composable (PaddingValues) -> Unit = { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = maxOf(padding.calculateBottomPadding(), LocalRootNavigationBottomPadding.current) + 16.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SettingsGroup {
                    SettingsEntry(
                        title = stringResource(Res.string.comic_source),
                        summary = stringResource(Res.string.add_update_and_manage_comic_sources),
                        icon = MiuixIcons.Symbol.Store.vector,
                        onClick = { navigate(AppRoute.Sources) },
                    )
                    SettingsEntry(
                        title = stringResource(Res.string.content_and_favorites),
                        summary = stringResource(Res.string.explore_search_and_local_favorites),
                        icon = MiuixIcons.Symbol.Favorites.vector,
                        onClick = { navigate(AppRoute.ContentSettings) },
                    )
                }
            }
            item {
                SettingsGroup {
                    SettingsEntry(
                        title = stringResource(Res.string.reader_settings),
                        summary = stringResource(Res.string.reading_modes_page_turning_and_reader_display),
                        icon = VeneraIcons.Book,
                        onClick = { navigate(AppRoute.ReaderSettings) },
                    )
                    SettingsEntry(
                        title = stringResource(Res.string.special_settings),
                        summary = stringResource(Res.string.manage_special_settings_summary),
                        icon = MiuixIcons.Symbol.Tune.vector,
                        onClick = { navigate(AppRoute.SpecialReaderSettings) },
                    )
                }
            }
            item {
                SettingsGroup {
                    val activeColor =
                        localizedString(
                            activeThemeColorTranslationKey(
                                color = settings.color,
                                dynamicColorEnabled = settings.dynamicColorEnabled,
                                supportsDynamicColors = container.platformServices.supportsDynamicColors,
                            ),
                        )
                    SettingsEntry(
                        title = stringResource(Res.string.appearance),
                        summary =
                            "${localizedString(settings.themeMode.replaceFirstChar(Char::uppercase))} · " +
                                activeColor,
                        icon = MiuixIcons.Symbol.Theme.vector,
                        onClick = { navigate(AppRoute.AppearanceSettings) },
                    )
                    SettingsEntry(
                        title = stringResource(Res.string.application_settings),
                        summary = stringResource(Res.string.language_initial_page_and_automatic_history_cleanup),
                        icon = MiuixIcons.Symbol.Settings.vector,
                        onClick = { navigate(AppRoute.GeneralSettings) },
                    )
                    SettingsEntry(
                        title = stringResource(Res.string.application_lock),
                        summary =
                            if (settings.authorizationRequired) {
                                stringResource(Res.string.enabled_with_system_authentication_and_pin_fallback)
                            } else {
                                stringResource(Res.string.disabled_set_a_pin_to_enable)
                            },
                        icon = MiuixIcons.Symbol.Lock.vector,
                        onClick = { navigate(AppRoute.AppLock) },
                    )
                }
            }
            item {
                SettingsGroup {
                    SettingsEntry(
                        title = stringResource(Res.string.backup_and_webdav),
                        summary =
                            stringResource(
                                Res.string.app_data_import_export_data_sync_and_comic_archive_backup,
                            ),
                        icon = MiuixIcons.Symbol.Backup.vector,
                        onClick = { navigate(AppRoute.Backup) },
                    )
                    SettingsEntry(
                        title = stringResource(Res.string.network_and_storage),
                        summary = stringResource(Res.string.proxy_dns_downloads_cache_and_local_comic_storage),
                        icon = MiuixIcons.Symbol.Link.vector,
                        onClick = { navigate(AppRoute.NetworkSettings) },
                    )
                }
            }
            item {
                SettingsGroup {
                    SettingsEntry(
                        title = stringResource(Res.string.logs),
                        icon = MiuixIcons.Symbol.Notes.vector,
                        onClick = { navigate(AppRoute.Logs) },
                    )
                    SettingsEntry(
                        title = stringResource(Res.string.debug),
                        icon = MiuixIcons.Symbol.Scan.vector,
                        onClick = { navigate(AppRoute.Debug) },
                    )
                    SettingsEntry(
                        title = stringResource(Res.string.about),
                        summary = container.platformServices.versionName,
                        icon = MiuixIcons.Symbol.Info.vector,
                        onClick = { navigate(AppRoute.About) },
                    )
                }
            }
        }
    }
    val content: @Composable (PaddingValues) -> Unit = { padding ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = SettingsColumnWidth).fillMaxWidth()) {
                if (searching) {
                    SettingsSearchResults(matches, terms, resultsState, padding, ::open)
                } else {
                    groups(padding)
                }
            }
        }
    }
    if (onBack == null) {
        RootPageScaffold(
            title = stringResource(Res.string.settings),
            modifier = modifier,
            isContentScrolled = activeList.canScrollBackward,
            bottomContent = searchBar,
            content = content,
        )
    } else {
        PageScaffold(
            title = stringResource(Res.string.settings),
            isContentScrolled = activeList.canScrollBackward,
            onBack = onBack,
            modifier = modifier,
            largeTopBar = true,
            bottomContent = searchBar,
            content = content,
        )
    }
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp), content = content)
}

@Composable
private fun SettingsEntryIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.padding(end = 14.dp).size(24.dp),
        tint = MiuixTheme.colorScheme.onSurface,
    )
}

@Composable
private fun SettingsEntry(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    summary: String? = null,
) {
    ArrowPreference(
        title = title,
        summary = summary,
        startAction = { SettingsEntryIcon(icon) },
        onClick = onClick,
    )
}

internal fun activeThemeColorTranslationKey(
    color: String,
    dynamicColorEnabled: Boolean,
    supportsDynamicColors: Boolean,
): String {
    if (dynamicColorEnabled && supportsDynamicColors) return "Dynamic color"
    return when (color.lowercase()) {
        "system", "blue" -> "Blue"
        "red" -> "Red"
        "pink" -> "Pink"
        "purple" -> "Purple"
        "green" -> "Green"
        "orange" -> "Orange"
        else -> "Default"
    }
}
