@file:Suppress("ktlint:standard:max-line-length")

package com.lings.venera.source

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.JavaScriptRuntime
import com.lings.venera.core.array
import com.lings.venera.core.boolean
import com.lings.venera.core.compareVersionStrings
import com.lings.venera.core.int
import com.lings.venera.core.obj
import com.lings.venera.core.runCleanup
import com.lings.venera.core.string
import com.lings.venera.data.SourceStateRepository
import com.lings.venera.data.StoredComicSource
import com.lings.venera.generated.resources.Res
import com.lings.venera.model.ArchiveInfo
import com.lings.venera.model.CategoryDefinition
import com.lings.venera.model.CategoryItem
import com.lings.venera.model.CategoryPart
import com.lings.venera.model.Comic
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.Comment
import com.lings.venera.model.CommentPage
import com.lings.venera.model.ExplorePageContent
import com.lings.venera.model.ExplorePageDefinition
import com.lings.venera.model.ExploreSection
import com.lings.venera.model.ImageLoadingConfig
import com.lings.venera.model.NetworkFavoriteFolder
import com.lings.venera.model.OptionGroup
import com.lings.venera.model.PageJumpTarget
import com.lings.venera.model.SelectOption
import com.lings.venera.model.SourceAccountDefinition
import com.lings.venera.model.SourceAccountInfoItem
import com.lings.venera.model.SourceFavoritesDefinition
import com.lings.venera.model.SourceIndexEntry
import com.lings.venera.model.SourceSettingDefinition
import com.lings.venera.model.ThumbnailPage
import com.lings.venera.network.NetworkClient
import com.lings.venera.network.NetworkRequest
import com.lings.venera.platform.PlatformServices
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okio.FileSystem
import okio.Path
import java.net.URI
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal const val SOURCE_INFO_CACHE_KEY = "__venera_internal_source_info_v1"

fun createComicSourceService(
    platformServices: PlatformServices,
    fileSystem: FileSystem,
    networkClient: NetworkClient,
    sourceStateRepository: SourceStateRepository,
    settingsStore: SettingsStore,
    sourceUiController: SourceUiController = SourceUiController(),
    sourceInitTimeout: Duration = DEFAULT_SOURCE_INIT_TIMEOUT,
): ComicSourceService =
    JvmComicSourceService(
        platformServices = platformServices,
        fileSystem = fileSystem,
        networkClient = networkClient,
        sourceStateRepository = sourceStateRepository,
        settingsStore = settingsStore,
        sourceUiController = sourceUiController,
        sourceInitTimeout = sourceInitTimeout,
    )

/** Bounds an async source init(), which runs while the shared engine mutex is held. */
internal val DEFAULT_SOURCE_INIT_TIMEOUT: Duration = 15.seconds

