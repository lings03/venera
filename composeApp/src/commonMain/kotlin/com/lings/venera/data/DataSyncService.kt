package com.lings.venera.data

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.model.FavoriteFolder
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.ImageFavorite
import com.lings.venera.model.ReadLaterItem
import com.lings.venera.network.NetworkClient
import com.lings.venera.network.NetworkRequest
import com.lings.venera.platform.AppPaths
import com.lings.venera.settings.ImplicitDataStore
import com.lings.venera.settings.SettingsStore
import com.lings.venera.settings.SyncExclusions
import com.lings.venera.source.ComicSourceService
import com.lings.venera.source.SOURCE_BINDING_KEY
import com.lings.venera.source.SOURCE_INFO_CACHE_KEY
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import io.ktor.http.encodedPath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import okio.FileSystem
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

enum class DataSyncPhase {
    Idle,
    Uploading,
    Downloading,
}

data class DataSyncStatus(
    val phase: DataSyncPhase = DataSyncPhase.Idle,
    val lastSyncTime: Long = 0,
    val lastError: String? = null,
    val restartRequired: Boolean = false,
)

data class DataSyncOutcome(
    val changed: Boolean,
    val restartRequired: Boolean = false,
    val timestamp: Long = 0,
)

data class DataSyncConfig(
    val serverUrl: String,
    val username: String = "",
    val password: String = "",
) {
    fun normalized(): DataSyncConfig {
        val server = serverUrl.trim()
        require(server.startsWith("http://") || server.startsWith("https://")) {
            "Invalid WebDAV address"
        }
        val url = URLBuilder(server)
        val directory = url.encodedPath.trimEnd('/')
        url.encodedPath = if (directory.endsWith("/venera")) directory else "$directory/venera"
        return copy(serverUrl = url.buildString())
    }
}

const val WEB_DAV_AUTO_SYNC_KEY = "webdavAutoSync"

// Implicit (never synced) record of the revision this device last uploaded or applied.
private const val WEB_DAV_SYNC_STATE_KEY = "webdavSyncState"

