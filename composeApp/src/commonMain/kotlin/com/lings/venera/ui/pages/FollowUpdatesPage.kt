package com.lings.venera.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.data.FollowUpdateScope
import com.lings.venera.data.FollowUpdatesTaskPhase
import com.lings.venera.data.FollowUpdatesTaskState
import com.lings.venera.data.followUpdateIntervalHours
import com.lings.venera.data.followUpdateScope
import com.lings.venera.data.followedItems
import com.lings.venera.data.isUnavailableForFollowUpdates
import com.lings.venera.data.withFollowUpdateScope
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.all_comics
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.change_folder_5288ad
import com.lings.venera.generated.resources.check_now_90a6ca
import com.lings.venera.generated.resources.checked_checked_comics_and_found_updated_updates
import com.lings.venera.generated.resources.count_comics
import com.lings.venera.generated.resources.create_a_folder_and_add_comics_before_following_updates
import com.lings.venera.generated.resources.do_you_want_to_mark_all_as_read
import com.lings.venera.generated.resources.failed
import com.lings.venera.generated.resources.failed_failed
import com.lings.venera.generated.resources.follow_check_background
import com.lings.venera.generated.resources.follow_check_cancelled
import com.lings.venera.generated.resources.follow_check_cancelling
import com.lings.venera.generated.resources.follow_check_close
import com.lings.venera.generated.resources.follow_check_enable_notifications
import com.lings.venera.generated.resources.follow_check_failed
import com.lings.venera.generated.resources.follow_check_live_updates_hint
import com.lings.venera.generated.resources.follow_check_live_updates_off
import com.lings.venera.generated.resources.follow_check_notifications_hint
import com.lings.venera.generated.resources.follow_check_notifications_off
import com.lings.venera.generated.resources.follow_check_progress
import com.lings.venera.generated.resources.follow_check_title
import com.lings.venera.generated.resources.follow_check_view_progress
import com.lings.venera.generated.resources.follow_scope_all_folders
import com.lings.venera.generated.resources.follow_scope_choose_folders
import com.lings.venera.generated.resources.follow_scope_interval_hours
import com.lings.venera.generated.resources.follow_scope_no_comics
import com.lings.venera.generated.resources.follow_scope_removed_copies
import com.lings.venera.generated.resources.follow_scope_save_failed
import com.lings.venera.generated.resources.follow_scope_selected_count
import com.lings.venera.generated.resources.follow_update_unavailable_comic
import com.lings.venera.generated.resources.follow_update_unavailable_tip
import com.lings.venera.generated.resources.follow_updates
import com.lings.venera.generated.resources.mark_all_as_read
import com.lings.venera.generated.resources.no_local_favorite_folders
import com.lings.venera.generated.resources.no_updates_found
import com.lings.venera.generated.resources.not_configured
import com.lings.venera.generated.resources.rate_limited_count
import com.lings.venera.generated.resources.remove
import com.lings.venera.generated.resources.updates
import com.lings.venera.generated.resources.updates_updates_count_comics
import com.lings.venera.generated.resources.updating_comics
import com.lings.venera.model.Comic
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.displayComicUpdateTime
import com.lings.venera.model.normalizedComicUpdateDate
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppDropdownPreference
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.ComicGrid
import com.lings.venera.ui.components.ComicGridSection
import com.lings.venera.ui.components.LocalAppFeedback
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.navigation.LocalRootNavigationBottomPadding
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun FollowUpdatesPage(
    container: AppContainer,
    onBack: () -> Unit,
    openComic: (Comic) -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val folders by container.database.favorites.folders
        .collectAsState(emptyList())
    val followScope = settings.followUpdateScope()
    val selectedFolders = folders.filter { followScope.includes(it.name) }.map { it.name }
    val configured = followScope.isEnabled && (followScope.allFolders || selectedFolders.isNotEmpty())
    val scopeTitle =
        when {
            followScope.allFolders -> stringResource(Res.string.follow_scope_all_folders)
            selectedFolders.size == 1 -> selectedFolders.single()
            else -> stringResource(Res.string.follow_scope_selected_count, selectedFolders.size)
        }
    val sortedItemsFlow =
        remember(followScope, container.database) {
            container.database.favorites
                .followedItems(settings)
                .map { items ->
                    items
                        .map { it to (it.lastUpdateTime.normalizedComicUpdateDate() ?: it.lastUpdateTime) }
                        .sortedWith(
                            compareByDescending<Pair<FavoriteItem, String?>> { it.second }
                                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.title },
                        ).map { it.first }
                }.flowOn(Dispatchers.Default)
        }
    val sortedItems by sortedItemsFlow.collectAsState(emptyList())
    val taskState by container.followUpdatesTask.state.collectAsState()
    val checking = taskState.isActive
    // Returning to this page must not force a previously hidden progress dialog open again.
    var showCheckProgress by remember { mutableStateOf(false) }
    var notificationsEnabled by remember {
        mutableStateOf(
            container.platformServices.followUpdatesNotificationsEnabled(),
        )
    }
    var liveUpdatesEnabled by remember {
        mutableStateOf(container.platformServices.followUpdatesLiveUpdatesEnabled())
    }
    var confirmMarkAll by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showUnavailable by remember { mutableStateOf(false) }
    var savingScope by remember { mutableStateOf(false) }
    var scopeError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current
    val gridState = rememberLazyGridState()
    LaunchedEffect(followScope) {
        gridState.scrollToItem(0)
    }
    val updatedItems =
        remember(sortedItems) {
            sortedItems.filter { item -> item.hasNewUpdate && !item.isUnavailableForFollowUpdates }
        }
    val unavailableItems = remember(sortedItems) { sortedItems.filter(FavoriteItem::isUnavailableForFollowUpdates) }

    fun FavoriteItem.toComic() =
        Comic(
            id = comicId,
            sourceKey = sourceKey,
            title = title,
            cover = cover,
            subtitle =
                author?.takeIf(String::isNotBlank)
                    ?: subtitle?.takeIf(String::isNotBlank)
                    ?: lastUpdateTime?.displayComicUpdateTime().orEmpty(),
            tags = tags,
        )

    fun startCheck() {
        if (taskState.isActive) {
            showCheckProgress = true
            return
        }
        if (container.followUpdatesTask.start() || container.followUpdatesTask.state.value.isActive) {
            showCheckProgress = true
            showFolderDialog = false
        }
    }

    LaunchedEffect(container) {
        container.platformServices.appResumedEvents.collect {
            notificationsEnabled = container.platformServices.followUpdatesNotificationsEnabled()
            liveUpdatesEnabled = container.platformServices.followUpdatesLiveUpdatesEnabled()
        }
    }

    fun saveScope(selection: FollowUpdateScope, interval: Int, check: Boolean) {
        if (savingScope || checking) return
        savingScope = true
        scopeError = null
        scope.launch {
            try {
                container.settingsStore.update { it.withFollowUpdateScope(selection, interval) }
                showFolderDialog = false
                if (check) startCheck()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                AppLogger.warning("FollowUpdates", "Could not save follow settings", throwable)
                scopeError = getString(Res.string.follow_scope_save_failed)
            } finally {
                savingScope = false
            }
        }
    }

    FollowUpdateScopeDialog(
        show = showFolderDialog,
        folders = folders.map { it.name },
        currentScope = followScope,
        intervalHours = settings.followUpdateIntervalHours(),
        busy = checking || savingScope,
        error = scopeError,
        onDismissRequest = {
            if (!savingScope) {
                showFolderDialog = false
                scopeError = null
            }
        },
        onConfirm = { selection, interval -> saveScope(selection, interval, check = true) },
        onDisable = { saveScope(FollowUpdateScope(), settings.followUpdateIntervalHours(), check = false) },
    )

    FollowUpdatesTaskDialog(
        show = showCheckProgress,
        state = taskState,
        notificationsEnabled = notificationsEnabled,
        liveUpdatesEnabled = liveUpdatesEnabled,
        onDismissRequest = { showCheckProgress = false },
        onCancel = container.followUpdatesTask::cancel,
        onEnableNotifications = {
            scope.launch {
                container.platformServices.openFollowUpdatesNotificationSettings()
                notificationsEnabled = container.platformServices.followUpdatesNotificationsEnabled()
                liveUpdatesEnabled = container.platformServices.followUpdatesLiveUpdatesEnabled()
            }
        },
    )

    AppConfirmDialog(
        show = confirmMarkAll,
        title = stringResource(Res.string.mark_all_as_read),
        message = stringResource(Res.string.do_you_want_to_mark_all_as_read),
        onDismissRequest = { confirmMarkAll = false },
        onConfirm = {
            updatedItems.forEach { item ->
                container.database.favorites.markRead(item.comicId, item.sourceKey)
            }
            confirmMarkAll = false
        },
    )

    val unavailableTitle =
        stringResource(
            Res.string.follow_update_unavailable_comic,
            stringResource(Res.string.count_comics, unavailableItems.size),
        )
    AppDialog(
        show = showUnavailable && unavailableItems.isNotEmpty(),
        title = unavailableTitle,
        summary = stringResource(Res.string.follow_update_unavailable_tip),
        onDismissRequest = { showUnavailable = false },
        scrollable = false,
    ) {
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1F, fill = false)) {
            items(unavailableItems, key = { item -> "${item.sourceKey}:${item.comicId}" }) { item ->
                val removeUnavailableComic = {
                    scope.launch {
                        runCatching {
                            val copies =
                                container.database.favorites
                                    .foldersContaining(item.comicId, item.sourceKey)
                                    .filter(followScope::includes)
                            copies.forEach { folder ->
                                container.database.favorites.remove(folder, item.comicId, item.sourceKey)
                            }
                            copies.size
                        }.onSuccess { removed ->
                            feedback.show(getString(Res.string.follow_scope_removed_copies, removed))
                        }.onFailure { throwable ->
                            if (throwable is CancellationException) throw throwable
                            AppLogger.warning("FollowUpdates", "Could not remove unavailable comic", throwable)
                            feedback.show(getString(Res.string.failed))
                        }
                    }
                    Unit
                }
                BasicComponent(
                    title = item.title,
                    endActions = {
                        IconButton(onClick = removeUnavailableComic) {
                            Icon(
                                MiuixIcons.Symbol.Delete.vector,
                                contentDescription = stringResource(Res.string.remove),
                            )
                        }
                    },
                    onClick = removeUnavailableComic,
                )
            }
        }
    }

    PageScaffold(
        title = stringResource(Res.string.follow_updates),
        onBack = onBack,
        isContentScrolled = configured && gridState.canScrollBackward,
        actions = {
            if (configured) {
                IconButton(
                    onClick = { startCheck() },
                    enabled =
                        taskState.isActive || (!checking && sortedItems.isNotEmpty()),
                ) {
                    Icon(
                        MiuixIcons.Symbol.Refresh.vector,
                        contentDescription =
                            stringResource(
                                if (taskState.isActive) {
                                    Res.string.follow_check_view_progress
                                } else {
                                    Res.string.check_now_90a6ca
                                },
                            ),
                    )
                }
                if (updatedItems.isNotEmpty()) {
                    IconButton(onClick = { confirmMarkAll = true }) {
                        Icon(
                            MiuixIcons.Symbol.Ok.vector,
                            contentDescription = stringResource(Res.string.mark_all_as_read),
                        )
                    }
                }
            }
        },
    ) { padding ->
        when {
            folders.isEmpty() -> {
                MessageState(
                    title = stringResource(Res.string.no_local_favorite_folders),
                    message = stringResource(Res.string.create_a_folder_and_add_comics_before_following_updates),
                    modifier = Modifier.padding(padding),
                    action = {
                        AppInlineAction(
                            text = stringResource(Res.string.follow_scope_choose_folders),
                            tone = AppActionTone.Primary,
                            onClick = { showFolderDialog = true },
                        )
                    },
                )
            }

            !configured -> {
                MessageState(
                    title = stringResource(Res.string.not_configured),
                    message = stringResource(Res.string.follow_scope_choose_folders),
                    modifier = Modifier.padding(padding),
                    action = {
                        AppInlineAction(
                            text = stringResource(Res.string.follow_scope_choose_folders),
                            tone = AppActionTone.Primary,
                            onClick = { showFolderDialog = true },
                        )
                    },
                )
            }

            else -> {
                val allComics = remember(sortedItems) { sortedItems.map { it.toComic() } }
                val updatedComics = remember(updatedItems) { updatedItems.map { it.toComic() } }
                val updatedKeys = remember(updatedComics) { updatedComics.mapTo(mutableSetOf()) { it.key } }
                ComicGrid(
                    comics = allComics,
                    onComicClick = openComic,
                    modifier = Modifier.fillMaxSize(),
                    state = gridState,
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            top = padding.calculateTopPadding() + 8.dp,
                            end = 16.dp,
                            bottom =
                                (padding.calculateBottomPadding() - LocalRootNavigationBottomPadding.current)
                                    .coerceAtLeast(0.dp) + 16.dp,
                        ),
                    showFavoriteBadge = false,
                    header = {
                        Column {
                            if (taskState.phase != FollowUpdatesTaskPhase.Idle) {
                                FollowUpdatesTaskCard(state = taskState, onClick = { showCheckProgress = true })
                            }
                            Card(modifier = Modifier.fillMaxWidth()) {
                                BasicComponent(
                                    title = scopeTitle,
                                    summary =
                                        stringResource(
                                            Res.string.updates_updates_count_comics,
                                            updatedItems.size,
                                            sortedItems.size,
                                        ) + " · " +
                                            stringResource(
                                                Res.string.follow_scope_interval_hours,
                                                settings.followUpdateIntervalHours(),
                                            ),
                                    endActions = {
                                        IconButton(onClick = { showFolderDialog = true }, enabled = !checking) {
                                            Icon(
                                                MiuixIcons.Symbol.Folder.vector,
                                                contentDescription = stringResource(Res.string.change_folder_5288ad),
                                            )
                                        }
                                    },
                                    onClick = { if (!checking) showFolderDialog = true },
                                )
                                if (unavailableItems.isNotEmpty()) {
                                    ArrowPreference(
                                        title = unavailableTitle,
                                        onClick = { showUnavailable = true },
                                    )
                                }
                            }
                        }
                    },
                    sections =
                        listOf(
                            ComicGridSection(
                                key = "updates",
                                title = stringResource(Res.string.updates),
                                comics = updatedComics,
                                emptyTitle = stringResource(Res.string.no_updates_found),
                            ),
                            ComicGridSection(
                                key = "all",
                                title = stringResource(Res.string.all_comics),
                                comics = allComics,
                                emptyTitle = stringResource(Res.string.follow_scope_no_comics),
                                sharedElementScopeForComic = { comic ->
                                    if (comic.key in updatedKeys) "follow-updates-all" else null
                                },
                            ),
                        ),
                )
            }
        }
    }
}