private class JvmComicSourceService(
    private val platformServices: PlatformServices,
    private val fileSystem: FileSystem,
    private val networkClient: NetworkClient,
    private val sourceStateRepository: SourceStateRepository,
    private val settingsStore: SettingsStore,
    sourceUiController: SourceUiController,
    private val sourceInitTimeout: Duration,
) : ComicSourceService {
    private val sourceDirectory = platformServices.paths.dataDirectory / "comic_source"

    // Loading incompatible bytecode can hang in native code before the recompile fallback runs.
    private val bytecodeCacheDirectory = platformServices.paths.cacheDirectory / "quickjs_bytecode" / QUICKJS_KT_VERSION
    private val mutex = Mutex()
    private val mutationMutex = Mutex()
    private val runtimeLifecycleLock = Any()
    private var closed = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val bridge =
        SourceHostBridge(
            platformServices = platformServices,
            networkClient = networkClient,
            sourceStateRepository = sourceStateRepository,
            settingsStore = settingsStore,
            sourceUiController = sourceUiController,
            onLoadingCancelled = { id ->
                scope.launch {
                    mutex.withLock {
                        runCatching {
                            if (quickJs != null) {
                                evaluateDispatch<Any?>(
                                    bytecodes().cancelLoading,
                                    buildJsonObject { put("loadingId", id) },
                                )
                            }
                        }.onFailure { throwable ->
                            throwable.rethrowIfFatal()
                            if (throwable is CancellationException) throw throwable
                            AppLogger.warning("ComicSource", "Failed to cancel source loading", throwable)
                        }
                    }
                }
            },
        )

    private val cachedRegistry = loadCachedSourceRegistry()
    private val mutableSources = MutableStateFlow(cachedRegistry.sources)
    override val sources: StateFlow<List<ComicSourceInfo>> = mutableSources.asStateFlow()

    private val mutableAvailableUpdates = MutableStateFlow<Map<String, SourceIndexEntry>>(emptyMap())
    override val availableUpdates: StateFlow<Map<String, SourceIndexEntry>> = mutableAvailableUpdates.asStateFlow()

    @Volatile
    private var quickJs: JavaScriptRuntime? = null
    private var imageResponseInput = ByteArray(0)
    private var invocationInput = ""
    private var dispatchBytecodes: SourceDispatchBytecodes? = null
    private val functionExistsCache = mutableMapOf<SourceMemberKey, Boolean>()
    private val runtimeLoadedSourceKeys = mutableSetOf<String>()
    private val loadedIndexes = mutableMapOf<String, List<SourceIndexEntry>>()
    private val indexErrors = mutableMapOf<String, String>()
    private val loadingIndexes = mutableSetOf<String>()
    private val indexRequests = mutableMapOf<String, Long>()
    private var observedRepositories = settingsStore.settings.value.comicSourceRepositories
    private val mutableRepositoryCatalogs = MutableStateFlow(observedRepositories.map { RepositoryCatalog(it) })
    override val repositoryCatalogs: StateFlow<List<RepositoryCatalog>> = mutableRepositoryCatalogs.asStateFlow()
    private val mutableSourceBindings = MutableStateFlow<Map<String, SourceBindingState>>(emptyMap())
    override val sourceBindings: StateFlow<Map<String, SourceBindingState>> = mutableSourceBindings.asStateFlow()
    private var sourceFilesByKey = cachedRegistry.sourceFilesByKey
    private var canInitializeLazily = cachedRegistry.complete

    @Volatile
    private var categoryCache = emptyMap<String, CategoryDefinition>()

    init {
        scope.launch {
            settingsStore.settings.map { it.comicSourceRepositories }.distinctUntilChanged().collect {
                mutex.withLock {
                    synchronizeRepositoriesLocked()
                    refreshAvailableUpdatesLocked()
                }
            }
        }
        scope.launch {
            sourceStateRepository.changes.collect {
                mutex.withLock { refreshAvailableUpdatesLocked() }
            }
        }
    }

    override suspend fun initialize() {
        settingsStore.migrateSourceRepositories()
        withContext(Dispatchers.Default) {
            mutex.withLock {
                if (canInitializeLazily) {
                    initializeRuntimeLocked()
                } else {
                    reloadLocked()
                }
                synchronizeRepositoriesLocked()
                refreshAvailableUpdatesLocked()
            }
        }
    }

    override suspend fun reload() {
        withContext(Dispatchers.Default) {
            mutex.withLock {
                reloadLocked()
            }
        }
    }

    override suspend fun refreshRepositories(): List<RepositoryCatalog> {
        settingsStore.migrateSourceRepositories()
        val repositories =
            mutex.withLock {
                synchronizeRepositoriesLocked()
                settingsStore.settings.value.comicSourceRepositories
                    .toList()
            }
        coroutineScope {
            repositories.filter { it.enabled }.map { repository -> async { loadIndex(repository.url) } }.awaitAll()
        }
        return mutex.withLock {
            synchronizeRepositoriesLocked()
            refreshAvailableUpdatesLocked()
            mutableRepositoryCatalogs.value
        }
    }

    override suspend fun saveRepository(repositoryId: String?, name: String, url: String): AppResult<SourceRepository> =
        sourceMutation("save source repository") {
            require(repositoryId == null || repositoryId.isNotBlank()) { "Invalid source repository identity" }
            val canonical =
                requireNotNull(
                    canonicalSourceUrl(url),
                ) { "Enter a valid HTTP or HTTPS catalog URL without credentials or a fragment" }
            var saved: SourceRepository? = null
            settingsStore.update { settings ->
                val repositories = settings.comicSourceRepositories
                require(repositories.none { it.id != repositoryId && canonicalSourceUrl(it.url) == canonical }) {
                    "This source repository already exists"
                }
                val previous =
                    repositoryId?.let { id ->
                        requireNotNull(repositories.singleOrNull { it.id == id }) { "Repository no longer exists" }
                    }
                // A newly added repository never revives pins belonging to a deleted repository.
                val id = previous?.id ?: UUID.randomUUID().toString()
                val repository =
                    SourceRepository(
                        id,
                        name.trim().ifEmpty { defaultSourceRepositoryName(canonical) },
                        canonical,
                        previous?.enabled ?: true,
                    )
                saved = repository
                settings.copy(
                    comicSourceRepositories =
                        if (previous ==
                            null
                        ) {
                            repositories + repository
                        } else {
                            repositories.map { if (it.id == id) repository else it }
                        },
                    comicSourceRepositoriesMigrated = true,
                )
            }
            mutex.withLock {
                synchronizeRepositoriesLocked()
                refreshAvailableUpdatesLocked()
            }
            requireNotNull(saved)
        }

    override suspend fun setRepositoryEnabled(id: String, enabled: Boolean): AppResult<Unit> =
        sourceMutation("change source repository") {
            require(id.isNotBlank()) { "Invalid source repository identity" }
            settingsStore.update { settings ->
                require(settings.comicSourceRepositories.count { it.id == id } == 1) { "Repository no longer exists" }
                settings.copy(
                    comicSourceRepositories =
                        settings.comicSourceRepositories.map {
                            if (it.id ==
                                id
                            ) {
                                it.copy(enabled = enabled)
                            } else {
                                it
                            }
                        },
                )
            }
            mutex.withLock {
                synchronizeRepositoriesLocked()
                refreshAvailableUpdatesLocked()
            }
        }

    override suspend fun removeRepository(id: String): AppResult<Unit> =
        sourceMutation("remove source repository") {
            settingsStore.update { settings ->
                require(settings.comicSourceRepositories.count { it.id == id } == 1) {
                    "Repository identity is ambiguous or no longer exists. No repositories were removed."
                }
                settings.copy(
                    comicSourceRepositories =
                        settings.comicSourceRepositories.filterNot {
                            it.id == id
                        },
                    comicSourceRepositoriesMigrated = true,
                )
            }
            // Bindings deliberately survive as tombstones. No alternative maintainer is selected.
            mutex.withLock {
                synchronizeRepositoriesLocked()
                refreshAvailableUpdatesLocked()
            }
        }

    override suspend fun bindSource(sourceKey: String, candidate: SourceCatalogEntry): AppResult<Unit> =
        sourceMutation("bind $sourceKey") {
            mutex.withLock {
                requireSource(sourceKey)
                require(sourceKey == candidate.entry.key) { "The selected script belongs to another source" }
                val repository =
                    requireRepository(
                        candidate.repository.id,
                        requireNotNull(canonicalSourceUrl(candidate.repository.url)),
                    )
                val current =
                    loadedIndexes[repository.url].orEmpty().firstOrNull {
                        it == candidate.entry && resolveSourceDownloadUrl(repository.url, it) == candidate.scriptUrl
                    }
                require(current != null && repository.url !in indexErrors && repository.url !in loadingIndexes) {
                    "The catalog changed or is unavailable. Refresh it and select the script again."
                }
                val binding = SourceBinding(repository.id, repository.url, candidate.scriptUrl)
                require(parseSourceBinding(binding.encoded()) is SourceBindingState.Bound) { "Invalid source binding" }
                sourceStateRepository.putData(sourceKey, SOURCE_BINDING_KEY, binding.encoded())
                refreshAvailableUpdatesLocked()
            }
        }

    override suspend fun loadIndex(url: String): AppResult<List<SourceIndexEntry>> =
        result("load source index") {
            val canonical = requireNotNull(canonicalSourceUrl(url)) { "Invalid source catalog URL" }
            val (request, repository) =
                mutex.withLock {
                    synchronizeRepositoriesLocked()
                    val repository = configuredRepositoryForUrl(canonical)
                    require(repository == null || repository.enabled) { "Source repository is disabled" }
                    val generation = (indexRequests[canonical] ?: 0L) + 1L
                    indexRequests[canonical] = generation
                    loadingIndexes += canonical
                    loadedIndexes.remove(canonical)
                    indexErrors.remove(canonical)
                    publishRepositoryCatalogsLocked()
                    refreshAvailableUpdatesLocked()
                    generation to repository
                }
            try {
                val body = downloadSourceText(canonical)
                val root = AppJson.parseToJsonElement(body) as? JsonArray ?: error("Source index must be an array")
                val entries =
                    root
                        .mapIndexedNotNull { index, element ->
                            runCatching {
                                AppJson.decodeFromJsonElement(SourceIndexEntry.serializer(), element).also { entry ->
                                    require(SOURCE_KEY_REGEX.matches(entry.key)) { "Invalid source key: ${entry.key}" }
                                    requireScriptSourceKey(entry.key)
                                    require(entry.name.isNotBlank()) { "Source name is empty" }
                                    require(entry.version.isNotBlank()) { "Source version is empty" }
                                    requireNotNull(
                                        resolveSourceDownloadUrl(canonical, entry),
                                    ) { "Source script URL is invalid" }
                                }
                            }.onFailure { throwable ->
                                AppLogger.warning("ComicSource", "Ignored invalid source index entry $index", throwable)
                            }.getOrNull()
                        }.distinctBy { it.key to resolveSourceDownloadUrl(canonical, it) }
                mutex.withLock {
                    require(indexRequests[canonical] == request && repositoryStillMatches(repository)) {
                        "The source repository changed while its catalog was loading"
                    }
                    loadedIndexes[canonical] = entries
                    loadingIndexes -= canonical
                    indexErrors.remove(canonical)
                    publishRepositoryCatalogsLocked()
                    refreshAvailableUpdatesLocked()
                }
                entries
            } catch (failure: Throwable) {
                withContext(NonCancellable) {
                    mutex.withLock {
                        if (indexRequests[canonical] == request) {
                            loadedIndexes.remove(canonical)
                            loadingIndexes -= canonical
                            if (failure !is CancellationException) {
                                indexErrors[canonical] =
                                    failure.message ?: "Catalog unavailable"
                            }
                            publishRepositoryCatalogsLocked()
                            refreshAvailableUpdatesLocked()
                        }
                    }
                }
                throw failure
            }
        }

    override suspend fun install(entry: SourceIndexEntry, indexUrl: String): AppResult<ComicSourceInfo> =
        sourceMutation("install ${entry.key}") {
            requireScriptSourceKey(entry.key)
            val canonical = requireNotNull(canonicalSourceUrl(indexUrl)) { "Invalid source catalog URL" }
            val downloadUrl =
                requireNotNull(
                    resolveSourceDownloadUrl(canonical, entry),
                ) { "Source index does not contain a valid download URL" }
            val repository =
                mutex.withLock {
                    synchronizeRepositoriesLocked()
                    require(
                        mutableSources.value.none {
                            it.key == entry.key
                        },
                    ) { "This source is installed. Explicitly bind it before changing its repository." }
                    require(
                        loadedIndexes[canonical].orEmpty().any { it == entry } && canonical !in indexErrors &&
                            canonical !in loadingIndexes,
                    ) {
                        "The catalog changed. Refresh it and select the script again."
                    }
                    configuredRepositoryForUrl(canonical)
                } ?: run {
                    // The explicit install URL is also an explicit origin. Keep it discoverable for future updates.
                    var added: SourceRepository? = null
                    settingsStore.update { settings ->
                        val existing = configuredRepositoryForUrl(canonical, settings.comicSourceRepositories)
                        if (existing != null) {
                            added = existing
                            settings
                        } else {
                            val id = UUID.randomUUID().toString()
                            val created = SourceRepository(id, defaultSourceRepositoryName(canonical), canonical)
                            added = created
                            settings.copy(
                                comicSourceRepositories = settings.comicSourceRepositories + created,
                                comicSourceRepositoriesMigrated = true,
                            )
                        }
                    }
                    requireNotNull(added)
                }
            val binding = SourceBinding(repository.id, canonical, downloadUrl)
            mutex.withLock {
                requireRepository(binding.repositoryId, binding.indexUrl)
                require(
                    loadedIndexes[canonical].orEmpty().any {
                        it == entry
                    },
                ) { "The catalog changed. Refresh it and select the script again." }
            }
            val fileName =
                entry.fileName?.let(::sourceScriptFileName)?.takeIf(String::isNotBlank)
                    ?: URI(downloadUrl).path.substringAfterLast('/').takeIf(String::isNotBlank)
                    ?: "${entry.key}.js"
            installCodeOrThrow(
                fileName,
                downloadSourceText(downloadUrl),
                entry.key,
                minimumVersion = entry.version,
                bindingToInstall = binding,
                beforeCommit = {
                    requireRepository(binding.repositoryId, binding.indexUrl)
                    require(
                        loadedIndexes[canonical].orEmpty().any { it == entry } && canonical !in indexErrors &&
                            canonical !in loadingIndexes,
                    ) {
                        "The catalog changed during installation. Refresh it and select the script again."
                    }
                },
            )
        }

    override suspend fun installCode(
        fileName: String,
        code: String,
    ): AppResult<ComicSourceInfo> = sourceMutation("install $fileName") { installCodeOrThrow(fileName, code) }

    override suspend fun saveSourceCode(sourceKey: String, code: String): AppResult<ComicSourceInfo> =
        sourceMutation("save $sourceKey") {
            val source = mutex.withLock { requireSource(sourceKey) }
            installCodeOrThrow(source.fileName, code, expectedSourceKey = sourceKey, requireExisting = true)
        }

    override suspend fun sourceCode(sourceKey: String): AppResult<String> =
        result("read source code for $sourceKey") {
            mutex.withLock {
                val source = requireSource(sourceKey)
                val path = sourceDirectory / source.fileName
                require(fileSystem.exists(path)) { "Source file does not exist: ${source.fileName}" }
                fileSystem.read(path) { readUtf8() }
            }
        }

    override suspend fun update(sourceKey: String): AppResult<ComicSourceInfo> =
        sourceMutation("update $sourceKey") {
            val (source, bindingState) = mutex.withLock { requireSource(sourceKey) to bindingFor(sourceKey) }
            val target =
                when (bindingState) {
                    SourceBindingState.Invalid -> {
                        error("The source binding is damaged. Explicitly bind this source again before updating.")
                    }

                    SourceBindingState.Unbound -> {
                        val url =
                            requireNotNull(source.updateUrl?.let(::canonicalSourceUrl)) {
                                "No valid update URL. Select a repository and bind this source first."
                            }
                        val entry = mutex.withLock { legacyEntryFor(sourceKey, url) }
                        url to entry
                    }

                    is SourceBindingState.Bound -> {
                        val binding = bindingState.binding
                        mutex.withLock { requireRepository(binding.repositoryId, binding.indexUrl) }
                        when (val result = loadIndex(binding.indexUrl)) {
                            is AppResult.Failure -> error(result.message)
                            is AppResult.Success -> Unit
                        }
                        val entry =
                            mutex.withLock {
                                requireRepository(binding.repositoryId, binding.indexUrl)
                                requireNotNull(boundEntryFor(sourceKey, binding)) {
                                    "The pinned script is missing or unavailable. Explicitly bind another script to change it."
                                }
                            }
                        binding.scriptUrl to entry
                    }
                }
            installCodeOrThrow(
                source.fileName,
                downloadSourceText(target.first),
                expectedSourceKey = sourceKey,
                minimumVersion = target.second?.version,
                newerThan = source.version,
                requireExisting = true,
                beforeCommit = {
                    require(bindingFor(sourceKey) == bindingState) { "The source binding changed during this update" }
                    if (bindingState is SourceBindingState.Bound) {
                        requireRepository(bindingState.binding.repositoryId, bindingState.binding.indexUrl)
                        require(boundEntryFor(sourceKey, bindingState.binding) == target.second) {
                            "The pinned catalog changed during this update"
                        }
                    }
                },
            )
        }

    private fun requireSource(sourceKey: String): ComicSourceInfo =
        mutableSources.value.firstOrNull { it.key == sourceKey } ?: error("Unknown source: $sourceKey")

    private suspend fun downloadSourceText(url: String): String {
        val response =
            networkClient.request(
                NetworkRequest(
                    url,
                    headers =
                        mapOf(
                            "Cache-Control" to "no-cache",
                            "Pragma" to "no-cache",
                        ),
                ),
            )
        require(response.status in 200..299) { "Source download failed: HTTP ${response.status}" }
        return response.body.decodeToString().removePrefix("\uFEFF").also {
            require(it.isNotBlank()) { "Source download returned an empty response" }
        }
    }

    private fun bindingFor(sourceKey: String): SourceBindingState =
        parseSourceBinding(
            sourceStateRepository.getData(sourceKey, SOURCE_BINDING_KEY),
        )

    private fun configuredRepositoryForUrl(
        url: String,
        repositories: List<SourceRepository> = settingsStore.settings.value.comicSourceRepositories,
    ): SourceRepository? {
        val matches = repositories.filter { canonicalSourceUrl(it.url) == url }
        require(matches.size <= 1) { "Duplicate source repository URL" }
        return matches.singleOrNull()?.also { repository ->
            require(repository.id.isNotBlank() && repositories.count { it.id == repository.id } == 1) {
                "Invalid or duplicate source repository identity"
            }
        }
    }

    private fun requireRepository(id: String, url: String): SourceRepository {
        require(id.isNotBlank()) { "Invalid source repository identity" }
        val repository =
            requireNotNull(
                settingsStore.settings.value.comicSourceRepositories
                    .singleOrNull { it.id == id },
            ) {
                "The pinned source repository was removed. Explicitly bind another repository to change it."
            }
        require(repository.enabled) { "The pinned source repository is disabled" }
        require(canonicalSourceUrl(repository.url) == url) {
            "The source repository URL changed. Explicitly bind this source again."
        }
        require(
            settingsStore.settings.value.comicSourceRepositories.count {
                canonicalSourceUrl(it.url) == url
            } == 1,
        ) { "Duplicate source repository URL" }
        return repository.copy(url = url)
    }

    private fun repositoryStillMatches(repository: SourceRepository?): Boolean =
        repository == null ||
            settingsStore.settings.value.comicSourceRepositories
                .singleOrNull { it.id == repository.id } == repository

    private fun synchronizeRepositoriesLocked() {
        val repositories = settingsStore.settings.value.comicSourceRepositories
        observedRepositories.forEach { old ->
            val current = repositories.singleOrNull { it.id == old.id }
            if (current == null || current.url != old.url || current.enabled != old.enabled) {
                canonicalSourceUrl(old.url)?.let { url ->
                    indexRequests[url] = (indexRequests[url] ?: 0L) + 1L
                    loadedIndexes.remove(url)
                    indexErrors.remove(url)
                    loadingIndexes.remove(url)
                }
            }
        }
        observedRepositories = repositories
        publishRepositoryCatalogsLocked()
    }

    private fun publishRepositoryCatalogsLocked() {
        val repositories = settingsStore.settings.value.comicSourceRepositories
        mutableRepositoryCatalogs.value =
            repositories.map { repository ->
                val url = canonicalSourceUrl(repository.url)
                val invalid =
                    url == null || repository.id.isBlank() || repositories.count { it.id == repository.id } != 1 ||
                        repositories.count { canonicalSourceUrl(it.url) == url } != 1
                RepositoryCatalog(
                    repository,
                    entries =
                        if (!invalid && repository.enabled && url !in indexErrors &&
                            url !in loadingIndexes
                        ) {
                            loadedIndexes[url].orEmpty().map {
                                SourceCatalogEntry(
                                    repository,
                                    it,
                                    requireNotNull(resolveSourceDownloadUrl(requireNotNull(url), it)),
                                )
                            }
                        } else {
                            emptyList()
                        },
                    loading = repository.enabled && url in loadingIndexes,
                    error = if (invalid) "Invalid or duplicate source repository" else indexErrors[url],
                    loaded = !invalid && repository.enabled && url in loadedIndexes,
                )
            }
    }

    private fun boundEntryFor(sourceKey: String, binding: SourceBinding): SourceIndexEntry? {
        if (runCatching { requireRepository(binding.repositoryId, binding.indexUrl) }.isFailure) return null
        if (binding.indexUrl in indexErrors || binding.indexUrl in loadingIndexes) return null
        return loadedIndexes[binding.indexUrl].orEmpty().firstOrNull {
            it.key == sourceKey &&
                resolveSourceDownloadUrl(binding.indexUrl, it) == binding.scriptUrl
        }
    }

    private fun legacyEntryFor(sourceKey: String, scriptUrl: String): SourceIndexEntry? =
        loadedIndexes.entries
            .asSequence()
            .filter { it.key !in indexErrors && it.key !in loadingIndexes }
            .flatMap { (url, entries) ->
                entries.asSequence().filter {
                    it.key == sourceKey &&
                        resolveSourceDownloadUrl(url, it) == scriptUrl
                }
            }.firstOrNull()

    private fun refreshAvailableUpdatesLocked() {
        val bindings = mutableSources.value.associate { it.key to bindingFor(it.key) }
        mutableSourceBindings.value = bindings
        mutableAvailableUpdates.value =
            mutableSources.value
                .mapNotNull { source ->
                    val entry =
                        when (val state = bindings.getValue(source.key)) {
                            is SourceBindingState.Bound -> {
                                boundEntryFor(source.key, state.binding)
                            }

                            SourceBindingState.Unbound -> {
                                source.updateUrl
                                    ?.let(
                                        ::canonicalSourceUrl,
                                    )?.let { legacyEntryFor(source.key, it) }
                            }

                            SourceBindingState.Invalid -> {
                                null
                            }
                        }
                    entry?.takeIf { compareVersionStrings(it.version, source.version) > 0 }?.let { source.key to it }
                }.toMap()
    }

    private suspend fun <T> sourceMutation(operation: String, block: suspend () -> T): AppResult<T> =
        result(operation) {
            check(mutationMutex.tryLock()) { "Another source change is in progress. Please wait and try again." }
            try {
                block()
            } finally {
                mutationMutex.unlock()
            }
        }

    override suspend fun remove(sourceKey: String): AppResult<Unit> =
        sourceMutation("remove $sourceKey") {
            mutex.withLock {
                val source =
                    mutableSources.value.firstOrNull { it.key == sourceKey }
                        ?: error("Unknown source: $sourceKey")
                clearLegacySourceData(sourceKey)
                sourceFilesByKey[sourceKey]
                    .orEmpty()
                    .ifEmpty { listOf(source.fileName) }
                    .distinct()
                    .forEach { fileName ->
                        val file = sourceDirectory / fileName
                        if (fileSystem.exists(file)) fileSystem.delete(file)
                    }
                sourceStateRepository.remove(sourceKey)
                reloadLocked()
            }
        }

    override suspend fun setEnabled(sourceKey: String, enabled: Boolean) {
        mutex.withLock {
            requireSource(sourceKey)
            sourceStateRepository.setEnabled(sourceKey, enabled)
            mutableSources.value =
                mutableSources.value.map { source ->
                    if (source.key == sourceKey) source.copy(enabled = enabled) else source
                }
        }
    }

    override suspend fun explore(
        sourceKey: String,
        pageIndex: Int,
        page: Int,
        next: String?,
    ): AppResult<ExplorePageContent> =
        resultFromCall(sourceKey, "explore[$pageIndex]") {
            val type =
                readLocked(sourceKey, listOf("explore", pageIndex, "type")).primitiveContent()
                    ?: "multiPageComicList"
            val hasPageLoader = functionExistsLocked(sourceKey, listOf("explore", pageIndex, "load"))
            val useNext =
                type == "multiPageComicList" && !hasPageLoader &&
                    functionExistsLocked(sourceKey, listOf("explore", pageIndex, "loadNext"))
            val path = listOf("explore", pageIndex, if (useNext) "loadNext" else "load")
            val arguments =
                when {
                    useNext -> listOf(json(next))
                    type == "singlePageWithMultiPart" || type == "multiPartPage" -> emptyList()
                    else -> listOf(json(page))
                }
            val parsed = parseExplore(callLocked(sourceKey, path, arguments), sourceKey).copy(usesNext = useNext)
            if (type == "singlePageWithMultiPart" || type == "multiPartPage") {
                parsed.copy(maxPage = 1)
            } else {
                parsed
            }
        }

    override suspend fun search(
        sourceKey: String,
        keyword: String,
        options: List<String>,
        page: Int,
        next: String?,
    ): AppResult<ComicPage> =
        resultFromCall(sourceKey, "search") {
            val useNext =
                !functionExistsLocked(sourceKey, listOf("search", "load")) &&
                    functionExistsLocked(sourceKey, listOf("search", "loadNext"))
            val path = listOf("search", if (useNext) "loadNext" else "load")
            val args =
                if (useNext) {
                    listOf(json(keyword), options.toJsonElement(), json(next))
                } else {
                    listOf(json(keyword), options.toJsonElement(), json(page))
                }
            parseComicPage(callLocked(sourceKey, path, args), sourceKey, usesNext = useNext)
        }

    override suspend fun searchOptions(sourceKey: String): AppResult<List<OptionGroup>> =
        resultFromCall(sourceKey, "search options") {
            parseOptionGroups(readLocked(sourceKey, listOf("search", "optionList")))
        }

    override suspend fun loadDetails(sourceKey: String, comicId: String): AppResult<ComicDetails> =
        resultFromCall(sourceKey, "comic.loadInfo") {
            val value = callLocked(sourceKey, listOf("comic", "loadInfo"), listOf(json(comicId))).jsonObject
            ComicDetails.fromJson(value, comicId = comicId, sourceKey = sourceKey)
        }

    override suspend fun loadPages(
        sourceKey: String,
        comicId: String,
        chapterId: String,
    ): AppResult<List<String>> =
        resultFromCall(sourceKey, "comic.loadEp") {
            val value = callLocked(sourceKey, listOf("comic", "loadEp"), listOf(json(comicId), json(chapterId)))
            parseLoadEpImages(value)
        }

    override suspend fun imageLoadingConfig(
        sourceKey: String,
        imageKey: String,
        comicId: String,
        chapterId: String,
    ): AppResult<ImageLoadingConfig> =
        resultFromCall(sourceKey, "comic.onImageLoad") {
            if (!functionExistsLocked(sourceKey, listOf("comic", "onImageLoad"))) {
                return@resultFromCall ImageLoadingConfig(url = imageKey)
            }
            callImageLoadingConfigLocked(
                sourceKey = sourceKey,
                path = listOf("comic", "onImageLoad"),
                arguments = listOf(json(imageKey), json(comicId), json(chapterId)),
                fallbackUrl = imageKey,
                allowRetryAndModify = true,
            )
        }

    override suspend fun thumbnailLoadingConfig(
        sourceKey: String,
        imageKey: String,
        comicId: String?,
    ): AppResult<ImageLoadingConfig> =
        resultFromCall(sourceKey, "comic.onThumbnailLoad") {
            if (!functionExistsLocked(sourceKey, listOf("comic", "onThumbnailLoad"))) {
                return@resultFromCall ImageLoadingConfig(url = imageKey)
            }
            // Matches upstream forks: onThumbnailLoad(imageKey, comicId). Both the config and its onResponse may be async.
            callImageLoadingConfigLocked(
                sourceKey = sourceKey,
                path = listOf("comic", "onThumbnailLoad"),
                arguments = listOf(json(imageKey), json(comicId)),
                fallbackUrl = imageKey,
                allowRetryAndModify = false,
            )
        }

    override suspend fun processImageResponse(
        sourceKey: String,
        callbackId: String,
        response: ByteArray,
    ): AppResult<ByteArray> =
        resultFromCall(sourceKey, "process image response") {
            imageResponseInput = response
            try {
                evaluateDispatch(
                    bytecodes().imageResponse,
                    buildJsonObject {
                        put("sourceKey", sourceKey)
                        put("callbackId", callbackId)
                    },
                )
            } finally {
                imageResponseInput = ByteArray(0)
            }
        }

    override suspend fun recoverImageLoadingConfig(
        sourceKey: String,
        callbackId: String,
        fallbackUrl: String,
    ): AppResult<ImageLoadingConfig?> =
        resultFromCall(sourceKey, "recover image loading") {
            val encoded =
                evaluateDispatch<String>(
                    bytecodes().imageRecovery,
                    buildJsonObject {
                        put("sourceKey", sourceKey)
                        put("callbackId", callbackId)
                        put("fallbackUrl", fallbackUrl)
                    },
                ).decodeJsResult()
            val value = AppJson.parseToJsonElement(encoded)
            if (value is JsonNull) null else parseImageLoadingConfig(value.jsonObject, fallbackUrl)
        }

    override suspend fun releaseImageCallbacks(
        sourceKey: String,
        callbackIds: Collection<String>,
    ) {
        if (callbackIds.isEmpty()) return
        mutex.withLock {
            if (quickJs?.isClosed != false) return@withLock
            runCatching {
                evaluateDispatch<Any?>(
                    bytecodes().releaseImageCallbacks,
                    buildJsonObject {
                        put("sourceKey", sourceKey)
                        put("callbackIds", callbackIds.toJsonElement())
                    },
                )
            }.onFailure { throwable ->
                throwable.rethrowIfFatal()
                if (throwable is CancellationException) throw throwable
                AppLogger.warning("ComicSource", "Failed to release image callbacks for $sourceKey", throwable)
            }
        }
    }

    override suspend fun loadThumbnails(
        sourceKey: String,
        comicId: String,
        next: String?,
    ): AppResult<ThumbnailPage> =
        resultFromCall(sourceKey, "comic.loadThumbnails") {
            val value =
                callLocked(
                    sourceKey,
                    listOf("comic", "loadThumbnails"),
                    listOf(json(comicId), json(next)),
                ).jsonObject
            ThumbnailPage(
                images = value.array("thumbnails").strings(),
                next = value["next"].primitiveContent(),
            )
        }

    override suspend fun category(
        sourceKey: String,
        refresh: Boolean,
    ): AppResult<CategoryDefinition> {
        if (!refresh) {
            categoryCache[sourceKey]?.let { value -> return AppResult.Success(value) }
        }
        return resultFromCall(sourceKey, "category") {
            loadCategoryLocked(sourceKey).also { value ->
                categoryCache = categoryCache + (sourceKey to value)
            }
        }
    }

    override fun cachedCategory(sourceKey: String): CategoryDefinition? = categoryCache[sourceKey]

    override suspend fun categoryComics(
        sourceKey: String,
        category: String,
        parameter: String?,
        options: List<String>,
        page: Int,
    ): AppResult<ComicPage> =
        resultFromCall(sourceKey, "categoryComics.load") {
            parseComicPage(
                callLocked(
                    sourceKey,
                    listOf("categoryComics", "load"),
                    listOf(json(category), json(parameter), options.toJsonElement(), json(page)),
                ),
                sourceKey,
            )
        }

    override suspend fun categoryOptions(
        sourceKey: String,
        category: String,
        parameter: String?,
    ): AppResult<List<OptionGroup>> =
        resultFromCall(sourceKey, "category options") {
            val value =
                if (functionExistsLocked(sourceKey, listOf("categoryComics", "optionLoader"))) {
                    callLocked(
                        sourceKey,
                        listOf("categoryComics", "optionLoader"),
                        listOf(json(category), json(parameter)),
                    )
                } else {
                    readLocked(sourceKey, listOf("categoryComics", "optionList"))
                }
            parseOptionGroups(value, category)
        }

    override suspend fun ranking(
        sourceKey: String,
        option: String,
        page: Int,
        next: String?,
    ): AppResult<ComicPage> =
        resultFromCall(sourceKey, "ranking") {
            val useNext =
                !functionExistsLocked(sourceKey, listOf("categoryComics", "ranking", "load")) &&
                    functionExistsLocked(sourceKey, listOf("categoryComics", "ranking", "loadWithNext"))
            val path = listOf("categoryComics", "ranking", if (useNext) "loadWithNext" else "load")
            parseComicPage(
                callLocked(sourceKey, path, listOf(json(option), json(if (useNext) next else page))),
                sourceKey,
                usesNext = useNext,
            )
        }

    override suspend fun rankingOptions(sourceKey: String): AppResult<List<SelectOption>> =
        resultFromCall(sourceKey, "ranking options") {
            parseSelectOptions(readLocked(sourceKey, listOf("categoryComics", "ranking", "options")))
        }

    override suspend fun comments(
        sourceKey: String,
        comicId: String,
        subId: String?,
        page: Int,
        replyTo: String?,
        chapterId: String?,
    ): AppResult<CommentPage> =
        resultFromCall(sourceKey, "comments") {
            val value =
                if (chapterId != null) {
                    callLocked(
                        sourceKey,
                        listOf("comic", "loadChapterComments"),
                        listOf(json(comicId), json(chapterId), json(page), json(replyTo)),
                    )
                } else {
                    callLocked(
                        sourceKey,
                        listOf("comic", "loadComments"),
                        listOf(json(comicId), json(subId), json(page), json(replyTo)),
                    )
                }
            val root = value as? JsonObject
            CommentPage(
                comments =
                    (root?.array("comments") ?: value as? JsonArray).orEmpty().mapNotNull { item ->
                        (item as? JsonObject)?.let(Comment::fromJson)
                    },
                maxPage = root?.int("maxPage"),
            )
        }

    override suspend fun sendComment(
        sourceKey: String,
        comicId: String,
        content: String,
        subId: String?,
        replyTo: String?,
        chapterId: String?,
    ): AppResult<Unit> =
        resultFromCall(sourceKey, "send comment") {
            if (chapterId != null) {
                callLocked(
                    sourceKey,
                    listOf("comic", "sendChapterComment"),
                    listOf(json(comicId), json(chapterId), json(content), json(replyTo)),
                )
            } else {
                callLocked(
                    sourceKey,
                    listOf("comic", "sendComment"),
                    listOf(json(comicId), json(subId), json(content), json(replyTo)),
                )
            }
        }

    override suspend fun likeComic(
        sourceKey: String,
        comicId: String,
        liking: Boolean,
    ): AppResult<Unit> =
        resultFromCall(sourceKey, "comic.likeComic") {
            callLocked(sourceKey, listOf("comic", "likeComic"), listOf(json(comicId), json(liking)))
        }

    override suspend fun likeComment(
        sourceKey: String,
        comicId: String,
        subId: String?,
        commentId: String,
        liking: Boolean,
    ): AppResult<Int?> =
        resultFromCall(sourceKey, "comic.likeComment") {
            callLocked(
                sourceKey,
                listOf("comic", "likeComment"),
                listOf(json(comicId), json(subId), json(commentId), json(liking)),
            ).primitiveInt()
        }

    override suspend fun voteComment(
        sourceKey: String,
        comicId: String,
        subId: String?,
        commentId: String,
        up: Boolean,
        cancel: Boolean,
    ): AppResult<Int?> =
        resultFromCall(sourceKey, "comic.voteComment") {
            callLocked(
                sourceKey,
                listOf("comic", "voteComment"),
                listOf(json(comicId), json(subId), json(commentId), json(up), json(cancel)),
            ).primitiveInt()
        }

    override suspend fun rateComic(
        sourceKey: String,
        comicId: String,
        rating: Int,
    ): AppResult<Unit> =
        resultFromCall(sourceKey, "comic.starRating") {
            require(rating in 0..10) { "Rating must be in the range 0..10" }
            callLocked(sourceKey, listOf("comic", "starRating"), listOf(json(comicId), json(rating)))
        }

    override suspend fun clickTag(
        sourceKey: String,
        namespace: String,
        tag: String,
    ): AppResult<PageJumpTarget?> =
        resultFromCall(sourceKey, "comic.onClickTag") {
            if (!functionExistsLocked(sourceKey, listOf("comic", "onClickTag"))) return@resultFromCall null
            val value =
                callLocked(
                    sourceKey,
                    listOf("comic", "onClickTag"),
                    listOf(json(namespace), json(tag)),
                )
            if (value is JsonNull) null else parseJumpTarget(sourceKey, value)
        }

    override suspend fun tagSuggestionSelected(
        sourceKey: String,
        namespace: String,
        tag: String,
    ): AppResult<String> =
        resultFromCall(sourceKey, "search.onTagSuggestionSelected") {
            if (!functionExistsLocked(sourceKey, listOf("search", "onTagSuggestionSelected"))) {
                return@resultFromCall "$namespace:$tag"
            }
            callLocked(
                sourceKey,
                listOf("search", "onTagSuggestionSelected"),
                listOf(json(namespace), json(tag)),
            ).primitiveContent() ?: "$namespace:$tag"
        }

    override suspend fun resolveLink(url: String): AppResult<ComicKey?> =
        result("resolve source link") {
            mutex.withLock {
                val host = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
                val source =
                    mutableSources.value.firstOrNull { info ->
                        info.enabled && info.linkDomains.any { domain -> host.matchesDomain(domain) }
                    } ?: return@withLock null
                ensureSourceLoadedLocked(source.key)
                if (!functionExistsLocked(source.key, listOf("comic", "link", "linkToId"))) {
                    return@withLock null
                }
                callLocked(
                    source.key,
                    listOf("comic", "link", "linkToId"),
                    listOf(json(url)),
                ).primitiveContent()?.let { comicId -> ComicKey(comicId, source.key) }
            }
        }

    override suspend fun archives(
        sourceKey: String,
        comicId: String,
    ): AppResult<List<ArchiveInfo>> =
        resultFromCall(sourceKey, "comic.archive.getArchives") {
            val value =
                callLocked(
                    sourceKey,
                    listOf("comic", "archive", "getArchives"),
                    listOf(json(comicId)),
                )
            (value as? JsonArray).orEmpty().mapNotNull { element ->
                val item = element as? JsonObject ?: return@mapNotNull null
                ArchiveInfo(
                    id = item.string("id").orEmpty(),
                    title = item.string("title").orEmpty(),
                    description = item.string("description").orEmpty(),
                )
            }
        }

    override suspend fun archiveDownloadUrl(
        sourceKey: String,
        comicId: String,
        archiveId: String,
    ): AppResult<String> =
        resultFromCall(sourceKey, "comic.archive.getDownloadUrl") {
            callLocked(
                sourceKey,
                listOf("comic", "archive", "getDownloadUrl"),
                listOf(json(comicId), json(archiveId)),
            ).primitiveContent() ?: error("Archive download URL is empty")
        }

    override suspend fun login(
        sourceKey: String,
        account: String,
        password: String,
    ): AppResult<Unit> =
        resultFromCall(sourceKey, "login") {
            callLocked(sourceKey, listOf("account", "login"), listOf(json(account), json(password)))
            sourceStateRepository.putData(
                sourceKey,
                "account",
                buildJsonArray {
                    add(json(account))
                    add(json(password))
                }.toString(),
            )
        }

    override suspend fun logout(sourceKey: String): AppResult<Unit> =
        resultFromCall(sourceKey, "logout") {
            if (functionExistsLocked(sourceKey, listOf("account", "logout"))) {
                callLocked(sourceKey, listOf("account", "logout"), emptyList())
            }
            sourceStateRepository.deleteData(sourceKey, "account")
        }

    override fun isLoggedIn(sourceKey: String): Boolean =
        sourceStateRepository.getData(sourceKey, "account") != null

    override suspend fun checkWebLogin(
        sourceKey: String,
        url: String,
        title: String,
    ): AppResult<Boolean> =
        resultFromCall(sourceKey, "account.loginWithWebview.checkStatus") {
            callLocked(
                sourceKey,
                listOf("account", "loginWithWebview", "checkStatus"),
                listOf(json(url), json(title)),
            ).primitiveBoolean() ?: false
        }

    override suspend fun completeWebLogin(
        sourceKey: String,
        localStorage: Map<String, String>,
    ): AppResult<Unit> =
        resultFromCall(sourceKey, "account.loginWithWebview.onLoginSuccess") {
            if (localStorage.isNotEmpty()) {
                sourceStateRepository.putData(
                    sourceKey,
                    "_localStorage",
                    JsonObject(localStorage.mapValues { (_, value) -> JsonPrimitive(value) }).toString(),
                )
            }
            if (functionExistsLocked(sourceKey, listOf("account", "loginWithWebview", "onLoginSuccess"))) {
                callLocked(sourceKey, listOf("account", "loginWithWebview", "onLoginSuccess"), emptyList())
            }
            sourceStateRepository.putData(sourceKey, "account", JsonPrimitive("ok").toString())
        }

    override suspend fun validateLoginCookies(
        sourceKey: String,
        cookies: List<String>,
    ): AppResult<Boolean> =
        resultFromCall(sourceKey, "account.loginWithCookies.validate") {
            val valid =
                callLocked(
                    sourceKey,
                    listOf("account", "loginWithCookies", "validate"),
                    listOf(cookies.toJsonElement()),
                ).primitiveBoolean() ?: false
            if (valid) {
                sourceStateRepository.putData(sourceKey, "account", JsonPrimitive("ok").toString())
            }
            valid
        }

    override suspend fun accountInfoItems(sourceKey: String): AppResult<List<SourceAccountInfoItem>> =
        resultFromCall(sourceKey, "load account information") {
            val encoded =
                runtime()
                    .evaluate<String>(
                        """
                        await (() => {
                          const items = ComicSource.sources[${json(sourceKey)}]?.account?.infoItems;
                          if (!Array.isArray(items)) return __veneraJsonResult([]);
                          return Promise.all(items.map(async (item, index) => ({
                            index,
                            title: String(item?.title ?? ""),
                            data: typeof item?.data === "function"
                              ? String((await Promise.resolve(item.data())) ?? "")
                              : item?.data == null ? null : String(item.data),
                            hasAction: typeof item?.onTap === "function"
                          }))).then(__veneraJsonResult);
                        })()
                        """.trimIndent(),
                        "<account-info:$sourceKey>",
                    ).decodeJsResult()
            AppJson.decodeFromString(ListSerializer(SourceAccountInfoItem.serializer()), encoded)
        }

    override suspend fun invokeAccountInfoItem(
        sourceKey: String,
        index: Int,
    ): AppResult<Unit> =
        resultFromCall(sourceKey, "invoke account information action") {
            callLocked(sourceKey, listOf("account", "infoItems", index, "onTap"), emptyList()).let { }
        }

    override suspend fun favoriteFolders(
        sourceKey: String,
        comicId: String?,
    ): AppResult<List<NetworkFavoriteFolder>> =
        resultFromCall(sourceKey, "favorites.loadFolders") {
            val root = callLocked(sourceKey, listOf("favorites", "loadFolders"), listOf(json(comicId))).jsonObject
            val selected = root.array("favorited").strings().toSet()
            val folders = root.obj("folders") ?: root
            folders.map { (id, name) ->
                NetworkFavoriteFolder(
                    id = id,
                    name = (name as? JsonPrimitive)?.content.orEmpty(),
                    isSelected = id in selected,
                )
            }
        }

    override suspend fun networkFavorites(
        sourceKey: String,
        folderId: String?,
        page: Int,
        next: String?,
    ): AppResult<ComicPage> =
        resultFromCall(sourceKey, "favorites") {
            val useNext =
                !functionExistsLocked(sourceKey, listOf("favorites", "loadComics")) &&
                    functionExistsLocked(sourceKey, listOf("favorites", "loadNext"))
            val path = listOf("favorites", if (useNext) "loadNext" else "loadComics")
            val first = if (useNext) json(next) else json(page)
            parseComicPage(
                callLocked(sourceKey, path, listOf(first, json(folderId))),
                sourceKey,
                usesNext = useNext,
            )
        }

    override suspend fun updateNetworkFavorite(
        sourceKey: String,
        comicId: String,
        folderId: String,
        adding: Boolean,
        favoriteId: String?,
    ): AppResult<Unit> =
        resultFromCall(sourceKey, "favorites.addOrDelFavorite") {
            callLocked(
                sourceKey,
                listOf("favorites", "addOrDelFavorite"),
                listOf(json(comicId), json(folderId), json(adding), json(favoriteId)),
            )
        }

    override suspend fun addNetworkFavoriteFolder(
        sourceKey: String,
        name: String,
    ): AppResult<Unit> =
        resultFromCall(sourceKey, "favorites.addFolder") {
            callLocked(sourceKey, listOf("favorites", "addFolder"), listOf(json(name)))
        }

    override suspend fun deleteNetworkFavoriteFolder(
        sourceKey: String,
        folderId: String,
    ): AppResult<Unit> =
        resultFromCall(sourceKey, "favorites.deleteFolder") {
            callLocked(sourceKey, listOf("favorites", "deleteFolder"), listOf(json(folderId)))
        }

    override suspend fun sourceSettings(sourceKey: String): AppResult<JsonObject> =
        result("load settings for $sourceKey") { mutex.withLock { sourceSettingsLocked(sourceKey) } }

    private fun sourceSettingsLocked(sourceKey: String): JsonObject {
        val source = requireSource(sourceKey)
        val stored =
            sourceStateRepository
                .getData(sourceKey, "settings")
                ?.let { value -> runCatching { AppJson.parseToJsonElement(value) as? JsonObject }.getOrNull() }
                ?: JsonObject(emptyMap())
        return buildJsonObject {
            source.settings.forEach { definition -> definition.defaultValue?.let { put(definition.key, it) } }
            stored.forEach { (key, value) -> put(key, value) }
        }
    }

    override suspend fun updateSourceSetting(
        sourceKey: String,
        settingKey: String,
        value: JsonElement,
    ): AppResult<Unit> =
        sourceMutation("update setting $settingKey") {
            mutex.withLock {
                val current = sourceSettingsLocked(sourceKey)
                sourceStateRepository.putData(
                    sourceKey,
                    "settings",
                    JsonObject(current + (settingKey to value)).toString(),
                )
                reloadLocked()
            }
        }

    override suspend fun invokeSourceSettingCallback(
        sourceKey: String,
        settingKey: String,
    ): AppResult<Unit> =
        resultFromCall(sourceKey, "settings.$settingKey.callback") {
            callLocked(sourceKey, listOf("settings", settingKey, "callback"), emptyList())
        }

    override suspend fun evaluateJavaScript(code: String): AppResult<String> =
        result("evaluate JavaScript") {
            mutex.withLock {
                if (quickJs?.isClosed != false) initializeRuntimeLocked()
                try {
                    mutableSources.value.map(ComicSourceInfo::key).forEach { sourceKey ->
                        ensureSourceLoadedLocked(sourceKey)
                    }
                    runtime()
                        .evaluate<String>(
                            """
                            await Promise.resolve(
                              (0, eval)(${json(code).toJsonString().toAsciiJson()})
                            ).then(value => {
                              if (value === undefined) return __veneraResultText("undefined");
                              if (typeof value === "string") return __veneraResultText(value);
                              try {
                                return __veneraResultText(
                                  JSON.stringify(value, __veneraJsonReplacer, 2) ?? String(value)
                                );
                              } catch (_) {
                                return __veneraResultText(String(value));
                              }
                            })
                            """.trimIndent(),
                            "<debug>",
                        ).decodeJsResult()
                } finally {
                    functionExistsCache.clear()
                }
            }
        }

    override fun close() {
        val runtime =
            synchronized(runtimeLifecycleLock) {
                if (closed) return
                closed = true
                quickJs.also { quickJs = null }
            }
        scope.cancel()
        bridge.resetRuntimeState()
        try {
            runtime?.close()
        } catch (throwable: Throwable) {
            throwable.rethrowIfFatal()
            AppLogger.warning("ComicSource", "Failed to close QuickJS runtime", throwable)
        } finally {
            imageResponseInput = ByteArray(0)
            invocationInput = ""
            dispatchBytecodes = null
            functionExistsCache.clear()
            runtimeLoadedSourceKeys.clear()
        }
    }

    private fun loadCachedSourceRegistry(): CachedSourceRegistry =
        runCatching {
            if (!fileSystem.exists(sourceDirectory)) {
                return@runCatching CachedSourceRegistry(emptyList(), emptyMap(), complete = true)
            }
            val storedByFileName = sourceStateRepository.all().associateBy(StoredComicSource::fileName)
            val restored = mutableListOf<ComicSourceInfo>()
            val filesByKey = linkedMapOf<String, List<String>>()
            var complete = true
            fileSystem
                .list(sourceDirectory)
                .filter { path -> path.name.endsWith(".js", ignoreCase = true) }
                .sortedBy(Path::name)
                .forEach { path ->
                    val stored = storedByFileName[path.name]
                    if (stored == null) {
                        complete = false
                        return@forEach
                    }
                    if (runCatching { requireScriptSourceKey(stored.key) }.isFailure) {
                        complete = false
                        return@forEach
                    }
                    filesByKey[stored.key] = listOf(path.name)
                    val codeHash =
                        runCatching { fileSystem.read(path) { readUtf8() }.sha256() }
                            .getOrElse {
                                complete = false
                                restored += stored.toMinimalSourceInfo()
                                return@forEach
                            }
                    if (codeHash != stored.codeHash) {
                        complete = false
                        restored += stored.toMinimalSourceInfo()
                        return@forEach
                    }
                    val cached =
                        sourceStateRepository
                            .getData(stored.key, SOURCE_INFO_CACHE_KEY)
                            ?.let { encoded ->
                                runCatching {
                                    AppJson.decodeFromString(ComicSourceInfo.serializer(), encoded)
                                }.getOrNull()
                            }?.takeIf { info ->
                                info.key == stored.key &&
                                    info.name == stored.name &&
                                    info.version == stored.version &&
                                    info.fileName == stored.fileName
                            }
                    if (cached == null) {
                        complete = false
                        restored += stored.toMinimalSourceInfo()
                        return@forEach
                    }
                    if (
                        cached.minAppVersion.isNullOrBlank() ||
                        compareVersionStrings(platformServices.versionName, cached.minAppVersion) >= 0
                    ) {
                        restored += cached.copy(enabled = stored.enabled, isBuiltIn = false)
                    }
                }
            CachedSourceRegistry(
                sources = restored.distinctBy(ComicSourceInfo::key).sortedBy(ComicSourceInfo::name),
                sourceFilesByKey = filesByKey,
                complete = complete,
            )
        }.getOrElse { throwable ->
            AppLogger.warning("ComicSource", "Failed to restore cached source metadata", throwable)
            CachedSourceRegistry(emptyList(), emptyMap(), complete = false)
        }

    private suspend fun initializeRuntimeLocked() {
        val previousRuntime =
            synchronized(runtimeLifecycleLock) {
                if (closed) throw CancellationException("Comic source service is closed")
                quickJs.also { quickJs = null }
            }
        bridge.resetRuntimeState()
        try {
            previousRuntime?.close()
        } catch (throwable: Throwable) {
            throwable.rethrowIfFatal()
            if (throwable is CancellationException) throw throwable
            AppLogger.warning("ComicSource", "Failed to close previous QuickJS runtime", throwable)
        }
        invocationInput = ""
        dispatchBytecodes = null
        functionExistsCache.clear()
        runtimeLoadedSourceKeys.clear()
        categoryCache = emptyMap()
        fileSystem.createDirectories(sourceDirectory)
        val runtime = JavaScriptRuntime.create()
        try {
            runtime.memoryLimit = MAX_JS_MEMORY
            runtime.maxStackSize = MAX_JS_STACK
            runtime.function("__veneraNativeSendMessage") { args -> bridge.handle(args.firstOrNull()) }
            runtime.asyncFunction("__veneraNativeSendMessageAsync") { args -> bridge.handleAsync(args.firstOrNull()) }
            runtime.function("__veneraImageResponseInput") { imageResponseInput }
            runtime.function("__veneraInvocationInput") { invocationInput }
            runtime.function("__veneraIsAppVersionAtLeast") { args ->
                (args.firstOrNull() as? String)?.let { target ->
                    compareVersionStrings(platformServices.versionName, target) >= 0
                } == true
            }
            runtime.evaluate<Any?>("globalThis.appVersion = ${json(platformServices.versionName)}")
            evaluateCachedScript(runtime, RESULT_BRIDGE_SCRIPT, "<result-bridge>")
            evaluateCachedScript(runtime, Res.readBytes("files/init.js").decodeToString(), "<init>")
            evaluateCachedScript(runtime, IMAGE_CALLBACK_BRIDGE_SCRIPT, "<image-callback-bridge>")
            evaluateCachedScript(runtime, SOURCE_DISPATCH_SCRIPT, "<source-dispatch>")
            dispatchBytecodes = SourceDispatchBytecodes.compile(runtime)
            synchronized(runtimeLifecycleLock) {
                if (closed) throw CancellationException("Comic source service is closed")
                quickJs = runtime
            }
        } catch (throwable: Throwable) {
            runtime.close()
            throw throwable
        }
    }

    private suspend fun evaluateCachedScript(
        runtime: JavaScriptRuntime,
        code: String,
        fileName: String,
    ) {
        val cacheKey = "$SOURCE_BYTECODE_CACHE_VERSION\u0000${runtime.version}\u0000$fileName\u0000$code".sha256()
        val cacheFile = bytecodeCacheDirectory / "$cacheKey.qbc"
        val cached =
            if (fileSystem.exists(cacheFile)) {
                runCatching {
                    val size = fileSystem.metadata(cacheFile).size ?: 0L
                    require(size in 1L..MAX_SOURCE_BYTECODE_CACHE_BYTES) { "Invalid bytecode cache size: $size" }
                    fileSystem.read(cacheFile) { readByteArray() }
                }.onFailure { throwable ->
                    AppLogger.warning("ComicSource", "Failed to read cached QuickJS bytecode", throwable)
                }.getOrNull()
            } else {
                null
            }
        if (cached != null) {
            try {
                runtime.evaluate<Any?>(cached)
                return
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                throwable.rethrowIfFatal()
                AppLogger.warning("ComicSource", "Cached QuickJS bytecode is invalid; recompiling", throwable)
                runCatching { if (fileSystem.exists(cacheFile)) fileSystem.delete(cacheFile) }
                    .onFailure { deleteError ->
                        AppLogger.warning("ComicSource", "Failed to discard invalid QuickJS bytecode", deleteError)
                    }
            }
        }

        val bytecode = runtime.compile(code, fileName)
        runtime.evaluate<Any?>(bytecode)
        if (bytecode.size.toLong() > MAX_SOURCE_BYTECODE_CACHE_BYTES) return
        runCatching {
            fileSystem.createDirectories(bytecodeCacheDirectory)
            fileSystem.write(cacheFile) { write(bytecode) }
        }.onFailure { throwable ->
            AppLogger.warning("ComicSource", "Failed to cache QuickJS bytecode", throwable)
        }
    }

    private suspend fun reloadLocked(preferredFileName: String? = null) {
        initializeRuntimeLocked()
        sourceFilesByKey = emptyMap()
        val stored = sourceStateRepository.all().associateBy(StoredComicSource::key)
        val loaded = mutableListOf<ComicSourceInfo>()
        val identifiedFiles = linkedMapOf<String, MutableList<String>>()
        var allFilesLoaded = true
        fileSystem
            .list(sourceDirectory)
            .filter { path -> path.name.endsWith(".js", ignoreCase = true) }
            .sortedWith(
                compareBy<Path> { path -> if (path.name == preferredFileName) 0 else 1 }
                    .thenBy(Path::name),
            ).forEach { path ->
                runCatching {
                    val code = fileSystem.read(path) { readUtf8() }
                    parseSourceLocked(path.name, code, stored, runtimeLoadedSourceKeys) { sourceKey ->
                        identifiedFiles.getOrPut(sourceKey, ::mutableListOf).add(path.name)
                    }
                }.onSuccess(loaded::add).onFailure { throwable ->
                    throwable.rethrowIfFatal()
                    if (throwable is CancellationException) throw throwable
                    allFilesLoaded = false
                    AppLogger.error("ComicSource", "Failed to load ${path.name}", throwable)
                }
            }
        sourceFilesByKey = identifiedFiles.mapValues { (_, files) -> files.toList() }
        canInitializeLazily = allFilesLoaded
        mutableSources.value = loaded.sortedBy(ComicSourceInfo::name)
        refreshAvailableUpdatesLocked()
    }

    private suspend fun ensureSourceLoadedLocked(sourceKey: String) {
        if (quickJs?.isClosed != false) initializeRuntimeLocked()
        if (sourceKey in runtimeLoadedSourceKeys) return
        val fileName = sourceFilesByKey[sourceKey]?.firstOrNull() ?: error("Source file is unknown: $sourceKey")
        val path = sourceDirectory / fileName
        require(fileSystem.exists(path)) { "Source file does not exist: $fileName" }
        val code = fileSystem.read(path) { readUtf8() }
        val stored = sourceStateRepository.all().associateBy(StoredComicSource::key)
        val info =
            try {
                parseSourceLocked(
                    fileName = fileName,
                    code = code,
                    stored = stored,
                    loadedKeys = runtimeLoadedSourceKeys,
                    expectedSourceKey = sourceKey,
                    onIdentified = {},
                )
            } catch (throwable: Throwable) {
                runtimeLoadedSourceKeys.remove(sourceKey)
                throw throwable
            }
        sourceFilesByKey = sourceFilesByKey + (sourceKey to listOf(fileName))
        mutableSources.value =
            (mutableSources.value.filterNot { source -> source.key == sourceKey } + info)
                .sortedBy(ComicSourceInfo::name)
        refreshAvailableUpdatesLocked()
    }

    private suspend fun installCodeOrThrow(
        fileName: String,
        code: String,
        expectedSourceKey: String? = null,
        minimumVersion: String? = null,
        newerThan: String? = null,
        requireExisting: Boolean = false,
        bindingToInstall: SourceBinding? = null,
        beforeCommit: () -> Unit = {},
    ): ComicSourceInfo =
        mutex.withLock {
            val currentSource = if (requireExisting) requireSource(requireNotNull(expectedSourceKey)) else null
            require(currentSource == null || currentSource.fileName == fileName) {
                "Source file changed during this operation. Please reopen the source and try again."
            }
            beforeCommit()
            require(code.isNotBlank()) { "Source script is empty" }
            val safeName = currentSource?.fileName ?: sanitizeSourceFileName(fileName)
            val normalizedCode = code.removePrefix("\uFEFF").replace("\r\n", "\n")
            val target = sourceDirectory / safeName
            val temporary = sourceDirectory / "$safeName.${UUID.randomUUID()}.tmp"
            val backups = mutableListOf<Pair<Path, Path>>()
            var installedFile = false
            var registeredKey: String? = null
            var committed = false
            val previousLoadedKeys = runtimeLoadedSourceKeys.toSet()
            if (quickJs?.isClosed != false) initializeRuntimeLocked()
            val runtime = runtime()
            bridge.beginSourceChange()
            try {
                // Parsing keeps the current source registered and leaves disk/database untouched.
                val stored = sourceStateRepository.all().associateBy(StoredComicSource::key)
                val info =
                    parseSourceLocked(
                        safeName,
                        normalizedCode,
                        stored,
                        mutableSetOf(),
                        expectedSourceKey,
                        register = false,
                    ) {}
                require(mutableSources.value.none { it.fileName == safeName && it.key != info.key }) {
                    "Source file $safeName belongs to another source"
                }
                minimumVersion?.let { expected ->
                    require(compareVersionStrings(info.version, expected) >= 0) {
                        "Downloaded source version ${info.version} is older than the advertised version $expected. The server may still be serving an old file."
                    }
                }
                newerThan?.let { requestedVersion ->
                    val previous = currentSource?.version ?: requestedVersion
                    require(compareVersionStrings(info.version, previous) > 0) {
                        "Downloaded source version ${info.version} is not newer than installed version $previous"
                    }
                }
                val legacyDataFile = sourceDirectory / "${info.key}.data"
                val legacyDataStaged =
                    if (fileSystem.exists(legacyDataFile)) {
                        runCatching {
                            bridge.stageMissingSourceData(
                                info.key,
                                AppJson
                                    .parseToJsonElement(
                                        fileSystem.read(legacyDataFile) {
                                            readUtf8()
                                        },
                                    ).jsonObject,
                            )
                        }.onFailure {
                            AppLogger.warning(
                                "ComicSource",
                                "Failed to stage legacy data for ${info.key}",
                                it,
                            )
                        }.isSuccess
                    } else {
                        false
                    }
                currentCoroutineContext().ensureActive()
                // Retain the exact previous JS object, including its in-memory state, for rollback.
                runtime.evaluate<Any?>(
                    "globalThis.__veneraPreviousSource = ComicSource.sources[${json(info.key)}];",
                    "<retain:$safeName>",
                )
                registeredKey = info.key
                runtime.evaluate<Any?>(
                    "ComicSource.sources[${json(info.key)}] = globalThis.__veneraTemp; delete globalThis.__veneraTemp;",
                    "<prepare:$safeName>",
                )
                functionExistsCache.clear()
                bridge.setSettingDefaults(
                    info.key,
                    info.settings
                        .mapNotNull { item ->
                            item.defaultValue?.let {
                                item.key to
                                    it
                            }
                        }.toMap(),
                )
                // Installs and updates stay transactional: a failing or timed-out init() rejects the candidate.
                runSourceInitLocked(info.key)
                val data =
                    bridge.pendingSourceChanges(info.key) +
                        (SOURCE_INFO_CACHE_KEY to AppJson.encodeToString(ComicSourceInfo.serializer(), info)) +
                        (bindingToInstall?.let { mapOf(SOURCE_BINDING_KEY to it.encoded()) } ?: emptyMap())
                currentCoroutineContext().ensureActive()
                fileSystem.write(temporary) { writeUtf8(normalizedCode) }
                // Keep every prior file until both runtime initialization and the database commit succeed.
                (sourceFilesByKey[info.key].orEmpty().map { sourceDirectory / it } + target).distinct().forEach { oldFile ->
                    if (fileSystem.exists(oldFile)) {
                        val backup = sourceDirectory / "${oldFile.name}.${UUID.randomUUID()}.replaced"
                        fileSystem.atomicMove(oldFile, backup)
                        backups += oldFile to backup
                    }
                }
                fileSystem.atomicMove(temporary, target)
                installedFile = true
                currentCoroutineContext().ensureActive()
                beforeCommit()
                sourceStateRepository.commitSourceChange(
                    StoredComicSource(
                        info.key,
                        info.name,
                        info.version,
                        safeName,
                        info.enabled,
                        normalizedCode.sha256(),
                        Clock.System.now().toEpochMilliseconds(),
                    ),
                    data,
                )
                // No suspension after committing: observers only see the fully installed source.
                committed = true
                runtimeLoadedSourceKeys += info.key
                sourceFilesByKey = sourceFilesByKey + (info.key to listOf(safeName))
                categoryCache = categoryCache - info.key
                mutableSources.value =
                    (mutableSources.value.filterNot { it.key == info.key } + info).sortedBy(ComicSourceInfo::name)
                refreshAvailableUpdatesLocked()
                if (legacyDataStaged) {
                    runCatching { clearLegacySourceData(info.key) }
                        .onFailure {
                            AppLogger.warning(
                                "ComicSource",
                                "Failed to clear migrated legacy data for ${info.key}",
                                it,
                            )
                        }
                }
                info
            } catch (failure: Throwable) {
                val recoveryFailures = mutableListOf<Throwable>()
                withContext(NonCancellable) {
                    fun recover(block: () -> Unit) {
                        runCatching(block).onFailure { rollback ->
                            recoveryFailures += rollback
                            failure.addSuppressed(rollback)
                            AppLogger.error(
                                "ComicSource",
                                "Failed to restore source files; recovery backups retained",
                                rollback,
                            )
                        }
                    }
                    recover { if (installedFile && fileSystem.exists(target)) fileSystem.delete(target) }
                    backups.asReversed().forEach { (original, backup) ->
                        recover { if (fileSystem.exists(backup)) fileSystem.atomicMove(backup, original) }
                    }
                    registeredKey?.let { key ->
                        runCatching {
                            runtime.evaluate<Any?>(
                                "if (globalThis.__veneraPreviousSource) ComicSource.sources[${json(
                                    key,
                                )}] = globalThis.__veneraPreviousSource; " +
                                    "else delete ComicSource.sources[${json(key)}];",
                                "<rollback:$safeName>",
                            )
                        }.onFailure { rollback -> failure.addSuppressed(rollback) }
                        val previous = mutableSources.value.firstOrNull { it.key == key }
                        bridge.setSettingDefaults(
                            key,
                            previous
                                ?.settings
                                .orEmpty()
                                .mapNotNull { item ->
                                    item.defaultValue?.let {
                                        item.key to
                                            it
                                    }
                                }.toMap(),
                        )
                    }
                    runtimeLoadedSourceKeys.clear()
                    runtimeLoadedSourceKeys.addAll(previousLoadedKeys)
                    functionExistsCache.clear()
                }
                if (recoveryFailures.isNotEmpty() && failure !is CancellationException) {
                    throw IllegalStateException(
                        "${failure.message}. The original source could not be fully restored; recovery backup files were retained: ${backups.joinToString {
                            it.second.name
                        }}",
                        failure,
                    )
                }
                throw failure
            } finally {
                bridge.endSourceChange()
                withContext(NonCancellable) {
                    runCatching {
                        runtime.evaluate<Any?>(
                            "delete globalThis.__veneraTemp; delete globalThis.__veneraPreviousSource;",
                        )
                    }.onFailure { AppLogger.warning("ComicSource", "Failed to clear provisional source", it) }
                    (listOf(temporary) + if (committed) backups.map { it.second } else emptyList()).forEach { file ->
                        runCatching { if (fileSystem.exists(file)) fileSystem.delete(file) }
                            .onFailure { AppLogger.warning("ComicSource", "Failed to clean source temporary file", it) }
                    }
                }
            }
        }

    private suspend fun parseSourceLocked(
        fileName: String,
        code: String,
        stored: Map<String, StoredComicSource>,
        loadedKeys: MutableSet<String>,
        expectedSourceKey: String? = null,
        register: Boolean = true,
        onIdentified: (String) -> Unit,
    ): ComicSourceInfo {
        val runtime = runtime()
        val className = SOURCE_CLASS_REGEX.find(code)?.groupValues?.get(1) ?: error("Invalid source script")
        val sourceScript =
            """
            (() => {
              $code
              const source = new $className();
              if (typeof source.isAppVersionAfter === "function") {
                source.isAppVersionAfter = target => __veneraIsAppVersionAtLeast(String(target));
              }
              globalThis.__veneraTemp = source;
            })()
            """.trimIndent()
        evaluateCachedScript(runtime, sourceScript, fileName)
        val description =
            runtime
                .evaluate<String>(
                    """
                    (() => {
                      const s = globalThis.__veneraTemp;
                      return __veneraJsonResult({
                        name: s.name,
                        key: s.key,
                        version: s.version || "1.0.0",
                        minAppVersion: s.minAppVersion || null,
                        updateUrl: s.url || null,
                        description: s.description || null,
                        hasAccount: !!s.account,
                        hasSearch: !!s.search,
                        hasFavorites: !!s.favorites,
                        hasCategories: !!s.category && !!s.categoryComics,
                        hasRanking: !!(s.categoryComics && s.categoryComics.ranking),
                        hasComicLike: typeof s.comic?.likeComic === "function",
                        hasComments: typeof s.comic?.loadComments === "function",
                        hasSendComment: typeof s.comic?.sendComment === "function",
                        hasChapterComments: typeof s.comic?.loadChapterComments === "function",
                        hasSendChapterComment: typeof s.comic?.sendChapterComment === "function",
                        hasCommentLike: typeof s.comic?.likeComment === "function",
                        hasCommentVote: typeof s.comic?.voteComment === "function",
                        hasStarRating: typeof s.comic?.starRating === "function",
                        hasThumbnails: typeof s.comic?.loadThumbnails === "function",
                        hasArchiveDownload: !!s.comic?.archive,
                        enableTagsSuggestions: !!s.search?.enableTagsSuggestions,
                        enableTagsTranslate: !!s.comic?.enableTagsTranslate,
                        idMatcher: s.comic?.idMatch ? String(s.comic.idMatch) : null,
                        linkDomains: Array.isArray(s.comic?.link?.domains) ? s.comic.link.domains : [],
                        account: s.account ? {
                          supportsPasswordLogin: typeof s.account.login === "function",
                          loginWebsite: s.account.loginWithWebview?.url || null,
                          registerWebsite: s.account.registerWebsite || null,
                          cookieFields: Array.isArray(s.account.loginWithCookies?.fields)
                            ? s.account.loginWithCookies.fields : []
                        } : null,
                        favorites: s.favorites ? {
                          multiFolder: !!s.favorites.multiFolder,
                          isOldToNewSort: s.favorites.isOldToNewSort ?? null,
                          singleFolderForSingleComic: !!s.favorites.singleFolderForSingleComic,
                          allFavoritesId: s.favorites.allFavoritesId || null,
                          canAddFolder: typeof s.favorites.addFolder === "function",
                          canDeleteFolder: typeof s.favorites.deleteFolder === "function"
                        } : null,
                        explorePages: Array.isArray(s.explore)
                          ? s.explore.map((p, index) => ({title: p.title || "", type: p.type || "", index}))
                          : [],
                        settings: s.settings || {},
                        translation: s.translation || {}
                      });
                    })()
                    """.trimIndent(),
                    "<describe:$fileName>",
                ).decodeJsResult()
        val root = AppJson.parseToJsonElement(description).jsonObject
        val key = root.string("key")?.takeIf { SOURCE_KEY_REGEX.matches(it) } ?: error("Invalid source key")
        requireScriptSourceKey(key)
        require(expectedSourceKey == null || key == expectedSourceKey) {
            "Source key $key does not match expected key $expectedSourceKey"
        }
        onIdentified(key)
        check(loadedKeys.add(key)) { "Duplicate source key: $key" }
        val enabled = stored[key]?.enabled ?: true
        val info = parseSourceInfo(root, key, fileName, enabled)
        info.minAppVersion?.takeIf(String::isNotBlank)?.let { minimumVersion ->
            require(compareVersionStrings(platformServices.versionName, minimumVersion) >= 0) {
                "Source ${info.name} requires Venera $minimumVersion or newer"
            }
        }
        if (!register) return info
        runtime.evaluate<Any?>(
            "ComicSource.sources[${json(key)}] = globalThis.__veneraTemp; delete globalThis.__veneraTemp;",
            "<register:$fileName>",
        )
        val codeHash = code.sha256()
        val previous = stored[key]
        val sourceChanged =
            previous == null ||
                previous.name != info.name ||
                previous.version != info.version ||
                previous.fileName != fileName ||
                previous.enabled != enabled ||
                previous.codeHash != codeHash
        if (sourceChanged) {
            sourceStateRepository.put(
                StoredComicSource(
                    key = key,
                    name = info.name,
                    version = info.version,
                    fileName = fileName,
                    enabled = enabled,
                    codeHash = codeHash,
                    updatedAt = Clock.System.now().toEpochMilliseconds(),
                ),
            )
        }
        runCatching {
            val encoded = AppJson.encodeToString(ComicSourceInfo.serializer(), info)
            if (sourceStateRepository.getData(key, SOURCE_INFO_CACHE_KEY) != encoded) {
                sourceStateRepository.putData(key, SOURCE_INFO_CACHE_KEY, encoded)
            }
        }.onFailure { throwable ->
            AppLogger.warning("ComicSource", "Failed to cache metadata for $key", throwable)
        }
        importLegacySourceData(key)
        bridge.setSettingDefaults(
            key,
            info.settings.mapNotNull { value -> value.defaultValue?.let { value.key to it } }.toMap(),
        )
        // Loading an installed source never fails because init() threw, rejected or timed out.
        runCatching { runSourceInitLocked(key) }.onFailure { throwable ->
            throwable.rethrowIfFatal()
            if (throwable is CancellationException) throw throwable
            AppLogger.warning("ComicSource", "Source $key initialization failed", throwable)
        }
        return info
    }

    /** Awaits an optional, possibly async init() for at most [sourceInitTimeout]; the engine mutex is held. */
    private suspend fun runSourceInitLocked(sourceKey: String) {
        if (!functionExistsLocked(sourceKey, listOf("init"))) return
        val completed =
            withTimeoutOrNull(sourceInitTimeout) {
                callLocked(sourceKey, listOf("init"), emptyList())
                true
            }
        if (completed == null) {
            throw IllegalStateException("Source $sourceKey init() did not finish within $sourceInitTimeout")
        }
    }

    private suspend fun loadCategoryLocked(sourceKey: String): CategoryDefinition {
        val encoded =
            evaluateDispatch<String>(
                bytecodes().category,
                buildJsonObject { put("sourceKey", sourceKey) },
            ).decodeJsResult()
        val envelope = AppJson.parseToJsonElement(encoded).jsonObject
        if (envelope.boolean("ok") == true) {
            return parseCategory(envelope["value"] ?: JsonNull, sourceKey)
        }
        val message = envelope.string("message").orEmpty().ifBlank { "Comic source operation failed" }
        throw ComicSourceScriptException(
            message = message,
            scriptStack = envelope.string("stack"),
            httpStatusCode = envelope["httpStatus"].primitiveInt(),
        )
    }

    private fun parseSourceInfo(
        root: JsonObject,
        key: String,
        fileName: String,
        enabled: Boolean,
    ): ComicSourceInfo {
        val settings =
            root.obj("settings").orEmpty().mapNotNull { (settingKey, element) ->
                val value = element as? JsonObject ?: return@mapNotNull null
                SourceSettingDefinition(
                    key = settingKey,
                    title = value.string("title") ?: settingKey,
                    type = value.string("type") ?: "input",
                    defaultValue = value["default"],
                    options =
                        value.array("options").orEmpty().mapNotNull { option ->
                            val item = option as? JsonObject ?: return@mapNotNull null
                            SelectOption(
                                value = item.string("value").orEmpty(),
                                label = item.string("text", "label") ?: item.string("value").orEmpty(),
                            )
                        },
                    validator = value.string("validator"),
                    buttonText = value.string("buttonText"),
                )
            }
        val translation =
            root.obj("translation").orEmpty().mapValues { (_, element) ->
                (element as? JsonObject)?.stringMap().orEmpty()
            }
        val account =
            root.obj("account")?.let { value ->
                SourceAccountDefinition(
                    supportsPasswordLogin = value.boolean("supportsPasswordLogin") == true,
                    loginWebsite = value.string("loginWebsite"),
                    registerWebsite = value.string("registerWebsite"),
                    cookieFields = value.array("cookieFields").strings(),
                )
            }
        val favorites =
            root.obj("favorites")?.let { value ->
                SourceFavoritesDefinition(
                    multiFolder = value.boolean("multiFolder") == true,
                    isOldToNewSort = value.boolean("isOldToNewSort"),
                    singleFolderForSingleComic = value.boolean("singleFolderForSingleComic") == true,
                    allFavoritesId = value.string("allFavoritesId"),
                    canAddFolder = value.boolean("canAddFolder") == true,
                    canDeleteFolder = value.boolean("canDeleteFolder") == true,
                )
            }
        return ComicSourceInfo(
            key = key,
            name = root.string("name") ?: key,
            version = root.string("version") ?: "1.0.0",
            fileName = fileName,
            enabled = enabled,
            minAppVersion = root.string("minAppVersion"),
            updateUrl = root.string("updateUrl"),
            description = root.string("description"),
            hasAccount = root.boolean("hasAccount") == true,
            hasSearch = root.boolean("hasSearch") == true,
            hasFavorites = root.boolean("hasFavorites") == true,
            hasCategories = root.boolean("hasCategories") == true,
            hasRanking = root.boolean("hasRanking") == true,
            hasComicLike = root.boolean("hasComicLike") == true,
            hasComments = root.boolean("hasComments") == true,
            hasSendComment = root.boolean("hasSendComment") == true,
            hasChapterComments = root.boolean("hasChapterComments") == true,
            hasSendChapterComment = root.boolean("hasSendChapterComment") == true,
            hasCommentLike = root.boolean("hasCommentLike") == true,
            hasCommentVote = root.boolean("hasCommentVote") == true,
            hasStarRating = root.boolean("hasStarRating") == true,
            hasThumbnails = root.boolean("hasThumbnails") == true,
            hasArchiveDownload = root.boolean("hasArchiveDownload") == true,
            enableTagsSuggestions = root.boolean("enableTagsSuggestions") == true,
            enableTagsTranslate = root.boolean("enableTagsTranslate") == true,
            idMatcher = root.string("idMatcher"),
            linkDomains = root.array("linkDomains").strings(),
            account = account,
            favorites = favorites,
            explorePages =
                root.array("explorePages").orEmpty().mapNotNull { item ->
                    val value = item as? JsonObject ?: return@mapNotNull null
                    ExplorePageDefinition(
                        title = value.string("title").orEmpty(),
                        type = value.string("type").orEmpty(),
                        index = value.int("index") ?: 0,
                    )
                },
            settings = settings,
            translation = translation,
        )
    }

    private fun parseSelectOptions(value: JsonElement): List<SelectOption> =
        when (value) {
            is JsonObject -> {
                value.map { (optionValue, label) ->
                    SelectOption(optionValue, (label as? JsonPrimitive)?.contentOrNull ?: optionValue)
                }
            }

            is JsonArray -> {
                value.flatMap { item ->
                    when (item) {
                        is JsonObject -> {
                            val optionValue = item.string("value", "key")
                            if (optionValue != null) {
                                listOf(
                                    SelectOption(
                                        optionValue,
                                        item.string("label", "text", "title") ?: optionValue,
                                    ),
                                )
                            } else {
                                item.map { (key, label) ->
                                    SelectOption(key, (label as? JsonPrimitive)?.contentOrNull ?: key)
                                }
                            }
                        }

                        is JsonPrimitive -> {
                            val parts = item.content.split('-', limit = 2)
                            listOf(SelectOption(parts.first(), parts.getOrElse(1) { parts.first() }))
                        }

                        else -> {
                            emptyList()
                        }
                    }
                }
            }

            is JsonPrimitive -> {
                listOf(SelectOption(value.content, value.content))
            }
        }

    private fun parseOptionGroups(
        value: JsonElement,
        category: String? = null,
    ): List<OptionGroup> =
        (value as? JsonArray).orEmpty().mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val showWhen = item.array("showWhen").strings().takeIf(List<String>::isNotEmpty)
            val notShowWhen = item.array("notShowWhen").strings().takeIf(List<String>::isNotEmpty)
            if (category != null && showWhen != null && category !in showWhen) return@mapNotNull null
            if (category != null && category in notShowWhen.orEmpty()) return@mapNotNull null
            val options =
                item.array("options").orEmpty().mapNotNull { option ->
                    when (option) {
                        is JsonPrimitive -> {
                            val parts = option.content.split('-', limit = 2)
                            if (parts.size < 2) null else SelectOption(parts.first(), parts.last())
                        }

                        is JsonObject -> {
                            val optionValue = option.string("value", "key") ?: return@mapNotNull null
                            SelectOption(optionValue, option.string("label", "text") ?: optionValue)
                        }

                        else -> {
                            null
                        }
                    }
                }
            OptionGroup(
                label = item.string("label").orEmpty(),
                type = item.string("type") ?: "select",
                options = options,
                defaultValue = item["default"],
                showWhen = showWhen,
                notShowWhen = notShowWhen,
            ).takeIf { it.options.isNotEmpty() }
        }

    private fun importLegacySourceData(sourceKey: String) {
        val file = sourceDirectory / "$sourceKey.data"
        if (!fileSystem.exists(file)) return
        val temporary = sourceDirectory / "$sourceKey.data.migrating"
        runCatching {
            val root = AppJson.parseToJsonElement(fileSystem.read(file) { readUtf8() }).jsonObject
            root.forEach { (key, value) ->
                if (!isReservedSourceDataKey(key) && sourceStateRepository.getData(sourceKey, key) == null) {
                    sourceStateRepository.putData(sourceKey, key, value.toString())
                }
            }
            clearLegacySourceData(sourceKey)
        }.onFailure { throwable ->
            throwable.runCleanup { fileSystem.delete(temporary) }
            AppLogger.warning("ComicSource", "Failed to import $sourceKey.data", throwable)
        }
    }

    private fun clearLegacySourceData(sourceKey: String) {
        val file = sourceDirectory / "$sourceKey.data"
        if (!fileSystem.exists(file)) return
        val temporary = sourceDirectory / "$sourceKey.data.migrating"
        try {
            fileSystem.write(temporary) { writeUtf8("{}") }
            replaceFile(temporary, file)
        } finally {
            runCatching { fileSystem.delete(temporary) }.onFailure { throwable ->
                AppLogger.warning("ComicSource", "Could not delete temporary source data", throwable)
            }
        }
    }

    private suspend fun <T> resultFromCall(
        sourceKey: String,
        operation: String,
        block: suspend () -> T,
    ): AppResult<T> =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                val source =
                    mutableSources.value.firstOrNull { it.key == sourceKey }
                        ?: return@withLock AppResult.Failure("Unknown source: $sourceKey")
                if (!source.enabled) return@withLock AppResult.Failure("Source is disabled: ${source.name}")
                try {
                    ensureSourceLoadedLocked(sourceKey)
                    AppResult.Success(block())
                } catch (throwable: Throwable) {
                    throwable.rethrowIfFatal()
                    if (throwable is CancellationException) throw throwable
                    if (
                        operation != "login" &&
                        throwable.message?.contains("Login expired", ignoreCase = true) == true &&
                        reloginLocked(sourceKey)
                    ) {
                        try {
                            return@withLock AppResult.Success(block())
                        } catch (retryError: Throwable) {
                            retryError.rethrowIfFatal()
                            if (retryError is CancellationException) throw retryError
                            AppLogger.warning(
                                "ComicSource",
                                "$sourceKey failed to $operation after re-login",
                                retryError,
                            )
                            return@withLock AppResult.Failure(
                                retryError.message ?: "$sourceKey failed to $operation",
                                retryError,
                            )
                        }
                    }
                    AppLogger.warning("ComicSource", "$sourceKey failed to $operation", throwable)
                    AppResult.Failure(throwable.message ?: "$sourceKey failed to $operation", throwable)
                }
            }
        }

    private suspend fun reloginLocked(sourceKey: String): Boolean {
        if (!functionExistsLocked(sourceKey, listOf("account", "login"))) return false
        val account =
            sourceStateRepository
                .getData(sourceKey, "account")
                ?.let { encoded -> runCatching { AppJson.parseToJsonElement(encoded) as? JsonArray }.getOrNull() }
                ?.strings()
                .orEmpty()
        return account.size >= 2 &&
            runCatching {
                callLocked(sourceKey, listOf("account", "login"), listOf(json(account[0]), json(account[1])))
                true
            }.onFailure { error ->
                error.rethrowIfFatal()
                if (error is CancellationException) throw error
                AppLogger.warning("ComicSource", "$sourceKey re-login failed", error)
            }.getOrDefault(false)
    }

    private suspend fun callImageLoadingConfigLocked(
        sourceKey: String,
        path: List<Any>,
        arguments: List<JsonElement>,
        fallbackUrl: String,
        allowRetryAndModify: Boolean,
    ): ImageLoadingConfig {
        val encoded =
            evaluateDispatch<String>(
                bytecodes().imageConfig,
                sourceRequest(sourceKey, path, arguments) {
                    put("fallbackUrl", fallbackUrl)
                    put("allowRetryAndModify", allowRetryAndModify)
                },
            ).decodeJsResult()
        return parseImageLoadingConfig(AppJson.parseToJsonElement(encoded).jsonObject, fallbackUrl)
    }

    private fun parseImageLoadingConfig(
        value: JsonObject,
        fallbackUrl: String,
    ): ImageLoadingConfig =
        ImageLoadingConfig(
            url = value.string("url") ?: fallbackUrl,
            method = value.string("method") ?: "GET",
            headers = value.obj("headers")?.stringMap().orEmpty(),
            body =
                value["data"]
                    ?.takeUnless { data -> data is JsonNull }
                    ?.let { data -> if (data is JsonPrimitive) data.content else data.toString() },
            bodyBytes =
                value
                    .array("dataBytes")
                    ?.mapNotNull { element ->
                        element
                            .primitiveContent()
                            ?.toIntOrNull()
                            ?.takeIf { it in 0..255 }
                            ?.toByte()
                    }?.toByteArray(),
            cacheKey = value.string("cacheKey"),
            timeoutMillis = value["timeoutMillis"].primitiveContent()?.toLongOrNull()?.takeIf { it > 0 },
            responseCallbackId = value.string("responseCallbackId"),
            loadFailedCallbackId = value.string("loadFailedCallbackId"),
            modifyImageScript = value.string("modifyImageScript"),
        )

    private suspend fun callLocked(
        sourceKey: String,
        path: List<Any>,
        arguments: List<JsonElement>,
    ): JsonElement {
        val encoded =
            evaluateDispatch<String>(
                bytecodes().call,
                sourceRequest(sourceKey, path, arguments),
            ).decodeJsResult()
        val envelope = AppJson.parseToJsonElement(encoded).jsonObject
        if (envelope.boolean("ok") == true) return envelope["value"] ?: JsonNull
        val message = envelope.string("message").orEmpty().ifBlank { "Comic source operation failed" }
        throw ComicSourceScriptException(
            message = message,
            scriptStack = envelope.string("stack"),
            httpStatusCode = envelope["httpStatus"].primitiveInt(),
        )
    }

    private suspend fun readLocked(sourceKey: String, path: List<Any>): JsonElement {
        val encoded =
            evaluateDispatch<String>(
                bytecodes().read,
                sourceRequest(sourceKey, path),
            ).decodeJsResult()
        return AppJson.parseToJsonElement(encoded)
    }

    private suspend fun functionExistsLocked(sourceKey: String, path: List<Any>): Boolean {
        val cacheKey = SourceMemberKey(sourceKey, path.toList())
        functionExistsCache[cacheKey]?.let { return it }
        return evaluateDispatch<Boolean>(
            bytecodes().functionExists,
            sourceRequest(sourceKey, path),
        ).also { exists -> functionExistsCache[cacheKey] = exists }
    }

    private fun parseComicPage(
        value: JsonElement,
        sourceKey: String,
        usesNext: Boolean = false,
    ): ComicPage {
        val root = value as? JsonObject
        val list = root?.array("comics") ?: value as? JsonArray ?: JsonArray(emptyList())
        return ComicPage(
            comics = list.mapNotNull { item -> (item as? JsonObject)?.let { Comic.fromJson(it, sourceKey) } },
            next = root?.get("next")?.primitiveContent(),
            maxPage = root?.int("maxPage"),
            usesNext = usesNext,
        )
    }

    private fun parseExplore(value: JsonElement, sourceKey: String): ExplorePageContent {
        val root = value as? JsonObject
        root?.array("comics")?.let { comics ->
            return ExplorePageContent(
                comics = comics.mapNotNull { item -> (item as? JsonObject)?.let { Comic.fromJson(it, sourceKey) } },
                next = root["next"].primitiveContent(),
                maxPage = root.int("maxPage"),
            )
        }
        val sections = mutableListOf<ExploreSection>()
        val comics = mutableListOf<Comic>()
        val content = root?.array("data") ?: value
        when (content) {
            is JsonObject -> {
                content.forEach { (title, sectionContent) ->
                    if (sectionContent is JsonArray) {
                        sections += ExploreSection(title, sectionContent.parseComics(sourceKey))
                    }
                }
            }

            is JsonArray -> {
                content.forEachIndexed { index, item ->
                    when (item) {
                        is JsonArray -> {
                            sections += ExploreSection("", item.parseComics(sourceKey))
                        }

                        is JsonObject -> {
                            val sectionComics = item.array("comics")
                            if (sectionComics != null) {
                                sections +=
                                    ExploreSection(
                                        title = item.string("title").orEmpty(),
                                        comics = sectionComics.parseComics(sourceKey),
                                        viewMore = item["viewMore"]?.let { parseJumpTarget(sourceKey, it) },
                                    )
                            } else if (item.string("id") != null) {
                                comics += Comic.fromJson(item, sourceKey)
                            } else {
                                AppLogger.info("ComicSource", "Ignored mixed explore item $index")
                            }
                        }

                        else -> {
                            AppLogger.info("ComicSource", "Ignored unsupported explore item $index")
                        }
                    }
                }
            }

            else -> {
                AppLogger.info("ComicSource", "Ignored unsupported explore response")
            }
        }
        return ExplorePageContent(
            sections = sections,
            comics = comics,
            next = root?.get("next").primitiveContent(),
            maxPage = root?.int("maxPage"),
        )
    }

    private fun parseCategory(value: JsonElement, sourceKey: String): CategoryDefinition {
        val root = value as? JsonObject ?: error("Invalid category data")
        val parts =
            (root.array("parts") ?: root.array("categories")).orEmpty().mapNotNull { rawPart ->
                val part = rawPart as? JsonObject ?: return@mapNotNull null
                val items =
                    part.array("categories") ?: part.array("items") ?: part.array("all") ?: JsonArray(emptyList())
                val legacyType = part.string("itemType") ?: "category"
                val parameters = part.array("categoryParams").strings()
                val groupParameter = part.string("groupParam")
                CategoryPart(
                    name = part.string("title", "name").orEmpty(),
                    type = part.string("type") ?: if (part.int("randomNumber") != null) "random" else "fixed",
                    categories =
                        items.mapIndexedNotNull { index, rawItem ->
                            if (rawItem is JsonObject) {
                                CategoryItem(
                                    label = rawItem.string("label", "name").orEmpty(),
                                    target = parseJumpTarget(sourceKey, rawItem["target"] ?: rawItem),
                                )
                            } else {
                                val label = rawItem.primitiveContent() ?: return@mapIndexedNotNull null
                                val parameter = groupParameter ?: parameters.getOrNull(index)
                                val target =
                                    when (legacyType) {
                                        "search" -> {
                                            PageJumpTarget(
                                                sourceKey,
                                                "search",
                                                buildJsonObject { put("text", label) },
                                            )
                                        }

                                        "search_with_namespace" -> {
                                            PageJumpTarget(
                                                sourceKey,
                                                "search",
                                                buildJsonObject {
                                                    put("text", "${part.string("name").orEmpty()}:$label")
                                                },
                                            )
                                        }

                                        "category" -> {
                                            PageJumpTarget(
                                                sourceKey,
                                                "category",
                                                buildJsonObject {
                                                    put("category", label)
                                                    parameter?.let { put("param", it) }
                                                },
                                            )
                                        }

                                        else -> {
                                            PageJumpTarget(sourceKey, legacyType)
                                        }
                                    }
                                CategoryItem(label, target)
                            }
                        },
                    randomNumber = part.int("randomNumber"),
                )
            }
        return CategoryDefinition(
            title = root.string("title").orEmpty(),
            parts = parts,
            enableRankingPage = root.boolean("enableRankingPage") == true,
        )
    }

    private fun parseJumpTarget(sourceKey: String, value: JsonElement): PageJumpTarget {
        if (value is JsonObject) {
            val page = value.string("page") ?: value.string("action") ?: "search"
            val attributes =
                value.obj("attributes") ?: JsonObject(value.filterKeys { it != "page" && it != "action" })
            return PageJumpTarget(sourceKey = sourceKey, page = page, attributes = attributes)
        }
        val encoded = (value as? JsonPrimitive)?.contentOrNull.orEmpty()
        val page = encoded.substringBefore(':', "search")
        val payload = encoded.substringAfter(':', "")
        return PageJumpTarget(
            sourceKey = sourceKey,
            page = page,
            attributes =
                buildJsonObject {
                    if (page == "search") put("text", payload)
                    if (page == "category") put("category", payload.substringBefore('@'))
                    if (page == "category" && '@' in payload) put("param", payload.substringAfter('@'))
                },
        )
    }

    private fun sourceRequest(
        sourceKey: String,
        path: List<Any>,
        arguments: List<JsonElement> = emptyList(),
        extra: JsonObjectBuilder.() -> Unit = {},
    ): JsonObject =
        buildJsonObject {
            put("sourceKey", sourceKey)
            put("path", path.toJsonElement())
            put("arguments", JsonArray(arguments))
            extra()
        }

    private suspend inline fun <reified T> evaluateDispatch(
        bytecode: ByteArray,
        request: JsonObject,
    ): T {
        invocationInput = request.toString().toAsciiJson()
        return try {
            runtime().evaluate(bytecode)
        } finally {
            invocationInput = ""
        }
    }

    private fun runtime(): JavaScriptRuntime = quickJs ?: error("Comic source runtime is not initialized")

    private fun bytecodes(): SourceDispatchBytecodes =
        dispatchBytecodes ?: error("Comic source dispatcher is not initialized")

    private fun replaceFile(source: Path, target: Path) {
        val sourcePath = Paths.get(source.toString())
        val targetPath = Paths.get(target.toString())
        runCatching {
            Files.move(sourcePath, targetPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }.onFailure {
            Files.move(sourcePath, targetPath, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun sanitizeSourceFileName(value: String): String {
        val normalized = sourceScriptFileName(value).replace(Regex("[^A-Za-z0-9_.-]"), "_")
        require(normalized.isNotBlank()) { "Invalid source file name" }
        return if (normalized.endsWith(".js", ignoreCase = true)) normalized else "$normalized.js"
    }

    private suspend fun <T> result(operation: String, block: suspend () -> T): AppResult<T> =
        withContext(Dispatchers.Default) {
            runCatching { block() }.fold(
                onSuccess = { value -> AppResult.Success(value) },
                onFailure = { throwable ->
                    throwable.rethrowIfFatal()
                    if (throwable is CancellationException) throw throwable
                    AppLogger.warning("ComicSource", "Failed to $operation", throwable)
                    AppResult.Failure(throwable.message ?: "Failed to $operation", throwable)
                },
            )
        }

    private companion object {
        const val MAX_JS_MEMORY = 128L * 1024L * 1024L
        const val MAX_JS_STACK = 2L * 1024L * 1024L
        const val MAX_SOURCE_BYTECODE_CACHE_BYTES = 16L * 1024L * 1024L
        const val SOURCE_BYTECODE_CACHE_VERSION = 1
        val SOURCE_CLASS_REGEX = Regex("(?m)^\\s*class\\s+([A-Za-z_$][A-Za-z0-9_$]*)\\s+extends\\s+ComicSource\\b")
        val SOURCE_KEY_REGEX = Regex("^[A-Za-z0-9_]+$")
        val RESULT_BRIDGE_SCRIPT =
            """
            (() => {
              globalThis.__veneraJsonReplacer = (_key, value) => {
                if (value instanceof Map) {
                  return Object.fromEntries(
                    Array.from(value, ([key, nestedValue]) => [String(key), nestedValue])
                  );
                }
                if (value instanceof Set) return Array.from(value);
                if (typeof value === "bigint") return String(value);
                if (value instanceof ArrayBuffer) return Array.from(new Uint8Array(value));
                if (ArrayBuffer.isView(value)) {
                  return Array.from(new Uint8Array(value.buffer, value.byteOffset, value.byteLength));
                }
                return value;
              };

              const utf8Length = text => {
                let length = 0;
                for (let index = 0; index < text.length; index++) {
                  let codePoint = text.charCodeAt(index);
                  if (codePoint >= 0xD800 && codePoint <= 0xDBFF) {
                    const low = index + 1 < text.length ? text.charCodeAt(index + 1) : 0;
                    if (low >= 0xDC00 && low <= 0xDFFF) {
                      codePoint = 0x10000 + ((codePoint - 0xD800) << 10) + (low - 0xDC00);
                      index++;
                    } else {
                      codePoint = 0xFFFD;
                    }
                  } else if (codePoint >= 0xDC00 && codePoint <= 0xDFFF) {
                    codePoint = 0xFFFD;
                  }
                  length += codePoint <= 0x7F ? 1 : codePoint <= 0x7FF ? 2 : codePoint <= 0xFFFF ? 3 : 4;
                }
                return length;
              };

              const writeUtf8 = (text, bytes) => {
                let offset = 0;
                for (let index = 0; index < text.length; index++) {
                  let codePoint = text.charCodeAt(index);
                  if (codePoint >= 0xD800 && codePoint <= 0xDBFF) {
                    const low = index + 1 < text.length ? text.charCodeAt(index + 1) : 0;
                    if (low >= 0xDC00 && low <= 0xDFFF) {
                      codePoint = 0x10000 + ((codePoint - 0xD800) << 10) + (low - 0xDC00);
                      index++;
                    } else {
                      codePoint = 0xFFFD;
                    }
                  } else if (codePoint >= 0xDC00 && codePoint <= 0xDFFF) {
                    codePoint = 0xFFFD;
                  }
                  if (codePoint <= 0x7F) {
                    bytes[offset++] = codePoint;
                  } else if (codePoint <= 0x7FF) {
                    bytes[offset++] = 0xC0 | (codePoint >> 6);
                    bytes[offset++] = 0x80 | (codePoint & 0x3F);
                  } else if (codePoint <= 0xFFFF) {
                    bytes[offset++] = 0xE0 | (codePoint >> 12);
                    bytes[offset++] = 0x80 | ((codePoint >> 6) & 0x3F);
                    bytes[offset++] = 0x80 | (codePoint & 0x3F);
                  } else {
                    bytes[offset++] = 0xF0 | (codePoint >> 18);
                    bytes[offset++] = 0x80 | ((codePoint >> 12) & 0x3F);
                    bytes[offset++] = 0x80 | ((codePoint >> 6) & 0x3F);
                    bytes[offset++] = 0x80 | (codePoint & 0x3F);
                  }
                }
                return offset;
              };

              const utf8SinglePassLimit = 4 * 1024 * 1024;
              globalThis.__veneraUtf8Bytes = value => {
                const text = String(value);
                const capacity = text.length <= utf8SinglePassLimit ? text.length * 3 : utf8Length(text);
                const bytes = new Int8Array(capacity);
                const length = writeUtf8(text, bytes);
                return length === capacity ? bytes : bytes.slice(0, length);
              };

              globalThis.__veneraUtf8Text = value => {
                let bytes;
                if (value instanceof ArrayBuffer) {
                  bytes = new Uint8Array(value);
                } else if (ArrayBuffer.isView(value)) {
                  bytes = new Uint8Array(value.buffer, value.byteOffset, value.byteLength);
                } else {
                  throw new TypeError("UTF-8 bridge value must be binary");
                }
                let result = "";
                let codeUnits = [];
                const append = codePoint => {
                  if (codePoint <= 0xFFFF) {
                    codeUnits.push(codePoint);
                  } else {
                    const adjusted = codePoint - 0x10000;
                    codeUnits.push(0xD800 | (adjusted >> 10));
                    codeUnits.push(0xDC00 | (adjusted & 0x3FF));
                  }
                  if (codeUnits.length >= 8192) {
                    result += String.fromCharCode(...codeUnits);
                    codeUnits = [];
                  }
                };

                const continuation = byte => (byte & 0xC0) === 0x80;
                for (let index = 0; index < bytes.length;) {
                  const first = bytes[index++];
                  if (first < 0x80) {
                    append(first);
                  } else if (
                    first >= 0xC2 && first <= 0xDF &&
                    index < bytes.length && continuation(bytes[index])
                  ) {
                    append(((first & 0x1F) << 6) | (bytes[index++] & 0x3F));
                  } else if (
                    first >= 0xE0 && first <= 0xEF && index + 1 < bytes.length &&
                    continuation(bytes[index]) && continuation(bytes[index + 1]) &&
                    !(first === 0xE0 && bytes[index] < 0xA0) &&
                    !(first === 0xED && bytes[index] >= 0xA0)
                  ) {
                    append(
                      ((first & 0x0F) << 12) |
                      ((bytes[index++] & 0x3F) << 6) |
                      (bytes[index++] & 0x3F)
                    );
                  } else if (
                    first >= 0xF0 && first <= 0xF4 && index + 2 < bytes.length &&
                    continuation(bytes[index]) && continuation(bytes[index + 1]) &&
                    continuation(bytes[index + 2]) &&
                    !(first === 0xF0 && bytes[index] < 0x90) &&
                    !(first === 0xF4 && bytes[index] >= 0x90)
                  ) {
                    append(
                      ((first & 0x07) << 18) |
                      ((bytes[index++] & 0x3F) << 12) |
                      ((bytes[index++] & 0x3F) << 6) |
                      (bytes[index++] & 0x3F)
                    );
                  } else {
                    append(0xFFFD);
                  }
                }
                return result + String.fromCharCode(...codeUnits);
              };

              const bridgeUtf8Key = "__venera_bridge_utf8__";
              const bridgeJsonKey = "__venera_bridge_json__";
              const bridgeUriKey = "__venera_bridge_uri__";
              const bridgeKeyPrefix = "__venera_bridge_key__:";
              const bridgeReservedKeys = new Set([
                bridgeUtf8Key,
                bridgeJsonKey,
                bridgeUriKey,
                "__proto__",
                "constructor",
                "prototype"
              ]);
              const maxBridgeValueDepth = 128;
              globalThis.__veneraByteArray = value => {
                const bytes = value instanceof ArrayBuffer
                  ? new Int8Array(value)
                  : new Int8Array(value.buffer, value.byteOffset, value.byteLength);
                // JNI copies the backing buffer, so partial views must have their own buffer.
                return bytes.byteOffset === 0 && bytes.byteLength === bytes.buffer.byteLength
                  ? bytes : bytes.slice();
              };
              const isAscii = value => !/[\u0000\u0080-\uffff]/.test(value);
              const isSafeBridgeKey = value => {
                for (let index = 0; index < value.length; index++) {
                  const code = value.charCodeAt(index);
                  if (code < 0x20 || code > 0x7E) return false;
                }
                return true;
              };
              const encodeBridgeKey = value => {
                const key = String(value);
                if (
                  isSafeBridgeKey(key) &&
                  !bridgeReservedKeys.has(key) &&
                  !key.startsWith(bridgeKeyPrefix)
                ) {
                  return key;
                }
                const bytes = globalThis.__veneraUtf8Bytes(key);
                let hex = "";
                for (const byte of bytes) hex += (byte & 0xFF).toString(16).padStart(2, "0");
                return bridgeKeyPrefix + hex;
              };
              const decodeBridgeKey = key => {
                if (!key.startsWith(bridgeKeyPrefix)) return key;
                const hex = key.slice(bridgeKeyPrefix.length);
                if (hex.length === 0 || hex.length % 2 !== 0 || !/^[0-9a-f]+$/i.test(hex)) {
                  throw new TypeError("Invalid encoded bridge key");
                }
                const bytes = new Uint8Array(hex.length / 2);
                for (let index = 0; index < bytes.length; index++) {
                  bytes[index] = parseInt(hex.slice(index * 2, index * 2 + 2), 16);
                }
                return globalThis.__veneraUtf8Text(bytes);
              };
              const encodeBridgeValue = (value, parents = new Set(), depth = 0) => {
                if (typeof value === "string") {
                  return isAscii(value) ? value : {[bridgeUriKey]: encodeURIComponent(JSON.stringify(value))};
                }
                if (value == null || typeof value !== "object") return value;
                if (value instanceof ArrayBuffer || ArrayBuffer.isView(value)) {
                  return globalThis.__veneraByteArray(value);
                }
                if (depth >= maxBridgeValueDepth) {
                  throw new TypeError("Bridge value nesting is too deep");
                }
                if (parents.has(value)) throw new TypeError("Cannot send a cyclic bridge value");
                parents.add(value);
                try {
                  if (Array.isArray(value)) {
                    return value.map(
                      nestedValue => encodeBridgeValue(nestedValue, parents, depth + 1)
                    );
                  }
                  if (value instanceof Map) {
                    return Object.fromEntries(
                      Array.from(value, ([key, nestedValue]) => [
                        encodeBridgeKey(key),
                        encodeBridgeValue(nestedValue, parents, depth + 1)
                      ])
                    );
                  }
                  if (value instanceof Set) {
                    return Array.from(
                      value,
                      nestedValue => encodeBridgeValue(nestedValue, parents, depth + 1)
                    );
                  }
                  return Object.fromEntries(
                    Object.entries(value).map(([key, nestedValue]) => [
                      encodeBridgeKey(key),
                      encodeBridgeValue(nestedValue, parents, depth + 1)
                    ])
                  );
                } finally {
                  parents.delete(value);
                }
              };

              const decodeBridgeValue = (value, depth = 0) => {
                if (value == null || typeof value !== "object") return value;
                if (value instanceof ArrayBuffer || ArrayBuffer.isView(value)) return value;
                if (depth >= maxBridgeValueDepth) {
                  throw new TypeError("Bridge value nesting is too deep");
                }
                const keys = Object.keys(value);
                const encodedUtf8 = value[bridgeUtf8Key];
                if (keys.length === 1 && keys[0] === bridgeJsonKey && typeof value[bridgeJsonKey] === "string") {
                  return JSON.parse(value[bridgeJsonKey]);
                }
                if (keys.length === 1 && keys[0] === bridgeUriKey && typeof value[bridgeUriKey] === "string") {
                  return JSON.parse(decodeURIComponent(value[bridgeUriKey]));
                }
                if (
                  keys.length === 1 && keys[0] === bridgeUtf8Key &&
                  (encodedUtf8 instanceof ArrayBuffer || ArrayBuffer.isView(encodedUtf8))
                ) {
                  return globalThis.__veneraUtf8Text(value[bridgeUtf8Key]);
                }
                if (Array.isArray(value)) {
                  return value.map(nestedValue => decodeBridgeValue(nestedValue, depth + 1));
                }
                return Object.fromEntries(
                  Object.entries(value).map(([key, nestedValue]) => [
                    decodeBridgeKey(key),
                    decodeBridgeValue(nestedValue, depth + 1)
                  ])
                );
              };

              const asyncBridgeMethods = new Set(["http", "delay", "compute"]);
              const asyncUiFunctions = new Set(["showDialog", "showInputDialog", "showSelectDialog"]);
              globalThis.sendMessage = message => {
                const encoded = encodeBridgeValue(message);
                if (asyncBridgeMethods.has(message?.method) ||
                    (message?.method === "UI" && asyncUiFunctions.has(message?.function))) {
                  return __veneraNativeSendMessageAsync(encoded).then(decodeBridgeValue);
                }
                return decodeBridgeValue(__veneraNativeSendMessage(encoded));
              };

              globalThis.__veneraResultText = value => {
                const text = String(value);
                try {
                  return encodeURIComponent(text);
                } catch (error) {
                  if (!(error instanceof URIError)) throw error;
                  return encodeURIComponent(text.replace(/[\uD800-\uDFFF]/g, (unit, index) => {
                    const code = unit.charCodeAt(0);
                    const neighbor = text.charCodeAt(index + (code <= 0xDBFF ? 1 : -1));
                    const paired = code <= 0xDBFF
                      ? neighbor >= 0xDC00 && neighbor <= 0xDFFF
                      : neighbor >= 0xD800 && neighbor <= 0xDBFF;
                    return paired ? unit : "\uFFFD";
                  }));
                }
              };
              globalThis.__veneraJsonResult = value => {
                const json = JSON.stringify(
                  value === undefined ? null : value,
                  globalThis.__veneraJsonReplacer
                );
                return globalThis.__veneraResultText(json ?? "null");
              };
            })()
            """.trimIndent()
        val IMAGE_CALLBACK_BRIDGE_SCRIPT =
            """
            (() => {
              const callbacks = new Map();
              let sequence = 0;

              const register = (sourceKey, kind, callback) => {
                if (typeof callback !== "function") return null;
                const id = sourceKey + ":" + kind + ":" + (++sequence);
                callbacks.set(id, {sourceKey, kind, callback});
                return id;
              };

              globalThis.__veneraPrepareImageConfig = (sourceKey, value, fallbackUrl, allowRetryAndModify) => {
                const config = value && typeof value === "object" ? value : {};
                const binaryData = config.data instanceof ArrayBuffer
                  ? new Uint8Array(config.data)
                  : (ArrayBuffer.isView(config.data)
                    ? new Uint8Array(config.data.buffer, config.data.byteOffset, config.data.byteLength)
                    : null);
                return {
                  url: typeof config.url === "string" && config.url.length > 0 ? config.url : fallbackUrl,
                  method: typeof config.method === "string" && config.method.length > 0 ? config.method : "GET",
                  headers: config.headers && typeof config.headers === "object" ? config.headers : {},
                  data: binaryData ? null : (config.data ?? null),
                  dataBytes: binaryData ? Array.from(binaryData) : null,
                  cacheKey: typeof config.cacheKey === "string" ? config.cacheKey : null,
                  timeoutMillis: Number.isSafeInteger(config.timeoutMillis) && config.timeoutMillis > 0
                    ? config.timeoutMillis
                    : null,
                  responseCallbackId: register(sourceKey, "response", config.onResponse),
                  loadFailedCallbackId: allowRetryAndModify
                    ? register(sourceKey, "failure", config.onLoadFailed)
                    : null,
                  modifyImageScript: allowRetryAndModify && typeof config.modifyImage === "string"
                    ? config.modifyImage
                    : null
                };
              };

              globalThis.__veneraGetImageCallback = (sourceKey, id, kind) => {
                const entry = callbacks.get(id);
                if (!entry || entry.sourceKey !== sourceKey || entry.kind !== kind) {
                  throw new Error("Image callback is missing or no longer valid");
                }
                return entry.callback;
              };

              globalThis.__veneraReleaseImageCallbacks = (sourceKey, ids) => {
                if (!Array.isArray(ids)) return;
                for (const id of ids) {
                  const entry = callbacks.get(id);
                  if (entry?.sourceKey === sourceKey) callbacks.delete(id);
                }
              };
            })()
            """.trimIndent()
        val SOURCE_DISPATCH_SCRIPT =
            """
            (() => {
              const request = () => JSON.parse(__veneraInvocationInput());
              const sourceFor = sourceKey => {
                const source = ComicSource.sources[sourceKey];
                if (!source) throw new Error("Unknown source: " + sourceKey);
                return source;
              };
              const resolveMember = (source, path) => {
                if (!Array.isArray(path) || path.length === 0) {
                  throw new Error("Source member path is empty");
                }
                let owner = source;
                for (let index = 0; index < path.length - 1; index++) {
                  owner = owner?.[path[index]];
                  if (owner == null) return {owner: null, value: undefined};
                }
                return {owner, value: owner?.[path[path.length - 1]]};
              };
              const failure = error => {
                const httpStatus = Number(
                  error?.status ?? error?.statusCode ?? error?.response?.status ?? error?.code
                );
                return __veneraJsonResult({
                  ok: false,
                  message: String(error?.message ?? error ?? "Comic source operation failed"),
                  stack: String(error?.stack ?? ""),
                  httpStatus: Number.isInteger(httpStatus) && httpStatus >= 100 && httpStatus <= 599
                    ? httpStatus
                    : null
                });
              };

              globalThis.__veneraDispatchCall = async () => {
                try {
                  const input = request();
                  const member = resolveMember(sourceFor(input.sourceKey), input.path);
                  if (typeof member.value !== "function") {
                    throw new Error("Missing function: " + input.path.join("."));
                  }
                  const value = await member.value.apply(member.owner, input.arguments);
                  return __veneraJsonResult({ok: true, value});
                } catch (error) {
                  return failure(error);
                }
              };

              globalThis.__veneraDispatchRead = () => {
                const input = request();
                let value = ComicSource.sources[input.sourceKey];
                for (const key of input.path) value = value?.[key];
                return __veneraJsonResult(value);
              };

              globalThis.__veneraDispatchFunctionExists = () => {
                const input = request();
                let value = ComicSource.sources[input.sourceKey];
                for (const key of input.path) value = value?.[key];
                return typeof value === "function";
              };

              globalThis.__veneraDispatchCategory = async () => {
                try {
                  const input = request();
                  const root = sourceFor(input.sourceKey).category;
                  if (root == null || typeof root !== "object") {
                    return __veneraJsonResult({ok: true, value: null});
                  }
                  const partKey = Array.isArray(root.parts) ? "parts" : "categories";
                  const sourceParts = Array.isArray(root[partKey]) ? root[partKey] : [];
                  const parts = [];
                  for (const part of sourceParts) {
                    if (part != null && part.type === "dynamic" && typeof part.loader === "function") {
                      parts.push({...part, categories: await part.loader.call(part)});
                    } else {
                      parts.push(part);
                    }
                  }
                  return __veneraJsonResult({ok: true, value: {...root, [partKey]: parts}});
                } catch (error) {
                  return failure(error);
                }
              };

              globalThis.__veneraDispatchImageConfig = async () => {
                const input = request();
                const member = resolveMember(sourceFor(input.sourceKey), input.path);
                if (typeof member.value !== "function") {
                  throw new Error("Missing function: " + input.path.join("."));
                }
                const value = await member.value.apply(member.owner, input.arguments);
                return __veneraJsonResult(globalThis.__veneraPrepareImageConfig(
                  input.sourceKey,
                  value,
                  input.fallbackUrl,
                  input.allowRetryAndModify
                ));
              };

              globalThis.__veneraDispatchImageResponse = async () => {
                const input = request();
                const callback = globalThis.__veneraGetImageCallback(
                  input.sourceKey,
                  input.callbackId,
                  "response"
                );
                const output = await callback(__veneraImageResponseInput());
                if (output instanceof ArrayBuffer || ArrayBuffer.isView(output)) {
                  return globalThis.__veneraByteArray(output);
                }
                if (Array.isArray(output)) return new Int8Array(output);
                throw new Error("Image onResponse callback returned invalid data");
              };

              globalThis.__veneraDispatchImageRecovery = async () => {
                const input = request();
                const callback = globalThis.__veneraGetImageCallback(
                  input.sourceKey,
                  input.callbackId,
                  "failure"
                );
                const value = await callback();
                if (value == null || typeof value !== "object") return __veneraJsonResult(null);
                return __veneraJsonResult(globalThis.__veneraPrepareImageConfig(
                  input.sourceKey,
                  value,
                  input.fallbackUrl,
                  true
                ));
              };

              globalThis.__veneraDispatchReleaseImageCallbacks = () => {
                const input = request();
                globalThis.__veneraReleaseImageCallbacks(input.sourceKey, input.callbackIds);
              };

              globalThis.__veneraDispatchCancelLoading = () => {
                const input = request();
                if (typeof globalThis.__veneraCancelLoading === "function") {
                  globalThis.__veneraCancelLoading(input.loadingId);
                }
              };
            })()
            """.trimIndent()
    }
}

private class SourceDispatchBytecodes(
    val call: ByteArray,
    val read: ByteArray,
    val functionExists: ByteArray,
    val category: ByteArray,
    val imageConfig: ByteArray,
    val imageResponse: ByteArray,
    val imageRecovery: ByteArray,
    val releaseImageCallbacks: ByteArray,
    val cancelLoading: ByteArray,
) {
    companion object {
        fun compile(runtime: JavaScriptRuntime): SourceDispatchBytecodes =
            SourceDispatchBytecodes(
                call = runtime.compile("await globalThis.__veneraDispatchCall()", "<dispatch-call>"),
                read = runtime.compile("globalThis.__veneraDispatchRead()", "<dispatch-read>"),
                functionExists =
                    runtime.compile(
                        "globalThis.__veneraDispatchFunctionExists()",
                        "<dispatch-function-exists>",
                    ),
                category = runtime.compile("await globalThis.__veneraDispatchCategory()", "<dispatch-category>"),
                imageConfig =
                    runtime.compile(
                        "await globalThis.__veneraDispatchImageConfig()",
                        "<dispatch-image-config>",
                    ),
                imageResponse =
                    runtime.compile(
                        "await globalThis.__veneraDispatchImageResponse()",
                        "<dispatch-image-response>",
                    ),
                imageRecovery =
                    runtime.compile(
                        "await globalThis.__veneraDispatchImageRecovery()",
                        "<dispatch-image-recovery>",
                    ),
                releaseImageCallbacks =
                    runtime.compile(
                        "globalThis.__veneraDispatchReleaseImageCallbacks()",
                        "<dispatch-release-image-callbacks>",
                    ),
                cancelLoading =
                    runtime.compile(
                        "globalThis.__veneraDispatchCancelLoading()",
                        "<dispatch-cancel-loading>",
                    ),
            )
    }
}

private data class SourceMemberKey(
    val sourceKey: String,
    val path: List<Any>,
)

private data class CachedSourceRegistry(
    val sources: List<ComicSourceInfo>,
    val sourceFilesByKey: Map<String, List<String>>,
    val complete: Boolean,
)

private fun StoredComicSource.toMinimalSourceInfo(): ComicSourceInfo =
    ComicSourceInfo(
        key = key,
        name = name,
        version = version,
        fileName = fileName,
        enabled = enabled,
    )

private fun JsonArray?.strings(): List<String> =
    this?.mapNotNull { value -> (value as? JsonPrimitive)?.contentOrNull }.orEmpty()

/**
 * The local script name for a catalog `fileName` or URL: the last path segment without a `?query` or
 * `#fragment` (catalogs often append access tokens or cache busters). Empty when nothing remains.
 */
internal fun sourceScriptFileName(value: String): String =
    value
        .substringBefore('?')
        .substringBefore('#')
        .split('/', '\\')
        .lastOrNull(String::isNotBlank)
        ?.trim()
        .orEmpty()

/** `comic.loadEp` must resolve to `{images: [...]}`; a bare array is still tolerated for older scripts. */
internal fun parseLoadEpImages(value: JsonElement): List<String> {
    if (value is JsonArray) return value.strings()
    val root =
        value as? JsonObject
            ?: error(
                "Invalid data from comic.loadEp: expected an object with an 'images' array, got ${value.jsonTypeName()}",
            )
    val images =
        root["images"]
            ?: error("Invalid data from comic.loadEp: the returned object has no 'images' field")
    if (images !is JsonArray) {
        error("Invalid data from comic.loadEp: 'images' must be an array, got ${images.jsonTypeName()}")
    }
    return images.strings()
}

private fun JsonElement.jsonTypeName(): String =
    when {
        this is JsonNull -> "null"
        this is JsonObject -> "object"
        this is JsonArray -> "array"
        this is JsonPrimitive && isString -> "string"
        this is JsonPrimitive && booleanOrNull != null -> "boolean"
        else -> "number"
    }

private fun JsonArray.parseComics(sourceKey: String): List<Comic> =
    mapNotNull { value -> (value as? JsonObject)?.let { Comic.fromJson(it, sourceKey) } }

private fun JsonObject.stringMap(): Map<String, String> =
    mapNotNull { (key, value) -> (value as? JsonPrimitive)?.contentOrNull?.let { key to it } }.toMap()

private fun JsonElement?.primitiveContent(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.takeUnless { it == "null" }

private fun JsonElement?.primitiveInt(): Int? = primitiveContent()?.toIntOrNull()

private fun JsonElement?.primitiveBoolean(): Boolean? = primitiveContent()?.toBooleanStrictOrNull()

private fun JsonObject?.orEmpty(): JsonObject = this ?: JsonObject(emptyMap())

private class ComicSourceScriptException(
    message: String,
    scriptStack: String?,
    val httpStatusCode: Int? = null,
) : RuntimeException(message.withScriptLocation(scriptStack))

internal fun Throwable?.comicSourceHttpStatusCode(): Int? =
    (this as? ComicSourceScriptException)?.httpStatusCode

private fun String.withScriptLocation(scriptStack: String?): String {
    val location =
        scriptStack
            ?.lineSequence()
            ?.drop(1)
            ?.firstOrNull { line -> line.isNotBlank() }
            ?.trim()
            ?: return this
    return "$this\n$location"
}

private fun json(value: Any?): JsonElement = value.toJsonElement()

private fun String.matchesDomain(domain: String): Boolean {
    val normalizedHost = lowercase().trimEnd('.')
    val normalizedDomain =
        domain
            .lowercase()
            .trim()
            .trimStart('*')
            .trimStart('.')
            .trimEnd('.')
    return normalizedDomain.isNotEmpty() &&
        (normalizedHost == normalizedDomain || normalizedHost.endsWith(".$normalizedDomain"))
}

private fun String.sha256(): String =
    MessageDigest.getInstance("SHA-256").digest(encodeToByteArray()).joinToString("") { byte -> "%02x".format(byte) }
