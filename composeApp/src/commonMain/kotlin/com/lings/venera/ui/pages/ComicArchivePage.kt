package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.data.ArchiveBatchResult
import com.lings.venera.data.ComicArchiveFile
import com.lings.venera.data.ComicArchivePhase
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.archive_to_webdav
import com.lings.venera.generated.resources.archives
import com.lings.venera.generated.resources.comic_archive
import com.lings.venera.generated.resources.completed
import com.lings.venera.generated.resources.delete
import com.lings.venera.generated.resources.delete_count_selected_archives
import com.lings.venera.generated.resources.deselect_all
import com.lings.venera.generated.resources.failed
import com.lings.venera.generated.resources.local_comics
import com.lings.venera.generated.resources.no_archive_files
import com.lings.venera.generated.resources.no_local_comics
import com.lings.venera.generated.resources.refresh
import com.lings.venera.generated.resources.restore
import com.lings.venera.generated.resources.retry
import com.lings.venera.generated.resources.select_all
import com.lings.venera.generated.resources.skipped
import com.lings.venera.i18n.localizedString
import com.lings.venera.model.ComicKey
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppTabRow
import com.lings.venera.ui.components.LoadingState
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.RefreshContainer
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.UploadCloud
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun ComicArchivePage(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val localComics by container.database.localComics.items
        .collectAsState(emptyList())
    val status by container.comicArchiveService.status.collectAsState()
    var remoteFiles by remember { mutableStateOf<List<ComicArchiveFile>>(emptyList()) }
    var selectedLocal by remember { mutableStateOf<Set<ComicKey>>(emptySet()) }
    var selectedRemote by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var requestedArchives by remember { mutableStateOf(false) }
    var listing by remember { mutableStateOf(false) }
    var listError by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var operationRunning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val localListState = rememberLazyListState()
    val remoteListState = rememberLazyListState()

    AppFeedbackEffect(message) { message = null }

    fun refresh(showRefreshIndicator: Boolean) {
        if (listing || status.phase != ComicArchivePhase.Idle) return
        requestedArchives = true
        listing = true
        listError = null
        scope.launch {
            if (showRefreshIndicator) refreshing = true else loading = true
            try {
                when (val result = container.comicArchiveService.list()) {
                    is AppResult.Success -> {
                        remoteFiles = result.value
                        selectedRemote = selectedRemote.intersect(result.value.map { it.name }.toSet())
                    }

                    is AppResult.Failure -> {
                        listError = result.message
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.warning("ComicArchive", "Failed to refresh archive files", error)
                listError = error.message ?: getString(Res.string.failed)
            } finally {
                listing = false
                loading = false
                refreshing = false
            }
        }
    }

    fun runOperation(operation: suspend () -> Unit) {
        if (operationRunning || status.phase != ComicArchivePhase.Idle) return
        operationRunning = true
        scope.launch {
            try {
                operation()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.warning("ComicArchive", "Failed to update comic archives", error)
                message = error.message ?: getString(Res.string.failed)
            } finally {
                operationRunning = false
            }
        }
    }

    LaunchedEffect(container, selectedTab, status.phase) {
        if (selectedTab == 1 && !requestedArchives) refresh(showRefreshIndicator = false)
    }
    LaunchedEffect(localComics) {
        selectedLocal = selectedLocal.intersect(localComics.map { it.key }.toSet())
    }
    AppConfirmDialog(
        show = confirmDelete,
        title = stringResource(Res.string.delete),
        message = stringResource(Res.string.delete_count_selected_archives, selectedRemote.size),
        destructive = true,
        onDismissRequest = { confirmDelete = false },
        onConfirm = {
            confirmDelete = false
            runOperation {
                val selected = remoteFiles.filter { file -> file.name in selectedRemote }
                when (val result = container.comicArchiveService.delete(selected)) {
                    is AppResult.Success -> {
                        message = result.value.summary()
                        selectedRemote = emptySet()
                        refresh(showRefreshIndicator = false)
                    }

                    is AppResult.Failure -> {
                        message = result.message
                    }
                }
            }
        },
    )

    val busy = operationRunning || status.phase != ComicArchivePhase.Idle
    val showProgress =
        operationRunning ||
            status.phase !in setOf(ComicArchivePhase.Idle, ComicArchivePhase.Listing)
    val progressCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                title = localizedString(status.phase.translationKey()),
                summary =
                    if (status.total > 0) {
                        "${status.current}/${status.total} · ${status.currentTitle}"
                    } else {
                        status.currentTitle
                    },
            )
            LinearProgressIndicator(
                progress =
                    if (status.total > 0) {
                        (status.current.toFloat() / status.total).coerceIn(0F, 1F)
                    } else {
                        null
                    },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
            )
        }
    }
    val activeListState = if (selectedTab == 0) localListState else remoteListState
    val hasListContent = if (selectedTab == 0) localComics.isNotEmpty() else remoteFiles.isNotEmpty()
    PageScaffold(
        title = stringResource(Res.string.comic_archive),
        onBack = onBack,
        isContentScrolled = hasListContent && activeListState.canScrollBackward,
        actions = {
            IconButton(
                enabled = !busy && !loading && !refreshing,
                onClick = { refresh(showRefreshIndicator = true) },
            ) {
                Icon(MiuixIcons.Symbol.Refresh.vector, contentDescription = stringResource(Res.string.refresh))
            }
        },
        bottomContent = {
            AppTabRow(
                tabs = listOf(stringResource(Res.string.local_comics), stringResource(Res.string.archives)),
                selectedTabIndex = selectedTab,
                onTabSelected = { selectedTab = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        },
    ) { padding ->
        val listPadding =
            PaddingValues(
                start = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            )
        if (selectedTab == 0) {
            if (localComics.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    if (showProgress) progressCard()
                    MessageState(stringResource(Res.string.no_local_comics), modifier = Modifier.weight(1F))
                }
            } else {
                val allSelected = localComics.all { it.key in selectedLocal }
                LazyColumn(
                    state = localListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = listPadding,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "local-controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (showProgress) progressCard()
                            Card(modifier = Modifier.fillMaxWidth()) {
                                CheckboxPreference(
                                    title =
                                        stringResource(
                                            if (allSelected) Res.string.deselect_all else Res.string.select_all,
                                        ),
                                    summary = "${selectedLocal.size}/${localComics.size}",
                                    checked = allSelected,
                                    enabled = !busy,
                                    onCheckedChange = { checked ->
                                        selectedLocal = if (checked) localComics.map { it.key }.toSet() else emptySet()
                                    },
                                )
                                AppInlineAction(
                                    text = stringResource(Res.string.archive_to_webdav),
                                    icon = MiuixIcons.Symbol.UploadCloud.vector,
                                    tone = AppActionTone.Primary,
                                    onClick = {
                                        val selected = localComics.filter { it.key in selectedLocal }
                                        runOperation {
                                            when (val result = container.comicArchiveService.backup(selected)) {
                                                is AppResult.Success -> {
                                                    message = result.value.summary()
                                                    selectedLocal = emptySet()
                                                    refresh(showRefreshIndicator = false)
                                                }

                                                is AppResult.Failure -> {
                                                    message = result.message
                                                }
                                            }
                                        }
                                    },
                                    enabled = selectedLocal.isNotEmpty() && !busy,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                    items(localComics, key = { "local:${it.sourceKey}:${it.comicId}" }) { comic ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            CheckboxPreference(
                                title = comic.title,
                                summary = comic.subtitle.takeIf(String::isNotBlank),
                                checked = comic.key in selectedLocal,
                                enabled = !busy,
                                onCheckedChange = { checked ->
                                    selectedLocal =
                                        if (checked) selectedLocal + comic.key else selectedLocal - comic.key
                                },
                            )
                        }
                    }
                }
            }
        } else {
            RefreshContainer(
                isRefreshing = refreshing,
                onRefresh = { if (!busy) refresh(showRefreshIndicator = true) },
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = padding.calculateTopPadding()),
            ) {
                when {
                    (loading || listing) && remoteFiles.isEmpty() -> {
                        LoadingState(modifier = Modifier.padding(padding))
                    }

                    listError != null && remoteFiles.isEmpty() -> {
                        MessageState(
                            title = stringResource(Res.string.failed),
                            message = listError.orEmpty(),
                            modifier = Modifier.padding(padding),
                            action = {
                                AppInlineAction(
                                    text = stringResource(Res.string.retry),
                                    tone = AppActionTone.Primary,
                                    onClick = { refresh(showRefreshIndicator = true) },
                                    enabled = !busy && !listing,
                                )
                            },
                        )
                    }

                    remoteFiles.isEmpty() -> {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .padding(padding)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            if (showProgress) progressCard()
                            MessageState(
                                stringResource(Res.string.no_archive_files),
                                modifier = Modifier.weight(1F),
                            )
                        }
                    }

                    else -> {
                        val allSelected = remoteFiles.all { it.name in selectedRemote }
                        LazyColumn(
                            state = remoteListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = listPadding,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "remote-controls") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (showProgress) progressCard()
                                    listError?.let { failure ->
                                        Card(modifier = Modifier.fillMaxWidth()) {
                                            BasicComponent(
                                                title = stringResource(Res.string.retry),
                                                summary = failure,
                                                onClick = { if (!busy) refresh(showRefreshIndicator = true) },
                                            )
                                        }
                                    }
                                    Card(modifier = Modifier.fillMaxWidth()) {
                                        CheckboxPreference(
                                            title =
                                                stringResource(
                                                    if (allSelected) Res.string.deselect_all else Res.string.select_all,
                                                ),
                                            summary = "${selectedRemote.size}/${remoteFiles.size}",
                                            checked = allSelected,
                                            enabled = !busy,
                                            onCheckedChange = { checked ->
                                                selectedRemote =
                                                    if (checked) remoteFiles.map { it.name }.toSet() else emptySet()
                                            },
                                        )
                                        FlowRow(
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp)
                                                    .padding(bottom = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            AppInlineAction(
                                                text = stringResource(Res.string.restore),
                                                icon = MiuixIcons.Symbol.Download.vector,
                                                enabled = selectedRemote.isNotEmpty() && !busy,
                                                tone = AppActionTone.Primary,
                                                onClick = {
                                                    val selected = remoteFiles.filter { it.name in selectedRemote }
                                                    runOperation {
                                                        when (
                                                            val result = container.comicArchiveService.restore(selected)
                                                        ) {
                                                            is AppResult.Success -> {
                                                                message = result.value.summary()
                                                                selectedRemote = emptySet()
                                                            }

                                                            is AppResult.Failure -> {
                                                                message = result.message
                                                            }
                                                        }
                                                    }
                                                },
                                            )
                                            AppInlineAction(
                                                text = stringResource(Res.string.delete),
                                                icon = MiuixIcons.Symbol.Delete.vector,
                                                enabled = selectedRemote.isNotEmpty() && !busy,
                                                tone = AppActionTone.Destructive,
                                                onClick = { confirmDelete = true },
                                            )
                                        }
                                    }
                                }
                            }
                            items(remoteFiles, key = { "archive-file:${it.name}" }) { file ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    CheckboxPreference(
                                        title = file.name,
                                        summary = formatBytes(file.size),
                                        checked = file.name in selectedRemote,
                                        enabled = !busy,
                                        onCheckedChange = { checked ->
                                            selectedRemote =
                                                if (checked) selectedRemote + file.name else selectedRemote - file.name
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun ComicArchivePhase.translationKey(): String =
    when (this) {
        ComicArchivePhase.Idle -> "Completed"
        ComicArchivePhase.Listing -> "Loading"
        ComicArchivePhase.Uploading -> "Uploading"
        ComicArchivePhase.Restoring -> "Restoring"
        ComicArchivePhase.Deleting -> "Deleting"
    }

private suspend fun ArchiveBatchResult.summary(): String =
    buildString {
        append(getString(Res.string.completed))
        append(": ")
        append(succeeded)
        if (skipped > 0) append(" · ${getString(Res.string.skipped)}: $skipped")
        if (failed > 0) append(" · ${getString(Res.string.failed)}: $failed")
        if (errors.isNotEmpty()) append("\n${errors.joinToString("\n")}")
    }

private fun formatBytes(size: Long): String =
    when {
        size >= 1_073_741_824 -> "${size / 1_073_741_824.0} GB"
        size >= 1_048_576 -> "${size / 1_048_576.0} MB"
        size >= 1_024 -> "${size / 1_024.0} KB"
        else -> "$size B"
    }
