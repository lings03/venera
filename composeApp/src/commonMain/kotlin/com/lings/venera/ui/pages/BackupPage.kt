package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppResult
import com.lings.venera.data.DataSyncConfig
import com.lings.venera.data.DataSyncPhase
import com.lings.venera.data.LegacySyncExclusionsException
import com.lings.venera.data.WEB_DAV_AUTO_SYNC_KEY
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.auto_sync_data
import com.lings.venera.generated.resources.backup_and_webdav
import com.lings.venera.generated.resources.backup_import_merge_confirmation
import com.lings.venera.generated.resources.backup_import_replace_confirmation
import com.lings.venera.generated.resources.cancelled
import com.lings.venera.generated.resources.comic_archive
import com.lings.venera.generated.resources.comic_archive_backup
import com.lings.venera.generated.resources.connection_successful
import com.lings.venera.generated.resources.data
import com.lings.venera.generated.resources.data_sync
import com.lings.venera.generated.resources.download_complete
import com.lings.venera.generated.resources.download_data
import com.lings.venera.generated.resources.downloading_data
import com.lings.venera.generated.resources.export_app_data
import com.lings.venera.generated.resources.export_or_import_settings_accounts_sources_favorites_history_and_databases
import com.lings.venera.generated.resources.exported
import com.lings.venera.generated.resources.import_app_data
import com.lings.venera.generated.resources.import_previous_version_data
import com.lings.venera.generated.resources.import_settings_sources_favorites_history_downloads_and_local_comics_from_the_pr_90b1047f
import com.lings.venera.generated.resources.imported
import com.lings.venera.generated.resources.imported_count_items_failed_stores
import com.lings.venera.generated.resources.imported_count_items_from_previous_version
import com.lings.venera.generated.resources.imported_favorites_favorites_histories_histories_and_images_image_favorites
import com.lings.venera.generated.resources.last_sync_time
import com.lings.venera.generated.resources.not_synced_yet
import com.lings.venera.generated.resources.ok
import com.lings.venera.generated.resources.operation_failed
import com.lings.venera.generated.resources.password
import com.lings.venera.generated.resources.previous_version_data
import com.lings.venera.generated.resources.remote_path
import com.lings.venera.generated.resources.restart_required
import com.lings.venera.generated.resources.restart_the_app_to_apply_imported_storage_and_security_settings
import com.lings.venera.generated.resources.scan_this_device_for_data_left_by_the_previous_venera_installation
import com.lings.venera.generated.resources.server_address
import com.lings.venera.generated.resources.sync_archive_settings
import com.lings.venera.generated.resources.sync_exclusions_entry_summary
import com.lings.venera.generated.resources.sync_exclusions_legacy_archive
import com.lings.venera.generated.resources.sync_exclusions_restart_first
import com.lings.venera.generated.resources.sync_exclusions_title
import com.lings.venera.generated.resources.sync_exclusions_wait_sync
import com.lings.venera.generated.resources.synchronize_this_archive_address_through_data_sync
import com.lings.venera.generated.resources.test_connection
import com.lings.venera.generated.resources.the_backup_is_ready_restart_the_app_to_finish_restoring_it
import com.lings.venera.generated.resources.upload_complete
import com.lings.venera.generated.resources.upload_data
import com.lings.venera.generated.resources.uploading_data
import com.lings.venera.generated.resources.username
import com.lings.venera.i18n.getLocalizedString
import com.lings.venera.platform.FilePickerFilter
import com.lings.venera.platform.PickedFile
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.VeneraIcons
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SectionTitle
import com.lings.venera.ui.components.SettingsInputCard
import com.lings.venera.ui.components.rememberSettingsCoroutineScope
import com.lings.venera.ui.vector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import kotlin.time.Instant
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun BackupPage(
    container: AppContainer,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val implicitData by container.implicitDataStore.data.collectAsState()
    val syncStatus by container.dataSyncService.status.collectAsState()
    val syncConfig = settings.webdav
    val archiveConfig = settings.backupWebdav
    // One state object per field for the page's lifetime. Keying remember() on the saved config would
    // swap the objects after the first save, leaving the fields and click handlers on different copies.
    var syncServer by remember { mutableStateOf(syncConfig.getOrNull(0).orEmpty()) }
    var syncUsername by remember { mutableStateOf(syncConfig.getOrNull(1).orEmpty()) }
    var syncPassword by remember { mutableStateOf(syncConfig.getOrNull(2).orEmpty()) }
    var archiveServer by remember { mutableStateOf(archiveConfig.getOrNull(0).orEmpty()) }
    var archiveUsername by remember { mutableStateOf(archiveConfig.getOrNull(1).orEmpty()) }
    var archivePassword by remember { mutableStateOf(archiveConfig.getOrNull(2).orEmpty()) }
    var archiveDirectory by remember { mutableStateOf(settings.backupWebdavPath) }
    LaunchedEffect(syncConfig) {
        syncServer = syncConfig.getOrNull(0).orEmpty()
        syncUsername = syncConfig.getOrNull(1).orEmpty()
        syncPassword = syncConfig.getOrNull(2).orEmpty()
    }
    LaunchedEffect(archiveConfig) {
        archiveServer = archiveConfig.getOrNull(0).orEmpty()
        archiveUsername = archiveConfig.getOrNull(1).orEmpty()
        archivePassword = archiveConfig.getOrNull(2).orEmpty()
    }
    LaunchedEffect(settings.backupWebdavPath) { archiveDirectory = settings.backupWebdavPath }
    var message by remember { mutableStateOf<String?>(null) }
    var restartNotice by remember { mutableStateOf<String?>(null) }
    var confirmLegacyImport by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<PickedFile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var editSyncExclusions by remember { mutableStateOf(false) }
    val scope = rememberSettingsCoroutineScope()
    val listState = rememberLazyListState()
    val autoSync =
        settings.webdav.isNotEmpty() &&
            (implicitData[WEB_DAV_AUTO_SYNC_KEY] as? JsonPrimitive)?.booleanOrNull == true
    val cancelled = stringResource(Res.string.cancelled)
    val restoreMessage = stringResource(Res.string.the_backup_is_ready_restart_the_app_to_finish_restoring_it)

    DisposableEffect(container) {
        onDispose { pendingImport?.let(container.platformServices::releasePickedFile) }
    }

    LaunchedEffect(syncStatus.restartRequired, restoreMessage) {
        if (syncStatus.restartRequired) restartNotice = restoreMessage
    }

    if (editSyncExclusions) {
        SyncExclusionsDialog(
            initialValue = settings.disableSyncFields,
            onDismissRequest = { editSyncExclusions = false },
            onSave = { exclusions ->
                container.dataSyncService.updateExclusions(exclusions)
            },
            unavailableReason =
                when {
                    syncStatus.restartRequired -> stringResource(Res.string.sync_exclusions_restart_first)
                    syncStatus.phase != DataSyncPhase.Idle -> stringResource(Res.string.sync_exclusions_wait_sync)
                    else -> null
                },
        )
    }
    AppFeedbackEffect(message) { message = null }
    AppDialog(
        show = restartNotice != null,
        title = stringResource(Res.string.restart_required),
        summary = restartNotice,
        onDismissRequest = { restartNotice = null },
        confirmText = stringResource(Res.string.ok),
        onConfirm = { restartNotice = null },
    )
    AppConfirmDialog(
        show = confirmLegacyImport,
        title = stringResource(Res.string.import_previous_version_data),
        message =
            stringResource(
                Res.string.import_settings_sources_favorites_history_downloads_and_local_comics_from_the_pr_90b1047f,
            ),
        onDismissRequest = { confirmLegacyImport = false },
        onConfirm = {
            confirmLegacyImport = false
            if (busy) return@AppConfirmDialog
            busy = true
            scope.launch {
                try {
                    when (val result = container.importLegacyData()) {
                        is AppResult.Success -> {
                            val report = result.value
                            val summary =
                                if (report.failedStores.isEmpty()) {
                                    getString(
                                        Res.string.imported_count_items_from_previous_version,
                                        report.importedItems,
                                    )
                                } else {
                                    getString(
                                        Res.string.imported_count_items_failed_stores,
                                        report.importedItems,
                                        report.failedStores.joinToString(),
                                    )
                                }
                            restartNotice =
                                "$summary\n\n" +
                                getString(Res.string.restart_the_app_to_apply_imported_storage_and_security_settings)
                        }

                        is AppResult.Failure -> {
                            message = getLocalizedString(result.message)
                        }
                    }
                } finally {
                    busy = false
                }
            }
        },
    )

    suspend fun saveSyncConfig(): DataSyncConfig {
        val config = DataSyncConfig(syncServer, syncUsername, syncPassword).normalized()
        container.settingsStore.update {
            it.copy(webdav = listOf(config.serverUrl, config.username, config.password))
        }
        syncServer = config.serverUrl
        return config
    }

    suspend fun saveArchiveConfig() {
        container.settingsStore.update {
            it.copy(
                backupWebdav = listOf(archiveServer.trim(), archiveUsername, archivePassword),
                backupWebdavPath = archiveDirectory.trim().ifBlank { "/venera_backup/" },
            )
        }
    }

    fun launchOperation(block: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val result =
                    try {
                        block()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        error.message ?: getString(Res.string.operation_failed)
                    }
                if (result == restoreMessage) {
                    restartNotice = restoreMessage
                } else {
                    message = result
                }
            } finally {
                busy = false
            }
        }
    }

    fun exportAppData() {
        launchOperation {
            when (val result = container.backupService.exportBackup()) {
                is AppResult.Success -> {
                    val target =
                        container.platformServices.saveFile(
                            suggestedName = "venera-backup.zip",
                            bytes = result.value,
                            filter = BACKUP_FILTER,
                        )
                    if (target == null) cancelled else "${getString(Res.string.exported)}: $target"
                }

                is AppResult.Failure -> {
                    result.message
                }
            }
        }
    }

    fun chooseAppData() {
        if (busy || pendingImport != null) return
        busy = true
        scope.launch {
            try {
                pendingImport = container.platformServices.pickFiles(listOf(BACKUP_FILTER)).firstOrNull()
                if (pendingImport == null) message = cancelled
            } finally {
                busy = false
            }
        }
    }

    fun importAppData(file: PickedFile) {
        launchOperation {
            try {
                if (file.name.endsWith(".picadata", ignoreCase = true)) {
                    when (val result = container.backupService.importPicaData(file)) {
                        is AppResult.Success -> {
                            getString(
                                Res.string.imported_favorites_favorites_histories_histories_and_images_image_favorites,
                                result.value.favorites,
                                result.value.histories,
                                result.value.imageFavorites,
                            )
                        }

                        is AppResult.Failure -> {
                            result.message
                        }
                    }
                } else {
                    when (val result = container.restoreBackup(file)) {
                        is AppResult.Success -> getString(Res.string.imported)
                        is AppResult.Failure -> result.message
                    }
                }
            } finally {
                container.platformServices.releasePickedFile(file)
            }
        }
    }

    fun testDataSync() {
        launchOperation {
            when (val result = container.dataSyncService.testConnection(saveSyncConfig())) {
                is AppResult.Success -> getString(Res.string.connection_successful)
                is AppResult.Failure -> result.message
            }
        }
    }

    fun uploadData() {
        launchOperation {
            saveSyncConfig()
            when (val result = container.dataSyncService.upload()) {
                is AppResult.Success -> getString(Res.string.upload_complete)
                is AppResult.Failure -> result.message
            }
        }
    }

    fun downloadData() {
        launchOperation {
            saveSyncConfig()
            when (val result = container.dataSyncService.downloadInBackground()) {
                is AppResult.Success -> {
                    if (result.value.restartRequired) restoreMessage else getString(Res.string.download_complete)
                }

                is AppResult.Failure -> {
                    if (result.throwable is LegacySyncExclusionsException) {
                        getString(Res.string.sync_exclusions_legacy_archive)
                    } else {
                        result.message
                    }
                }
            }
        }
    }

    fun testArchiveConnection() {
        launchOperation {
            saveArchiveConfig()
            when (val result = container.comicArchiveService.testConnection()) {
                is AppResult.Success -> getString(Res.string.connection_successful)
                is AppResult.Failure -> result.message
            }
        }
    }

    BackupImportConfirmation(
        fileName = pendingImport?.name,
        onDismissRequest = {
            pendingImport?.let(container.platformServices::releasePickedFile)
            pendingImport = null
        },
        onConfirm = {
            val file = pendingImport ?: return@BackupImportConfirmation
            pendingImport = null
            importAppData(file)
        },
    )

    PageScaffold(
        title = stringResource(Res.string.backup_and_webdav),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item { SectionTitle(stringResource(Res.string.data)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(Res.string.export_app_data),
                        summary =
                            stringResource(
                                Res.string.export_or_import_settings_accounts_sources_favorites_history_and_databases,
                            ),
                        enabled = !busy,
                        onClick = ::exportAppData,
                    )
                    ArrowPreference(
                        title = stringResource(Res.string.import_app_data),
                        enabled = !busy,
                        onClick = ::chooseAppData,
                    )
                }
            }

            item { SectionTitle(stringResource(Res.string.previous_version_data)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(Res.string.import_previous_version_data),
                        summary =
                            stringResource(
                                Res.string.scan_this_device_for_data_left_by_the_previous_venera_installation,
                            ),
                        enabled = !busy,
                        onClick = { if (!busy) confirmLegacyImport = true },
                    )
                }
            }

            item { SectionTitle(stringResource(Res.string.data_sync)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SettingsInputCard(
                        title = "WebDAV",
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                        endActions = {
                            val enabled = syncServer.isNotBlank() && !busy && syncStatus.phase == DataSyncPhase.Idle
                            IconButton(onClick = ::testDataSync, enabled = enabled) {
                                Icon(
                                    MiuixIcons.Symbol.Link.vector,
                                    contentDescription = stringResource(Res.string.test_connection),
                                )
                            }
                            IconButton(onClick = ::uploadData, enabled = enabled) {
                                Icon(
                                    VeneraIcons.Upload,
                                    contentDescription = stringResource(Res.string.upload_data),
                                )
                            }
                            IconButton(onClick = ::downloadData, enabled = enabled) {
                                Icon(
                                    VeneraIcons.Download,
                                    contentDescription = stringResource(Res.string.download_data),
                                )
                            }
                        },
                    ) {
                        WebDavFields(
                            server = syncServer,
                            username = syncUsername,
                            password = syncPassword,
                            onServerChange = { syncServer = it },
                            onUsernameChange = { syncUsername = it },
                            onPasswordChange = { syncPassword = it },
                        )
                    }
                    ArrowPreference(
                        title = stringResource(Res.string.sync_exclusions_title),
                        summary =
                            stringResource(
                                if (syncStatus.restartRequired) {
                                    Res.string.sync_exclusions_restart_first
                                } else {
                                    Res.string.sync_exclusions_entry_summary
                                },
                            ),
                        enabled = !busy && syncStatus.phase == DataSyncPhase.Idle && !syncStatus.restartRequired,
                        onClick = { editSyncExclusions = true },
                    )
                    SwitchPreference(
                        checked = autoSync,
                        enabled =
                            (autoSync || syncServer.isNotBlank()) && !busy && syncStatus.phase == DataSyncPhase.Idle,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                if (syncServer.isNotBlank()) saveSyncConfig()
                                container.dataSyncService.setAutoSyncEnabled(enabled)
                            }
                        },
                        title = stringResource(Res.string.auto_sync_data),
                        summary =
                            when (syncStatus.phase) {
                                DataSyncPhase.Uploading -> {
                                    stringResource(Res.string.uploading_data)
                                }

                                DataSyncPhase.Downloading -> {
                                    stringResource(Res.string.downloading_data)
                                }

                                DataSyncPhase.Idle -> {
                                    if (syncStatus.lastSyncTime > 0) {
                                        "${stringResource(Res.string.last_sync_time)}: " +
                                            syncStatus.lastSyncTime.formatSyncTime()
                                    } else {
                                        stringResource(Res.string.not_synced_yet)
                                    }
                                }
                            },
                    )
                }
            }

            item { SectionTitle(stringResource(Res.string.comic_archive_backup)) }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SettingsInputCard(
                        title = stringResource(Res.string.comic_archive),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                        endActions = {
                            val enabled = archiveServer.isNotBlank() && !busy
                            IconButton(onClick = ::testArchiveConnection, enabled = enabled) {
                                Icon(
                                    MiuixIcons.Symbol.Link.vector,
                                    contentDescription = stringResource(Res.string.test_connection),
                                )
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        saveArchiveConfig()
                                        navigate(AppRoute.ComicArchive)
                                    }
                                },
                                enabled = enabled,
                            ) {
                                Icon(
                                    MiuixIcons.Symbol.Download.vector,
                                    contentDescription = stringResource(Res.string.comic_archive),
                                )
                            }
                        },
                    ) {
                        WebDavFields(
                            server = archiveServer,
                            username = archiveUsername,
                            password = archivePassword,
                            onServerChange = { archiveServer = it },
                            onUsernameChange = { archiveUsername = it },
                            onPasswordChange = { archivePassword = it },
                        )
                        TextField(
                            value = archiveDirectory,
                            onValueChange = { archiveDirectory = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = stringResource(Res.string.remote_path),
                            singleLine = true,
                        )
                    }
                    SwitchPreference(
                        checked = settings.backupWebdavSyncEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsStore.update {
                                    it.copy(backupWebdavSyncEnabled = enabled)
                                }
                            }
                        },
                        title = stringResource(Res.string.sync_archive_settings),
                        summary = stringResource(Res.string.synchronize_this_archive_address_through_data_sync),
                    )
                }
            }
        }
    }
}