@OptIn(FlowPreview::class)
class DataSyncService(
    private val fileSystem: FileSystem,
    private val paths: AppPaths,
    private val database: AppDatabase,
    private val cookies: DatabaseCookieStorage,
    private val settingsStore: SettingsStore,
    private val implicitDataStore: ImplicitDataStore,
    private val sourceService: ComicSourceService,
    private val networkClient: NetworkClient,
    private val backupService: BackupService,
    private val scope: CoroutineScope,
    private val autoUploadDelayMillis: Long = AUTO_UPLOAD_DELAY,
) {
    private val operationMutex = Mutex()
    private val mutableStatus =
        MutableStateFlow(DataSyncStatus(lastSyncTime = settingsStore.settings.value.lastSyncTime))
    private var observerJob: Job? = null
    private var startupDownloadJob: Job? = null
    private var autoUploadJob: Job? = null
    private var started = false

    val status: StateFlow<DataSyncStatus> = mutableStatus.asStateFlow()

    val isAutoSyncEnabled: Boolean
        get() {
            val configured =
                settingsStore.settings.value.webdav
                    .isNotEmpty()
            val enabled =
                (implicitDataStore.data.value[WEB_DAV_AUTO_SYNC_KEY] as? JsonPrimitive)
                    ?.booleanOrNull == true
            return configured && enabled
        }

    fun start(downloadOnStart: Boolean = true) {
        if (started) return
        started = true
        startObserver()
        if (downloadOnStart && isAutoSyncEnabled && currentConfig() != null) {
            startupDownloadJob = scope.launch { download() }
        }
    }

    private fun startObserver() {
        if (!started || observerJob != null) return
        observerJob =
            scope.launch {
                merge(
                    database.history.items
                        .drop(1)
                        .map { },
                    database.favorites.folders
                        .drop(1)
                        .map { },
                    database.readLater.items
                        .drop(1)
                        .map { },
                    database.imageFavorites.items
                        .drop(1)
                        .map { },
                    database.sources.changes
                        .drop(1)
                        .map { },
                    cookies.changes.drop(1).map { },
                    combine(settingsStore.settings, settingsStore.searchHistoryEntries) { settings, searchHistory ->
                        SyncExclusions.snapshot(settings, searchHistory)
                    }.distinctUntilChanged()
                        .drop(1)
                        .map { },
                ).debounce(autoUploadDelayMillis.milliseconds).collect {
                    if (isAutoSyncEnabled && currentConfig() != null) {
                        // Not inside the observer: downloading first pauses (cancels) this observer
                        // while the remote snapshot is applied.
                        val upload = scope.launch { autoUpload() }
                        autoUploadJob = upload
                        upload.join()
                    }
                }
            }
    }

    fun stop() {
        started = false
        observerJob?.cancel()
        observerJob = null
        startupDownloadJob?.cancel()
        startupDownloadJob = null
        autoUploadJob?.cancel()
        autoUploadJob = null
    }

    suspend fun stopAndAwaitIdle() {
        val observer = observerJob
        val startupDownload = startupDownloadJob
        val autoUpload = autoUploadJob
        stop()
        observer?.cancelAndJoin()
        startupDownload?.cancelAndJoin()
        autoUpload?.cancelAndJoin()
        operationMutex.withLock { }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        implicitDataStore.put(WEB_DAV_AUTO_SYNC_KEY, JsonPrimitive(enabled))
        if (enabled && currentConfig() != null) downloadInBackground()
    }

    suspend fun updateExclusions(value: String) {
        // Serialize with the full download/staging operation. A UI-only status check can race
        // the moment a legacy archive becomes pending and would then restore excluded settings.
        operationMutex.withLock {
            if (mutableStatus.value.restartRequired) throw SyncExclusionsRestorePendingException()
            settingsStore.update { it.copy(disableSyncFields = value) }
        }
    }

    suspend fun testConnection(config: DataSyncConfig = requireConfig()): AppResult<Unit> =
        operation(DataSyncPhase.Downloading) {
            ensureRemoteDirectory(config)
        }

    /** Explicit upload: the local snapshot becomes the newest remote revision. */
    suspend fun upload(): AppResult<DataSyncOutcome> =
        operation(DataSyncPhase.Uploading) {
            val config = requireConfig()
            ensureRemoteDirectory(config)
            uploadLocked(config, listRemoteFiles(config))
        }

    /**
     * Upload triggered by local changes. A device that has not applied the newest remote revision
     * yet downloads it first instead of overwriting it with its stale snapshot.
     */
    internal suspend fun autoUpload(): AppResult<DataSyncOutcome> =
        operation(DataSyncPhase.Uploading) {
            val config = requireConfig()
            ensureRemoteDirectory(config)
            val files = listRemoteFiles(config)
            val newest = files.maxWithOrNull(REMOTE_FILE_COMPARATOR)
            if (mustDownloadBeforeAutoUpload(newest, syncState(config))) {
                AppLogger.info("DataSync", "Remote revision ${newest?.revision} is newer; downloading before upload")
                mutableStatus.value = mutableStatus.value.copy(phase = DataSyncPhase.Downloading)
                downloadLocked(config, files)
            } else {
                uploadLocked(config, files)
            }
        }

    private suspend fun uploadLocked(
        config: DataSyncConfig,
        remoteFiles: List<RemoteSyncFile>,
    ): DataSyncOutcome {
        val state = syncState(config)
        val revision = nextSyncRevision(state.revision, remoteFiles)
        val payload = createSnapshot(forUpload = true)
        val now = Clock.System.now().toEpochMilliseconds()
        val fileName =
            SyncFileNames.format(
                revision = revision,
                epochMillis = now,
                deviceTag = SyncFileNames.deviceTag(settingsStore.settings.value.deviceId),
            )
        val response =
            networkClient.request(
                NetworkRequest(
                    url = config.fileUrl(fileName),
                    method = "PUT",
                    headers = config.headers() + ("Content-Type" to "application/json; charset=utf-8"),
                    body = AppJson.encodeToString(DataSyncPayload.serializer(), payload).encodeToByteArray(),
                    timeoutMillis = WEB_DAV_TIMEOUT,
                    isWebDav = true,
                ),
            )
        require(response.status in 200..299) { "Data upload failed (HTTP ${response.status})" }
        val putEtag =
            response.headers.entries
                .firstOrNull { (key, _) -> key.equals("ETag", ignoreCase = true) }
                ?.value
                ?.trim()
                ?.takeIf(String::isNotEmpty)

        // Record the upload before pruning: a failed listing must not make this device treat its
        // own snapshot as foreign data on the next download.
        saveSyncState(SyncRevisionState(config.stateKey(), revision, fileName, putEtag))
        val files = listRemoteFiles(config).sortedWith(REMOTE_FILE_COMPARATOR).toMutableList()
        // The listing reports the ETag servers use in later PROPFINDs; prefer it over PUT's.
        files.firstOrNull { file -> file.name == fileName }?.etag?.let { etag ->
            saveSyncState(SyncRevisionState(config.stateKey(), revision, fileName, etag))
        }
        while (files.size > MAX_REMOTE_FILES) {
            val expired = files.removeAt(0)
            if (expired.name == fileName) continue
            val deletion =
                networkClient.request(
                    NetworkRequest(
                        url = config.fileUrl(expired.name),
                        method = "DELETE",
                        headers = config.headers(),
                        timeoutMillis = WEB_DAV_TIMEOUT,
                        isWebDav = true,
                    ),
                )
            if (deletion.status !in 200..299 && deletion.status != 404) {
                AppLogger.warning("DataSync", "Could not remove old remote snapshot ${expired.name}")
            }
        }
        settingsStore.update { settings -> settings.copy(lastSyncTime = now) }
        mutableStatus.value = DataSyncStatus(lastSyncTime = now)
        return DataSyncOutcome(changed = true, timestamp = now)
    }

    suspend fun download(): AppResult<DataSyncOutcome> =
        operation(DataSyncPhase.Downloading) {
            val config = requireConfig()
            downloadLocked(config, listRemoteFiles(config))
        }

    private suspend fun downloadLocked(
        config: DataSyncConfig,
        remoteFiles: List<RemoteSyncFile>,
    ): DataSyncOutcome {
        val remote =
            remoteFiles.maxWithOrNull(REMOTE_FILE_COMPARATOR)
                ?: return DataSyncOutcome(changed = false)
        val localSettings = settingsStore.settings.value
        val localTimestamp = localSettings.lastSyncTime
        val state = syncState(config)
        val download =
            shouldDownloadRemote(
                remote = remote,
                state = state,
                legacyDataVersion = localSettings.dataVersion.toLong(),
                lastSyncTime = localTimestamp,
            )
        if (!download) {
            return DataSyncOutcome(changed = false, timestamp = remote.timestamp)
        }
        val response =
            networkClient.request(
                NetworkRequest(
                    url = config.fileUrl(remote.name),
                    headers = config.headers(),
                    timeoutMillis = WEB_DAV_TIMEOUT,
                    isWebDav = true,
                ),
            )
        require(response.status in 200..299) { "Data download failed (HTTP ${response.status})" }
        if (response.body.isZip()) {
            // Legacy whole-app archives cannot apply selective settings safely. Never stage a
            // restore that would silently overwrite a category this device keeps local.
            if (SyncExclusions.parse(settingsStore.settings.value.disableSyncFields).isNotEmpty()) {
                throw LegacySyncExclusionsException()
            }
            when (val staged = backupService.stageRestore(response.body)) {
                is AppResult.Success -> {
                    saveSyncState(state.recording(remote))
                    mutableStatus.value =
                        DataSyncStatus(
                            lastSyncTime = localTimestamp,
                            restartRequired = true,
                        )
                    return DataSyncOutcome(
                        changed = true,
                        restartRequired = true,
                        timestamp = remote.timestamp,
                    )
                }

                is AppResult.Failure -> {
                    throw staged.throwable ?: IllegalStateException(staged.message)
                }
            }
        }

        val remoteSnapshot = AppJson.decodeFromString<DataSyncPayload>(response.body.decodeToString())
        require(remoteSnapshot.formatVersion <= CURRENT_FORMAT_VERSION) {
            "The remote sync format is newer than this app"
        }
        val localBackup = createSnapshot(forUpload = false)
        if (remoteSnapshot == localBackup) {
            saveSyncState(state.recording(remote))
            settingsStore.update { settings -> settings.copy(lastSyncTime = remote.timestamp) }
            mutableStatus.value = DataSyncStatus(lastSyncTime = remote.timestamp)
            return DataSyncOutcome(changed = false, timestamp = remote.timestamp)
        }
        withAutoUploadPaused {
            runCatching { applySnapshot(remoteSnapshot, localBackup) }.onFailure { error ->
                AppLogger.error("DataSync", "Remote data could not be applied; restoring local snapshot", error)
                runCatching {
                    withContext(NonCancellable) {
                        applySnapshot(
                            localBackup,
                            createSnapshot(forUpload = false),
                            restoringLocalSnapshot = true,
                        )
                    }
                }.onFailure { rollbackError ->
                    error.addSuppressed(rollbackError)
                }
                throw error
            }
        }
        saveSyncState(state.recording(remote))
        settingsStore.update { settings -> settings.copy(lastSyncTime = remote.timestamp) }
        mutableStatus.value = DataSyncStatus(lastSyncTime = remote.timestamp)
        return DataSyncOutcome(changed = true, timestamp = remote.timestamp)
    }

    private fun syncState(config: DataSyncConfig): SyncRevisionState {
        val server = config.stateKey()
        val stored =
            (implicitDataStore.data.value[WEB_DAV_SYNC_STATE_KEY] as? JsonPrimitive)
                ?.contentOrNull
                ?.let { value -> runCatching { AppJson.decodeFromString<SyncRevisionState>(value) }.getOrNull() }
        // A different server has its own revision sequence; never carry ours over to it.
        return stored?.takeIf { state -> state.server == server } ?: SyncRevisionState(server = server)
    }

    private suspend fun saveSyncState(state: SyncRevisionState) {
        implicitDataStore.put(
            WEB_DAV_SYNC_STATE_KEY,
            JsonPrimitive(AppJson.encodeToString(SyncRevisionState.serializer(), state)),
        )
    }

    private fun DataSyncConfig.stateKey(): String = normalized().serverUrl.trimEnd('/')

    suspend fun downloadInBackground(): AppResult<DataSyncOutcome> = scope.async { download() }.await()

    private suspend fun createSnapshot(forUpload: Boolean): DataSyncPayload {
        val sourceDirectory = paths.dataDirectory / SOURCE_DIRECTORY
        val sources = sourceService.sources.value.filterNot { it.isBuiltIn }
        val sourceFileNames = sources.map { source -> source.fileName }.toSet()
        val sourceKeys = sources.map { source -> source.key }.toSet()
        // Bindings contain repository URLs too. Keep them out of an excluded upload, but never
        // filter the rollback copy: even a malformed binding must survive as a fail-closed pin.
        val omitBindings = forUpload && sourceBindingsExcluded()
        val sourceData =
            database.sources.allData().filter { entry ->
                entry.sourceKey in sourceKeys && entry.key != SOURCE_INFO_CACHE_KEY
            }
        val sourceFiles =
            if (fileSystem.exists(sourceDirectory)) {
                fileSystem
                    .list(sourceDirectory)
                    .filter { path -> path.name in sourceFileNames }
                    .sortedBy { path -> path.name }
                    .associate { path -> path.name to fileSystem.read(path) { readUtf8() } }
            } else {
                emptyMap()
            }
        return DataSyncPayload(
            settings = settingsStore.syncSnapshot(),
            history = database.history.allNow(),
            favoriteFolders = database.favorites.allFoldersNow(),
            favoriteItems = database.favorites.allItemsNow(),
            readLater = database.readLater.allNow(),
            imageFavorites = database.imageFavorites.allNow(),
            cookies = cookies.allNow(),
            sourceData = sourceData.filter { !omitBindings || it.key != SOURCE_BINDING_KEY },
            redactedSourceBindings =
                if (omitBindings) {
                    sourceData.filter { it.key == SOURCE_BINDING_KEY }.map { it.sourceKey }.toSet()
                } else {
                    emptySet()
                },
            sourceEnabled = sources.associate { source -> source.key to source.enabled },
            sourceFiles = sourceFiles,
            readingStatistics =
                if (forUpload && readingStatisticsExcluded()) null else database.readingStats.snapshot(),
        )
    }

    private suspend fun <T> withAutoUploadPaused(block: suspend () -> T): T {
        val shouldResume = observerJob != null
        // An upload queued behind this download would only re-upload the snapshot being applied.
        val current = currentCoroutineContext()[Job]
        autoUploadJob?.takeIf { job -> job !== current }?.cancel()
        observerJob?.cancelAndJoin()
        observerJob = null
        return try {
            block()
        } finally {
            if (shouldResume && started) startObserver()
        }
    }

    private suspend fun applySnapshot(
        snapshot: DataSyncPayload,
        current: DataSyncPayload,
        restoringLocalSnapshot: Boolean = false,
    ) {
        // reload() can initialize scripts and change source data. Capture native pins before it
        // runs; an old peer's missing field is never permission to unbind an installed source.
        val localBindings =
            database.sources
                .allData()
                .filter { it.key == SOURCE_BINDING_KEY }
                .associateBy { it.sourceKey }
        val bindingsExcluded = sourceBindingsExcluded()
        val sourceFilesChanged = snapshot.sourceFiles != current.sourceFiles
        val sourceEnabledChanged = snapshot.sourceEnabled != current.sourceEnabled
        val settingsChanged = snapshot.settings != current.settings
        val cookiesChanged = snapshot.cookies != current.cookies

        if (sourceFilesChanged) {
            replaceSourceFiles(snapshot.sourceFiles, current.sourceFiles)
            sourceService.reload()
        }
        val loadedFileNames =
            sourceService.sources.value
                .filterNot { it.isBuiltIn }
                .map { source -> source.fileName }
                .toSet()
        val loadedSourceKeys =
            sourceService.sources.value
                .filterNot { it.isBuiltIn }
                .map { source -> source.key }
                .toSet()
        require(snapshot.sourceFiles.keys.all { fileName -> fileName in loadedFileNames }) {
            "One or more synchronized comic sources are invalid"
        }
        require(snapshot.sourceEnabled.keys.all { sourceKey -> sourceKey in loadedSourceKeys }) {
            "One or more synchronized comic source states are invalid"
        }
        require(snapshot.sourceData.all { entry -> entry.sourceKey in loadedSourceKeys }) {
            "One or more synchronized comic source data entries are invalid"
        }
        require(snapshot.redactedSourceBindings.all { sourceKey -> sourceKey in loadedSourceKeys }) {
            "One or more synchronized comic source bindings are invalid"
        }

        val mergedSourceData =
            if (restoringLocalSnapshot) {
                // An exact rollback also restores absence. Merging here would retain a pin that
                // only existed in the failed remote restore and silently bind a legacy source.
                snapshot.sourceData
            } else {
                val remoteBindings =
                    snapshot.sourceData
                        .filter {
                            it.key == SOURCE_BINDING_KEY
                        }.associateBy { it.sourceKey }
                val bindings =
                    loadedSourceKeys.mapNotNull { sourceKey ->
                        if (bindingsExcluded || sourceKey in snapshot.redactedSourceBindings) {
                            localBindings[sourceKey]
                                ?: if (sourceKey in remoteBindings || sourceKey in snapshot.redactedSourceBindings) {
                                    SourceDataEntry(sourceKey, SOURCE_BINDING_KEY, "null")
                                } else {
                                    null
                                }
                        } else {
                            remoteBindings[sourceKey] ?: localBindings[sourceKey]
                        }
                    }
                // A redacted remote pin is an invalid tombstone, not an unbound source allowed
                // to follow its script's URL. Truly legacy sources with no pin remain unbound.
                snapshot.sourceData.filter { it.key != SOURCE_BINDING_KEY } + bindings
            }.sortedWith(compareBy(SourceDataEntry::sourceKey, SourceDataEntry::key))
        val sourceDataChanged =
            mergedSourceData != database.sources.allData().filter { it.key != SOURCE_INFO_CACHE_KEY }

        val historyChanged = snapshot.history != current.history
        val favoritesChanged =
            snapshot.favoriteFolders != current.favoriteFolders ||
                snapshot.favoriteItems != current.favoriteItems
        val readLaterChanged = snapshot.readLater != current.readLater
        val imageFavoritesChanged = snapshot.imageFavorites != current.imageFavorites
        val readingStatistics =
            incomingReadingStatistics(
                incoming = snapshot.readingStatistics,
                current = current.readingStatistics ?: database.readingStats.snapshot(),
                excluded = readingStatisticsExcluded(),
                exact = restoringLocalSnapshot,
            )
        val sourceRegistryChanged = sourceFilesChanged || snapshot.sourceEnabled.keys != current.sourceEnabled.keys
        val databaseChanged =
            historyChanged || favoritesChanged || readLaterChanged || imageFavoritesChanged ||
                readingStatistics != null || cookiesChanged || sourceRegistryChanged || sourceEnabledChanged ||
                sourceDataChanged

        if (databaseChanged) {
            database.database.transaction {
                if (historyChanged) {
                    database.history.clear()
                    snapshot.history.forEach(database.history::put)
                }
                if (favoritesChanged) {
                    database.favorites.clear()
                    snapshot.favoriteFolders.forEach { folder ->
                        database.favorites.createFolder(
                            name = folder.name,
                            displayOrder = folder.displayOrder,
                            sourceKey = folder.sourceKey,
                            sourceFolder = folder.sourceFolder,
                        )
                    }
                    snapshot.favoriteItems.forEach(database.favorites::add)
                }
                if (readLaterChanged) {
                    database.readLater.clear()
                    snapshot.readLater.forEach(database.readLater::put)
                }
                if (imageFavoritesChanged) {
                    database.imageFavorites.clear()
                    snapshot.imageFavorites.forEach(database.imageFavorites::put)
                }
                readingStatistics?.let(database.readingStats::replace)
                if (cookiesChanged) cookies.replaceAll(snapshot.cookies)
                if (sourceRegistryChanged) {
                    database.sources
                        .all()
                        .filterNot { source -> source.key in loadedSourceKeys }
                        .forEach { source -> database.sources.remove(source.key) }
                }
                if (sourceEnabledChanged) {
                    snapshot.sourceEnabled.forEach { (sourceKey, enabled) ->
                        if (current.sourceEnabled[sourceKey] != enabled) {
                            database.sources.setEnabled(sourceKey, enabled)
                        }
                    }
                }
                if (sourceDataChanged) database.sources.replaceData(mergedSourceData)
            }
        }

        if (settingsChanged) settingsStore.applySyncSnapshot(snapshot.settings)
        if (sourceFilesChanged || sourceEnabledChanged || sourceDataChanged || settingsChanged || cookiesChanged) {
            // Source initialization can read synchronized settings, cookies and source data.
            sourceService.reload()
        }
    }

    private fun readingStatisticsExcluded(): Boolean =
        SyncExclusions.isReadingStatisticsExcluded(settingsStore.settings.value.disableSyncFields)

    private fun sourceBindingsExcluded(): Boolean =
        SyncExclusions.excludedFields(settingsStore.settings.value.disableSyncFields).any { field ->
            field == "comicSourceListUrl" || field == "comicSourceRepositories" ||
                field == "comicSourceRepositoriesMigrated"
        }

    private fun replaceSourceFiles(
        files: Map<String, String>,
        currentFiles: Map<String, String>,
    ) {
        val directory = paths.dataDirectory / SOURCE_DIRECTORY
        fileSystem.createDirectories(directory)
        val existingFiles =
            fileSystem
                .list(directory)
                .filter { path -> path.name.endsWith(".js", ignoreCase = true) }
                .associateBy { path -> path.name }
        existingFiles
            .filterKeys { name -> name !in files }
            .values
            .forEach(fileSystem::delete)
        files.forEach { (name, code) ->
            require(SAFE_SOURCE_FILE.matches(name)) { "Unsafe source file name: $name" }
            val target = directory / name
            val normalizedCode = code.normalizedSourceCode()
            val currentCode =
                currentFiles[name]
                    ?: existingFiles[name]?.let { path ->
                        runCatching { fileSystem.read(path) { readUtf8() } }.getOrNull()
                    }
            if (currentCode?.normalizedSourceCode() == normalizedCode) return@forEach
            val temporary = directory / "$name.sync.tmp"
            fileSystem.write(temporary) { writeUtf8(normalizedCode) }
            fileSystem.atomicMove(temporary, target)
        }
    }

    private suspend fun ensureRemoteDirectory(config: DataSyncConfig) {
        suspend fun probe() =
            networkClient.request(
                NetworkRequest(
                    url = config.normalizedUrl(),
                    method = "PROPFIND",
                    headers = config.headers() + ("Depth" to "0"),
                    textBody = PROPFIND_BODY,
                    timeoutMillis = WEB_DAV_TIMEOUT,
                    isWebDav = true,
                ),
            )
        val response = probe()
        if (response.status != 404) {
            require(response.status in setOf(200, 207)) {
                "WebDAV connection failed (HTTP ${response.status})"
            }
            return
        }
        val creation =
            networkClient.request(
                NetworkRequest(
                    url = config.normalizedUrl(),
                    method = "MKCOL",
                    headers = config.headers(),
                    timeoutMillis = WEB_DAV_TIMEOUT,
                    isWebDav = true,
                ),
            )
        // Another device may have created the collection after our PROPFIND.
        val alreadyExists = creation.status == 405 && probe().status in setOf(200, 207)
        require(creation.status in 200..299 || alreadyExists) {
            "Could not create the WebDAV directory (HTTP ${creation.status})"
        }
    }

    private suspend fun listRemoteFiles(config: DataSyncConfig): List<RemoteSyncFile> {
        val response =
            networkClient.request(
                NetworkRequest(
                    url = config.normalizedUrl(),
                    method = "PROPFIND",
                    headers = config.headers() + ("Depth" to "1"),
                    textBody = PROPFIND_BODY,
                    timeoutMillis = WEB_DAV_TIMEOUT,
                    isWebDav = true,
                ),
            )
        require(response.status in setOf(200, 207)) { "WebDAV listing failed (HTTP ${response.status})" }
        return parsePropfindSyncFiles(response.body.decodeToString())
    }

    private fun currentConfig(): DataSyncConfig? {
        val values = settingsStore.settings.value.webdav
        val server = values.getOrNull(0)?.trim().orEmpty()
        if (server.isBlank()) return null
        return DataSyncConfig(server, values.getOrNull(1).orEmpty(), values.getOrNull(2).orEmpty())
    }

    private fun requireConfig(): DataSyncConfig =
        requireNotNull(currentConfig()) { "WebDAV is not configured" }

    private suspend fun <T> operation(
        phase: DataSyncPhase,
        block: suspend () -> T,
    ): AppResult<T> =
        operationMutex.withLock {
            if (mutableStatus.value.restartRequired) {
                val error = SyncExclusionsRestorePendingException()
                return@withLock AppResult.Failure(error.message.orEmpty(), error)
            }
            mutableStatus.value =
                mutableStatus.value.copy(
                    phase = phase,
                    lastError = null,
                    restartRequired = false,
                )
            try {
                val value = block()
                mutableStatus.value = mutableStatus.value.copy(phase = DataSyncPhase.Idle)
                AppResult.Success(value)
            } catch (error: CancellationException) {
                mutableStatus.value = mutableStatus.value.copy(phase = DataSyncPhase.Idle)
                throw error
            } catch (error: Throwable) {
                AppLogger.error("DataSync", "$phase failed", error)
                mutableStatus.value =
                    mutableStatus.value.copy(
                        phase = DataSyncPhase.Idle,
                        lastError = error.message ?: "Data synchronization failed",
                    )
                AppResult.Failure(error.message ?: "Data synchronization failed", error)
            }
        }

    private fun DataSyncConfig.normalizedUrl(): String =
        URLBuilder(normalized().serverUrl).apply { encodedPath += "/" }.buildString()

    private fun DataSyncConfig.fileUrl(name: String): String =
        URLBuilder(normalized().serverUrl).apply { appendPathSegments(name) }.buildString()

    private fun DataSyncConfig.headers(): Map<String, String> {
        if (username.isBlank() && password.isBlank()) return emptyMap()
        val token = Base64.encode("$username:$password".encodeToByteArray())
        return mapOf("Authorization" to "Basic $token")
    }

    private companion object {
        const val CURRENT_FORMAT_VERSION = 1
        const val SOURCE_DIRECTORY = "comic_source"
        const val MAX_REMOTE_FILES = 10
        const val AUTO_UPLOAD_DELAY = 5_000L
        const val WEB_DAV_TIMEOUT = 120_000L
        val SAFE_SOURCE_FILE = Regex("[A-Za-z0-9._-]+\\.js", RegexOption.IGNORE_CASE)
        const val PROPFIND_BODY =
            """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:getlastmodified/><d:getcontentlength/><d:getetag/><d:resourcetype/></d:prop></d:propfind>"""
    }
}

