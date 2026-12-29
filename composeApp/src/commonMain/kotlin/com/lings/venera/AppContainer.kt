package com.lings.venera

import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.runCleanup
import com.lings.venera.data.AppDatabase
import com.lings.venera.data.AppUpdateService
import com.lings.venera.data.ArchiveService
import com.lings.venera.data.BackupService
import com.lings.venera.data.CollectionDownloadCoordinator
import com.lings.venera.data.ComicArchiveService
import com.lings.venera.data.ComicCollectionRepository
import com.lings.venera.data.DataSyncPhase
import com.lings.venera.data.DataSyncService
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.data.DownloadManager
import com.lings.venera.data.FollowUpdatesService
import com.lings.venera.data.FollowUpdatesTask
import com.lings.venera.data.HomeDashboardSnapshot
import com.lings.venera.data.ImageRepository
import com.lings.venera.data.LegacyDataMigrator
import com.lings.venera.data.LegacyFiles
import com.lings.venera.data.LocalLibrary
import com.lings.venera.data.ReaderImageSaver
import com.lings.venera.data.SameWorkRepository
import com.lings.venera.data.applyPendingRestore
import com.lings.venera.data.createArchiveService
import com.lings.venera.data.createBackupService
import com.lings.venera.data.createCustomImageProcessor
import com.lings.venera.data.loadHomeDashboardSnapshot
import com.lings.venera.data.trimCache
import com.lings.venera.i18n.ContentLocalization
import com.lings.venera.network.NetworkClient
import com.lings.venera.platform.AppPlatform
import com.lings.venera.platform.PickedFile
import com.lings.venera.platform.PlatformServices
import com.lings.venera.settings.AuthStore
import com.lings.venera.settings.ImplicitDataStore
import com.lings.venera.settings.SettingsStore
import com.lings.venera.source.CollectionComicSourceService
import com.lings.venera.source.ComicSourceService
import com.lings.venera.source.SourceUiController
import com.lings.venera.source.createComicSourceService
import com.lings.venera.source.migrateSourceRepositories
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okio.FileSystem
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

sealed interface AppStartupState {
    data object Idle : AppStartupState

    data object Loading : AppStartupState

    data class Ready(
        val warnings: List<String> = emptyList(),
    ) : AppStartupState

    data class Failed(
        val message: String,
        val throwable: Throwable,
    ) : AppStartupState
}