@Composable
internal fun FollowUpdatesTaskCard(state: FollowUpdatesTaskState, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        ArrowPreference(
            title = stringResource(Res.string.follow_check_view_progress),
            summary = followUpdatesTaskSummary(state),
            onClick = onClick,
        )
    }
}

@Composable
internal fun FollowUpdatesTaskDialog(
    show: Boolean,
    state: FollowUpdatesTaskState,
    notificationsEnabled: Boolean,
    onDismissRequest: () -> Unit,
    onCancel: () -> Unit,
    onEnableNotifications: () -> Unit,
    liveUpdatesEnabled: Boolean = true,
) {
    val progress = state.progress
    val fraction =
        progress?.takeIf { it.total > 0 }?.let {
            it.current.coerceIn(0, it.total).toFloat() / it.total
        }
    AppDialog(
        show = show,
        title = stringResource(Res.string.follow_check_title),
        summary = if (state.isActive) null else followUpdatesTaskSummary(state),
        onDismissRequest = onDismissRequest,
        dismissText = if (state.isActive) stringResource(Res.string.cancel) else null,
        dismissEnabled = state.phase != FollowUpdatesTaskPhase.Cancelling,
        onDismissAction = onCancel,
        confirmText =
            stringResource(
                if (state.isActive) Res.string.follow_check_background else Res.string.follow_check_close,
            ),
        onConfirm = onDismissRequest,
    ) {
        if (state.isActive) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = followUpdatesTaskSummary(state),
                        modifier = Modifier.weight(1F),
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                    )
                    if (fraction != null && state.phase == FollowUpdatesTaskPhase.Running) {
                        Text(
                            text = "${(progress.current.coerceIn(0, progress.total).toLong() * 100 / progress.total)}%",
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = fraction,
                    modifier = Modifier.fillMaxWidth(),
                    height = 6.dp,
                )
                progress?.comic?.title?.takeIf(String::isNotBlank)?.let { title ->
                    Text(
                        text = title,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!notificationsEnabled || !liveUpdatesEnabled) {
                    FollowUpdatesNotificationHint(
                        notificationsEnabled = notificationsEnabled,
                        onClick = onEnableNotifications,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FollowUpdatesNotificationHint(
    notificationsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val actionLabel = stringResource(Res.string.follow_check_enable_notifications)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick)
                .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1F), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text =
                    stringResource(
                        if (notificationsEnabled) {
                            Res.string.follow_check_live_updates_off
                        } else {
                            Res.string.follow_check_notifications_off
                        },
                    ),
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.primary,
            )
            Text(
                text =
                    stringResource(
                        if (notificationsEnabled) {
                            Res.string.follow_check_live_updates_hint
                        } else {
                            Res.string.follow_check_notifications_hint
                        },
                    ),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Icon(
            imageVector = MiuixIcons.Symbol.ChevronForward.vector,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun followUpdatesTaskSummary(state: FollowUpdatesTaskState): String =
    when (state.phase) {
        FollowUpdatesTaskPhase.Completed -> {
            state.report
                ?.let { report ->
                    stringResource(
                        Res.string.checked_checked_comics_and_found_updated_updates,
                        report.checked,
                        report.updated,
                    ) +
                        (if (report.failed > 0) stringResource(Res.string.failed_failed, report.failed) else "") +
                        if (report.rateLimited > 0) {
                            stringResource(Res.string.rate_limited_count, report.rateLimited)
                        } else {
                            ""
                        }
                }.orEmpty()
        }

        FollowUpdatesTaskPhase.Cancelled -> {
            stringResource(Res.string.follow_check_cancelled)
        }

        FollowUpdatesTaskPhase.Failed -> {
            stringResource(Res.string.follow_check_failed, state.error.orEmpty())
        }

        FollowUpdatesTaskPhase.Cancelling -> {
            stringResource(Res.string.follow_check_cancelling)
        }

        else -> {
            state.progress?.let { progress ->
                stringResource(Res.string.follow_check_progress, progress.current, progress.total)
            } ?: stringResource(Res.string.updating_comics)
        }
    }