internal class SyncExclusionsRestorePendingException :
    IllegalStateException(
        "Restart the app to finish the pending restore before changing sync exclusions or syncing again.",
    )

internal class LegacySyncExclusionsException :
    IllegalStateException(
        "This legacy sync archive cannot preserve excluded settings. Upload a new sync snapshot from the other device first.",
    )

@Serializable
private data class DataSyncPayload(
    val formatVersion: Int = 1,
    val settings: JsonObject,
    val history: List<HistoryItem> = emptyList(),
    val favoriteFolders: List<FavoriteFolder> = emptyList(),
    val favoriteItems: List<FavoriteItem> = emptyList(),
    val readLater: List<ReadLaterItem> = emptyList(),
    val imageFavorites: List<ImageFavorite> = emptyList(),
    val cookies: List<StoredCookie> = emptyList(),
    val sourceData: List<SourceDataEntry> = emptyList(),
    // Only keys, never origin URLs. An excluded sender must not accidentally turn a bound source
    // into a legacy/unbound source on a new receiver. Older snapshots omit this field entirely.
    val redactedSourceBindings: Set<String> = emptySet(),
    val sourceEnabled: Map<String, Boolean> = emptyMap(),
    val sourceFiles: Map<String, String> = emptyMap(),
    // Optional: older snapshots and senders that exclude statistics omit it.
    val readingStatistics: ReadingStatisticsSnapshot? = null,
)

/**
 * What the statistics should become after applying a snapshot, or null to leave them alone. An
 * omitted or excluded section changes nothing; otherwise rows merge by key so a session both
 * devices hold is not counted twice. [exact] restores a rollback copy as it was.
 */
internal fun incomingReadingStatistics(
    incoming: ReadingStatisticsSnapshot?,
    current: ReadingStatisticsSnapshot,
    excluded: Boolean,
    exact: Boolean,
): ReadingStatisticsSnapshot? {
    if (incoming == null) return null
    if (exact) return incoming.takeIf { it != current }
    if (excluded) return null
    return mergeReadingStatistics(current, incoming).takeIf { it != current }
}

private fun String.normalizedSourceCode(): String = replace("\r\n", "\n")

private fun ByteArray.isZip(): Boolean =
    size >= 4 && this[0] == 0x50.toByte() && this[1] == 0x4B.toByte()