@Composable
internal fun BackupImportConfirmation(
    fileName: String?,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    val merging = fileName?.endsWith(".picadata", ignoreCase = true) == true
    AppConfirmDialog(
        show = fileName != null,
        title = stringResource(Res.string.import_app_data),
        message =
            stringResource(
                if (merging) {
                    Res.string.backup_import_merge_confirmation
                } else {
                    Res.string.backup_import_replace_confirmation
                },
                fileName.orEmpty(),
            ),
        destructive = !merging,
        onDismissRequest = onDismissRequest,
        onConfirm = onConfirm,
    )
}

@Composable
private fun WebDavFields(
    server: String,
    username: String,
    password: String,
    onServerChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextField(
            value = server,
            onValueChange = onServerChange,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(Res.string.server_address),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
        )
        TextField(
            value = username,
            onValueChange = onUsernameChange,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(Res.string.username),
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        )
        TextField(
            value = password,
            onValueChange = onPasswordChange,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(Res.string.password),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
    }
}

private fun Long.formatSyncTime(): String =
    runCatching {
        Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZone.currentSystemDefault()).toString()
    }.getOrDefault(toString())

private val BACKUP_FILTER =
    FilePickerFilter(
        description = "Venera Backup",
        extensions = listOf("zip", "venera", "picadata"),
        mimeTypes = listOf("application/zip", "application/octet-stream"),
    )