class AppContainer(
    val platformServices: PlatformServices,
) : AutoCloseable {
    val fileSystem: FileSystem = FileSystem.SYSTEM
    val settingsStore = SettingsStore(fileSystem, platformServices.paths.dataDirectory)
    val sameWorkRepository = SameWorkRepository(settingsStore)
    val readerImageSaver = ReaderImageSaver(platformServices, settingsStore, fileSystem)
    val implicitDataStore = ImplicitDataStore(fileSystem, platformServices.paths.dataDirectory)
    val authStore = AuthStore(fileSystem, platformServices.paths.dataDirectory)
    val contentLocalization = ContentLocalization(platformServices.systemLocale)
    val sourceUiController = SourceUiController()

    lateinit var database: AppDatabase
        private set

    lateinit var cookieStorage: DatabaseCookieStorage
        private set

    lateinit var networkClient: NetworkClient
        private set

    lateinit var appUpdateService: AppUpdateService
        private set

    lateinit var sourceService: ComicSourceService
        private set

    private lateinit var scriptSourceService: ComicSourceService

    lateinit var localLibrary: LocalLibrary
        private set

    lateinit var downloadManager: DownloadManager
        private set

    lateinit var collectionDownloads: CollectionDownloadCoordinator
        private set

    lateinit var imageRepository: ImageRepository
        private set

    private val customImageProcessor = createCustomImageProcessor()

    lateinit var archiveService: ArchiveService
        private set

    lateinit var comicArchiveService: ComicArchiveService
        private set

    lateinit var backupService: BackupService
        private set

    lateinit var dataSyncService: DataSyncService
        private set

    lateinit var followUpdatesService: FollowUpdatesService
        private set

    lateinit var followUpdatesTask: FollowUpdatesTask
        private set

    lateinit var homeDashboardSnapshot: HomeDashboardSnapshot
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val collectionRepository = ComicCollectionRepository(settingsStore, scope)
    private val initializeMutex = Mutex()
    private val uiVisible = MutableStateFlow(platformServices.platform != AppPlatform.Android)

    fun setUiVisible(visible: Boolean) {
        uiVisible.value = visible
    }

    private var initializationJob: Job? = null
    private var initialized = false
    private var resourcesActive = false
    private var settingsObserverJob: Job? = null
    private var resumeObserverJob: Job? = null
    private var followUpdatesJob: Job? = null
    private var sourceInitializationJob: Job? = null
    private var maintenanceJob: Job? = null
    private var localizationPreparationJob: Job? = null
    private var updateCheckJob: Job? = null
    private var loggingInitializationJob: Job? = null

    private val mutableStartupState = MutableStateFlow<AppStartupState>(AppStartupState.Idle)
    val startupState: StateFlow<AppStartupState> = mutableStartupState.asStateFlow()
    private val mutableSourcesReady = MutableStateFlow(false)
    val sourcesReady: StateFlow<Boolean> = mutableSourcesReady.asStateFlow()
    private val mutableRestoreInProgress = MutableStateFlow(false)
    val restoreInProgress: StateFlow<Boolean> = mutableRestoreInProgress.asStateFlow()

    fun startInitialization() {
        if (initializationJob != null) return
        initializationJob = scope.launch { initialize() }
    }

    suspend fun initialize() =
        withContext(Dispatchers.Default) {
            initializeMutex.withLock {
                if (initialized) return@withLock
                mutableSourcesReady.value = false
                var activeDatabase: AppDatabase? = null
                var activeCookieStorage: DatabaseCookieStorage? = null
                var activeNetworkClient: NetworkClient? = null
                var activeSourceService: ComicSourceService? = null
                var activeDownloadManager: DownloadManager? = null
                var activeDataSyncService: DataSyncService? = null
                try {
                    mutableStartupState.value = AppStartupState.Loading
                    applyPendingRestore(fileSystem, platformServices.paths, platformServices.databasePath)
                    val legacyBackupImportPending =
                        LegacyFiles.hasPendingBackupImport(fileSystem, platformServices.paths)
                    coroutineScope {
                        val settingsLoad = async { settingsStore.load() }
                        val implicitDataLoad = async { implicitDataStore.load() }
                        val authLoad = async { authStore.load() }
                        settingsLoad.await()
                        platformServices.applyAppLanguage(settingsStore.settings.value.language)
                        contentLocalization.setLanguage(settingsStore.settings.value.language)
                        implicitDataLoad.await()
                        settingsStore.migrateSourceRepositories()
                        authLoad.await()
                    }

                    database = AppDatabase(platformServices.createDatabaseDriver()).also { activeDatabase = it }
                    cookieStorage = DatabaseCookieStorage(database.database).also { activeCookieStorage = it }
                    networkClient =
                        NetworkClient(
                            cookieStorage = cookieStorage,
                            initialSettings = settingsStore.settings.value,
                            sourceUiController = sourceUiController,
                            initialWebViewUserAgent =
                                (implicitDataStore.data.value["ua"] as? JsonPrimitive)?.contentOrNull,
                        ).also { activeNetworkClient = it }
                    appUpdateService = AppUpdateService(networkClient, platformServices.versionName)
                    backupService =
                        createBackupService(
                            fileSystem = fileSystem,
                            paths = platformServices.paths,
                            databasePath = platformServices.databasePath,
                            database = database,
                            networkClient = networkClient,
                        )
                    localLibrary = LocalLibrary(fileSystem, platformServices.paths)
                    platformServices.prepareLocalLibraryDirectory(localLibrary.rootDirectory)
                    scriptSourceService =
                        createComicSourceService(
                            platformServices = platformServices,
                            fileSystem = fileSystem,
                            networkClient = networkClient,
                            sourceStateRepository = database.sources,
                            settingsStore = settingsStore,
                            sourceUiController = sourceUiController,
                        ).also { activeSourceService = it }
                    sourceService =
                        CollectionComicSourceService(
                            delegate = scriptSourceService,
                            collections = collectionRepository,
                            settingsStore = settingsStore,
                            localComics = database.localComics,
                            localLibrary = localLibrary,
                            fileSystem = fileSystem,
                            scope = scope,
                        ).also { activeSourceService = it }
                    imageRepository =
                        ImageRepository(
                            fileSystem = fileSystem,
                            paths = platformServices.paths,
                            cache = database.cache,
                            networkClient = networkClient,
                            sourceService = sourceService,
                            settingsStore = settingsStore,
                            customImageProcessor = customImageProcessor,
                        )
                    followUpdatesService =
                        FollowUpdatesService(
                            favorites = database.favorites,
                            sourceService = sourceService,
                            settingsStore = settingsStore,
                            implicitDataStore = implicitDataStore,
                            collectionRepository = collectionRepository,
                        )
                    followUpdatesTask =
                        FollowUpdatesTask(
                            execute = { folder, onlyIfDue, onProgress ->
                                if (folder != null) {
                                    settingsStore.update { settings ->
                                        settings.copy(
                                            followUpdatesFolder = folder,
                                            followUpdatesFolders = listOf(folder),
                                            followUpdatesAllFolders = false,
                                        )
                                    }
                                }
                                followUpdatesService.checkNow(onlyIfDue, onProgress)
                            },
                            hasDueItems = followUpdatesService::hasDueItems,
                            beginForeground = platformServices::beginFollowUpdatesForeground,
                            updateForeground = platformServices::updateFollowUpdatesForeground,
                            endForeground = platformServices::endFollowUpdatesForeground,
                        )
                    dataSyncService =
                        DataSyncService(
                            fileSystem = fileSystem,
                            paths = platformServices.paths,
                            database = database,
                            cookies = cookieStorage,
                            settingsStore = settingsStore,
                            implicitDataStore = implicitDataStore,
                            sourceService = scriptSourceService,
                            networkClient = networkClient,
                            backupService = backupService,
                            scope = scope,
                        ).also { activeDataSyncService = it }
                    archiveService =
                        createArchiveService(
                            fileSystem = fileSystem,
                            localLibrary = localLibrary,
                            localComicsRepository = database.localComics,
                            sourceKeys = { scriptSourceService.sources.value.map { source -> source.key } },
                        )
                    comicArchiveService =
                        ComicArchiveService(
                            fileSystem = fileSystem,
                            paths = platformServices.paths,
                            settingsStore = settingsStore,
                            networkClient = networkClient,
                            archiveService = archiveService,
                        )
                    downloadManager =
                        DownloadManager(
                            fileSystem = fileSystem,
                            repository = database.downloads,
                            localComicsRepository = database.localComics,
                            sourceService = sourceService,
                            imageRepository = imageRepository,
                            settingsStore = settingsStore,
                            localLibrary = localLibrary,
                            platformServices = platformServices,
                            networkClient = networkClient,
                            archiveService = archiveService,
                        ).also { activeDownloadManager = it }
                    collectionDownloads =
                        CollectionDownloadCoordinator(
                            collections = collectionRepository,
                            sourceService = sourceService,
                            localComics = database.localComics,
                            localLibrary = localLibrary,
                            downloadManager = downloadManager,
                        )
                    val startupWarnings = mutableListOf<String>()
                    if (legacyBackupImportPending) {
                        runCatching {
                            LegacyDataMigrator(
                                fileSystem = fileSystem,
                                paths = platformServices.paths,
                                appDatabase = database,
                                sourceKeys = emptyList(),
                            ).migrate(force = true)
                        }.onSuccess { report ->
                            if (report.failedStores.isEmpty()) {
                                LegacyFiles.clearPendingBackupImport(fileSystem, platformServices.paths)
                                AppLogger.info(
                                    "Migration",
                                    "Imported ${report.importedItems} items from a restored legacy backup",
                                )
                            } else {
                                val warning =
                                    "Some previous version data could not be imported: " +
                                        report.failedStores.joinToString()
                                startupWarnings += warning
                                AppLogger.warning("Migration", warning)
                            }
                        }.onFailure { throwable ->
                            if (throwable is CancellationException) throw throwable
                            val warning = "Previous version backup migration failed and will be retried"
                            startupWarnings += warning
                            AppLogger.error("Migration", warning, throwable)
                        }
                    }
                    homeDashboardSnapshot =
                        database.loadHomeDashboardSnapshot(settingsStore.settings.value)
                    downloadManager.initialize()
                    observeSettings()
                    resourcesActive = true
                    initialized = true
                    mutableStartupState.value = AppStartupState.Ready(startupWarnings.distinct())
                    loggingInitializationJob?.cancel()
                    loggingInitializationJob =
                        scope.launch {
                            delay(POST_STARTUP_MAINTENANCE_DELAY_MILLIS.milliseconds)
                            configurePersistentLogging()
                        }
                    maintenanceJob?.cancel()
                    maintenanceJob =
                        scope.launch {
                            delay(POST_STARTUP_MAINTENANCE_DELAY_MILLIS.milliseconds)
                            runCatching { platformServices.prepareTransientStorage() }.onFailure { throwable ->
                                if (throwable is CancellationException) throw throwable
                                AppLogger.warning("Startup", "Failed to clean transient storage", throwable)
                            }
                            runCatching(::applyRetentionPolicy).onFailure { throwable ->
                                if (throwable is CancellationException) throw throwable
                                AppLogger.warning("Startup", "Failed to apply the history retention policy", throwable)
                            }
                            runCatching {
                                trimCache(
                                    fileSystem,
                                    platformServices.paths.cacheDirectory,
                                    settingsStore.settings.value.cacheSize,
                                    database.cache,
                                )
                            }.onFailure { throwable ->
                                if (throwable is CancellationException) throw throwable
                                AppLogger.warning("Startup", "Failed to trim the image cache", throwable)
                            }
                        }
                    localizationPreparationJob?.cancel()
                    localizationPreparationJob = scope.launch { contentLocalization.prepare() }
                    sourceInitializationJob?.cancel()
                    sourceInitializationJob =
                        scope.launch {
                            val sourceWarnings = startupWarnings.toMutableList()
                            val sourcesInitialized =
                                runCatching { sourceService.initialize() }
                                    .fold(
                                        onSuccess = { true },
                                        onFailure = { throwable ->
                                            if (throwable is CancellationException) throw throwable
                                            val message =
                                                "Comic source initialization failed; retry from the comic source page"
                                            sourceWarnings += message
                                            AppLogger.error("Startup", message, throwable)
                                            false
                                        },
                                    )
                            if (
                                sourcesInitialized &&
                                legacyBackupImportPending
                            ) {
                                runCatching {
                                    val report =
                                        LegacyDataMigrator(
                                            fileSystem = fileSystem,
                                            paths = platformServices.paths,
                                            appDatabase = database,
                                            sourceKeys = scriptSourceService.sources.value.map { source -> source.key },
                                        ).migrate(force = false)
                                    if (report.failedStores.isNotEmpty()) {
                                        val warning =
                                            "Some previous version data could not be imported: " +
                                                report.failedStores.joinToString()
                                        sourceWarnings += warning
                                        AppLogger.warning("Migration", warning)
                                    } else {
                                        LegacyFiles.clearPendingBackupImport(fileSystem, platformServices.paths)
                                        if (report.importedItems > 0) {
                                            AppLogger.info(
                                                "Migration",
                                                "Imported ${report.importedItems} items from a restored legacy backup",
                                            )
                                        }
                                    }
                                }.onFailure { throwable ->
                                    if (throwable is CancellationException) throw throwable
                                    val warning = "Previous version backup migration failed and will be retried"
                                    sourceWarnings += warning
                                    AppLogger.error("Migration", warning, throwable)
                                }
                            }
                            mutableSourcesReady.value = true
                            runCatching {
                                dataSyncService.start(downloadOnStart = !legacyBackupImportPending)
                            }.onFailure { throwable ->
                                if (throwable is CancellationException) throw throwable
                                AppLogger.warning("Startup", "Failed to start data sync", throwable)
                            }
                            resumeObserverJob?.cancel()
                            resumeObserverJob =
                                scope.launch {
                                    var lastResumeSync = Clock.System.now().toEpochMilliseconds()
                                    platformServices.appResumedEvents.collect {
                                        downloadManager.onAppResumed()
                                        val now = Clock.System.now().toEpochMilliseconds()
                                        if (
                                            dataSyncService.isAutoSyncEnabled &&
                                            now - lastResumeSync >= RESUME_SYNC_INTERVAL_MILLIS
                                        ) {
                                            lastResumeSync = now
                                            dataSyncService.download()
                                        }
                                        if (platformServices.platform != AppPlatform.Android &&
                                            dataSyncService.status.value.phase == DataSyncPhase.Idle
                                        ) {
                                            followUpdatesTask.startIfDue()
                                        }
                                    }
                                }
                            followUpdatesJob?.cancel()
                            followUpdatesJob =
                                scope.launch {
                                    // Start due checks while visible. Once started, the shared task owns
                                    // its foreground lifetime and survives this collector being cancelled.
                                    uiVisible.collectLatest { visible ->
                                        if (visible) {
                                            while (true) {
                                                if (dataSyncService.status.value.phase == DataSyncPhase.Idle) {
                                                    followUpdatesTask.startIfDue()
                                                }
                                                delay(FOLLOW_UPDATES_POLL_INTERVAL_MILLIS.milliseconds)
                                            }
                                        }
                                    }
                                }
                            val distinctWarnings = sourceWarnings.distinct()
                            if (distinctWarnings != startupWarnings.distinct()) {
                                mutableStartupState.value = AppStartupState.Ready(distinctWarnings)
                            }
                            updateCheckJob?.cancel()
                            updateCheckJob =
                                scope.launch {
                                    // The daily repository refresh starts HTTP and TLS even on a local-only home page.
                                    delay(POST_STARTUP_MAINTENANCE_DELAY_MILLIS.milliseconds)
                                    runCatching { checkUpdatesIfDue() }.onFailure { throwable ->
                                        if (throwable is CancellationException) throw throwable
                                        AppLogger.warning("Startup", "Failed to check for updates", throwable)
                                    }
                                }
                        }
                } catch (throwable: Throwable) {
                    settingsObserverJob?.cancel()
                    settingsObserverJob = null
                    resumeObserverJob?.cancel()
                    resumeObserverJob = null
                    followUpdatesJob?.cancel()
                    followUpdatesJob = null
                    sourceInitializationJob?.cancel()
                    sourceInitializationJob = null
                    maintenanceJob?.cancel()
                    maintenanceJob = null
                    localizationPreparationJob?.cancel()
                    localizationPreparationJob = null
                    updateCheckJob?.cancel()
                    updateCheckJob = null
                    loggingInitializationJob?.cancel()
                    loggingInitializationJob = null
                    activeDataSyncService?.stop()
                    throwable.runCleanup { activeDownloadManager?.close() }
                    throwable.runCleanup { activeSourceService?.close() }
                    throwable.runCleanup { activeNetworkClient?.close() }
                    throwable.runCleanup { activeCookieStorage?.close() }
                    throwable.runCleanup { activeDatabase?.close() }
                    resourcesActive = false
                    if (throwable is CancellationException) throw throwable
                    AppLogger.error("Startup", "Application initialization failed", throwable)
                    configurePersistentLogging()
                    mutableStartupState.value =
                        AppStartupState.Failed(
                            message = throwable.message ?: "Application initialization failed",
                            throwable = throwable,
                        )
                }
            }
        }

    suspend fun retryInitialization() {
        if (initialized) return
        initialize()
    }

    suspend fun restoreBackup(file: PickedFile): AppResult<Unit> =
        withContext(NonCancellable + Dispatchers.Default) {
            var reloadRequired = false
            try {
                val applied =
                    initializeMutex.withLock {
                        if (!initialized || !resourcesActive) {
                            return@withLock AppResult.Failure("Application is not ready")
                        }
                        when (val staged = backupService.stageRestore(file)) {
                            is AppResult.Failure -> return@withLock staged
                            is AppResult.Success -> Unit
                        }

                        reloadRequired = true
                        mutableRestoreInProgress.value = true
                        mutableStartupState.value = AppStartupState.Loading
                        mutableSourcesReady.value = false
                        initialized = false
                        yield()
                        try {
                            stopRuntimeResources()
                        } catch (throwable: Throwable) {
                            AppLogger.error("Backup", "Could not stop application resources for restore", throwable)
                            mutableStartupState.value =
                                AppStartupState.Failed(
                                    message = throwable.message ?: "Could not prepare the application for restore",
                                    throwable = throwable,
                                )
                            return@withLock AppResult.Failure(
                                message = throwable.message ?: "Could not prepare the application for restore",
                                throwable = throwable,
                            )
                        }
                        applyPendingRestore(fileSystem, platformServices.paths, platformServices.databasePath)
                    }
                if (!reloadRequired || startupState.value is AppStartupState.Failed) {
                    return@withContext applied
                }

                initialize()
                val startupFailure = startupState.value as? AppStartupState.Failed
                if (startupFailure != null) {
                    AppResult.Failure(startupFailure.message, startupFailure.throwable)
                } else {
                    applied
                }
            } finally {
                if (reloadRequired) mutableRestoreInProgress.value = false
            }
        }

    suspend fun importLegacyData(): AppResult<com.lings.venera.data.LegacyMigrationReport> =
        initializeMutex.withLock {
            if (!initialized) return@withLock AppResult.Failure("Application is not ready")
            if (!LegacyFiles.hasImportableData(fileSystem, platformServices.paths)) {
                return@withLock AppResult.Failure("No previous version data was found")
            }

            val importFailures = mutableListOf<String>()
            val legacySettings = LegacyFiles.findExternalFile(fileSystem, platformServices.paths, "appdata.json")
            val legacyImplicit = LegacyFiles.findExternalFile(fileSystem, platformServices.paths, "implicitData.json")
            val legacyAuth = LegacyFiles.findExternalFile(fileSystem, platformServices.paths, "auth.json")
            LegacyFiles.prepare(fileSystem, platformServices.paths)
            if (legacySettings != null && !settingsStore.importFrom(legacySettings)) importFailures += "appdata.json"
            if (legacyImplicit != null && !implicitDataStore.importFrom(legacyImplicit)) {
                importFailures += "implicitData.json"
            }
            if (legacyAuth != null && !authStore.importFrom(legacyAuth)) importFailures += "auth.json"

            runCatching { sourceService.reload() }
                .onFailure { throwable ->
                    AppLogger.warning("Migration", "Failed to reload imported comic sources", throwable)
                    importFailures += "comic_source"
                }
            val report =
                LegacyDataMigrator(
                    fileSystem = fileSystem,
                    paths = platformServices.paths,
                    appDatabase = database,
                    sourceKeys = scriptSourceService.sources.value.map { source -> source.key },
                ).migrate(force = true)
            AppResult.Success(report.copy(failedStores = (report.failedStores + importFailures).distinct()))
        }

    private suspend fun stopRuntimeResources() {
        sourceInitializationJob?.cancelAndJoin()
        sourceInitializationJob = null
        resumeObserverJob?.cancelAndJoin()
        resumeObserverJob = null
        followUpdatesJob?.cancelAndJoin()
        followUpdatesJob = null
        settingsObserverJob?.cancelAndJoin()
        settingsObserverJob = null
        maintenanceJob?.cancelAndJoin()
        maintenanceJob = null
        localizationPreparationJob?.cancelAndJoin()
        localizationPreparationJob = null
        updateCheckJob?.cancelAndJoin()
        updateCheckJob = null
        loggingInitializationJob?.cancelAndJoin()
        loggingInitializationJob = null
        if (!resourcesActive) return

        if (::followUpdatesTask.isInitialized) followUpdatesTask.closeAndJoin()
        dataSyncService.stopAndAwaitIdle()
        downloadManager.closeAndJoin()
        runCatching { sourceService.close() }.onFailure { throwable ->
            AppLogger.warning("Backup", "Could not close the comic source runtime before restore", throwable)
        }
        runCatching { networkClient.close() }.onFailure { throwable ->
            AppLogger.warning("Backup", "Could not close the network client before restore", throwable)
        }
        runCatching { cookieStorage.close() }.onFailure { throwable ->
            AppLogger.warning("Backup", "Could not close cookie storage before restore", throwable)
        }
        database.close()
        resourcesActive = false
    }

    private fun applyRetentionPolicy() {
        val days = settingsStore.settings.value.historyRetentionDays
        if (days <= 0) return
        val threshold = Clock.System.now().toEpochMilliseconds() - days * 24L * 60L * 60L * 1_000L
        database.history.clearBefore(threshold)
    }

    private suspend fun checkUpdatesIfDue() {
        val now = Clock.System.now().toEpochMilliseconds()
        val lastCheck =
            (implicitDataStore.data.value[LAST_UPDATE_CHECK_KEY] as? JsonPrimitive)
                ?.contentOrNull
                ?.toLongOrNull() ?: 0L
        if (now - lastCheck < UPDATE_CHECK_INTERVAL_MILLIS) return
        implicitDataStore.put(LAST_UPDATE_CHECK_KEY, JsonPrimitive(now))
        sourceService.refreshRepositories().forEach { catalog ->
            catalog.error?.let { error ->
                AppLogger.warning("Update", "Failed to check comic source repository: $error")
            }
        }
        if (settingsStore.settings.value.checkUpdateOnStart) {
            val appResult = appUpdateService.check()
            if (appResult is AppResult.Failure) {
                AppLogger.warning(
                    "Update",
                    "Failed to check application updates: ${appResult.message}",
                )
            }
        }
    }

    private fun observeSettings() {
        var cacheSize = settingsStore.settings.value.cacheSize
        var language = settingsStore.settings.value.language
        settingsObserverJob?.cancel()
        resumeObserverJob?.cancel()
        settingsObserverJob =
            scope.launch {
                settingsStore.settings.drop(1).collectLatest { settings ->
                    runCatching { networkClient.updateSettings(settings) }.onFailure { throwable ->
                        if (throwable is CancellationException) throw throwable
                        AppLogger.warning("Settings", "Failed to apply network settings", throwable)
                    }
                    if (cacheSize != settings.cacheSize) {
                        runCatching {
                            trimCache(
                                fileSystem,
                                platformServices.paths.cacheDirectory,
                                settings.cacheSize,
                                database.cache,
                            )
                            // A subsequent setting change can cancel this scan via collectLatest.
                            cacheSize = settings.cacheSize
                        }.onFailure { throwable ->
                            if (throwable is CancellationException) throw throwable
                            AppLogger.warning("Settings", "Failed to apply the cache size limit", throwable)
                        }
                    }
                    if (language != settings.language) {
                        language = settings.language
                        platformServices.applyAppLanguage(language)
                        contentLocalization.setLanguage(language)
                        contentLocalization.prepare()
                    }
                }
            }
    }

    private fun configurePersistentLogging() {
        runCatching {
            AppLogger.configurePersistentFile(
                ((platformServices.paths.externalDirectory ?: platformServices.paths.dataDirectory) / "logs.txt")
                    .toString(),
            )
        }.onFailure { throwable ->
            runCatching { AppLogger.warning("Startup", "Failed to configure persistent logging", throwable) }
                .onFailure(throwable::addSuppressed)
        }
    }

    override fun close() {
        initializationJob?.cancel()
        settingsObserverJob?.cancel()
        followUpdatesJob?.cancel()
        loggingInitializationJob?.cancel()
        if (::followUpdatesTask.isInitialized) followUpdatesTask.close()
        scope.cancel()
        if (resourcesActive) {
            dataSyncService.stop()
            sourceService.close()
            downloadManager.close()
            networkClient.close()
            cookieStorage.close()
            database.close()
            resourcesActive = false
        }
        customImageProcessor.close()
        platformServices.close()
        AppLogger.closePersistentFile()
    }
}

private const val RESUME_SYNC_INTERVAL_MILLIS = 10L * 60L * 1_000L
private const val FOLLOW_UPDATES_POLL_INTERVAL_MILLIS = 10L * 60L * 1_000L
private const val UPDATE_CHECK_INTERVAL_MILLIS = 24L * 60L * 60L * 1_000L
private const val POST_STARTUP_MAINTENANCE_DELAY_MILLIS = 1_000L
private const val LAST_UPDATE_CHECK_KEY = "lastCheckUpdate"
