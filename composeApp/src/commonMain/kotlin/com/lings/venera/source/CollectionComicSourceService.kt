package com.lings.venera.source

import com.lings.venera.core.AppResult
import com.lings.venera.data.ComicCollectionRepository
import com.lings.venera.data.LocalComicsRepository
import com.lings.venera.data.LocalLibrary
import com.lings.venera.data.collectionLocalDetails
import com.lings.venera.data.collectionLocalImage
import com.lings.venera.data.collectionLocalPages
import com.lings.venera.data.collectionResult
import com.lings.venera.model.COLLECTION_SOURCE_KEY
import com.lings.venera.model.CollectionChapterOrigin
import com.lings.venera.model.CollectionMember
import com.lings.venera.model.CollectionMemberState
import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters
import com.lings.venera.model.ComicCollection
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.ImageLoadingConfig
import com.lings.venera.model.collectionChapterId
import com.lings.venera.model.collectionSnapshot
import com.lings.venera.model.isCollectionSource
import com.lings.venera.model.isValidCollectionMember
import com.lings.venera.settings.SettingsStore
import com.lings.venera.settings.chapterOrderFor
import com.lings.venera.settings.resolveChapterGroups
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okio.FileSystem

/** Native library adapter. The delegate remains the sole owner of the script runtime and auth. */
class CollectionComicSourceService(
    private val delegate: ComicSourceService,
    private val collections: ComicCollectionRepository,
    private val settingsStore: SettingsStore,
    private val localComics: LocalComicsRepository,
    private val localLibrary: LocalLibrary,
    private val fileSystem: FileSystem,
    scope: CoroutineScope,
) : ComicSourceService by delegate,
    ComicImageResolver {
    private val refreshMutexes = Array(16) { Mutex() }
    private val refreshSemaphore = Semaphore(4)
    private val observerScope = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))
    private val closeLock = Any()
    private var closed = false

    private val observedSources: StateFlow<List<ComicSourceInfo>> =
        combine(delegate.sources, settingsStore.settings) { sources, settings ->
            withCollectionSource(sources, settings.comicCollections.isNotEmpty())
        }.stateIn(
            observerScope,
            SharingStarted.Eagerly,
            withCollectionSource(
                delegate.sources.value,
                settingsStore.settings.value.comicCollections
                    .isNotEmpty(),
            ),
        )

    // Preserve the raw service's synchronous value contract after install/remove/settings commits;
    // the derived collector still provides normal reactive invalidation on the owned child scope.
    @OptIn(ExperimentalForInheritanceCoroutinesApi::class)
    override val sources: StateFlow<List<ComicSourceInfo>> =
        object : StateFlow<List<ComicSourceInfo>> by observedSources {
            override val value: List<ComicSourceInfo>
                get() =
                    withCollectionSource(
                        delegate.sources.value,
                        settingsStore.settings.value.comicCollections
                            .isNotEmpty(),
                    )

            override val replayCache: List<List<ComicSourceInfo>>
                get() = listOf(value)
        }

    override suspend fun loadDetails(
        sourceKey: String,
        comicId: String,
    ): AppResult<ComicDetails> {
        if (!isCollectionSource(sourceKey)) return delegate.loadDetails(sourceKey, comicId)
        return withContext(Dispatchers.IO) {
            collectionResult {
                refreshMutexes[(comicId.hashCode() and Int.MAX_VALUE) % refreshMutexes.size].withLock {
                    val start = collections.find(comicId) ?: error("Collection was deleted or is unavailable")
                    val states =
                        coroutineScope {
                            start.members
                                .map { member ->
                                    async { refreshSemaphore.withPermit { refreshMember(start.id, member) } }
                                }.awaitAll()
                                .associateBy { it.memberId }
                        }
                    // A removal/reorder during refresh must win over the earlier request snapshot.
                    val current = collections.find(comicId) ?: error("Collection was deleted or is unavailable")
                    buildDetails(
                        current,
                        current.members.map { member ->
                            states[member.id]
                                ?: CollectionMemberState(member.id, false, error = "Member has not been refreshed")
                        },
                    )
                }
            }
        }
    }

    private suspend fun refreshMember(
        collectionId: String,
        member: CollectionMember,
    ): CollectionMemberState =
        try {
            val key = member.reference.key
            val local = localComics.get(key.id, key.sourceKey)
            val enabled = delegate.sources.value.any { it.key == key.sourceKey && it.enabled }
            val result =
                when {
                    key.sourceKey == "local" && local != null -> AppResult.Success(local.collectionLocalDetails())
                    enabled -> delegate.loadDetails(key.sourceKey, key.id)
                    else -> AppResult.Failure("Original source is missing or disabled")
                }
            val error =
                when (result) {
                    is AppResult.Success -> {
                        collections
                            .mergeMemberSnapshot(
                                collectionId,
                                member.id,
                                key,
                                result.value.collectionSnapshot(),
                            ).valueOrThrow()
                        null
                    }

                    is AppResult.Failure -> {
                        if (result.throwable is CancellationException) throw result.throwable
                        // Seed unknown downloads without replacing a richer remote snapshot with a local subset.
                        if (member.snapshot == null && local != null) {
                            collections
                                .mergeMemberSnapshot(
                                    collectionId,
                                    member.id,
                                    key,
                                    local.collectionLocalDetails().collectionSnapshot(),
                                ).valueOrThrow()
                        }
                        result.message
                    }
                }
            val latest = collections.find(collectionId)?.members?.firstOrNull { it.id == member.id } ?: member
            val localAvailable =
                (latest.snapshot?.chapters.orEmpty() + latest.snapshot?.retainedChapters.orEmpty()).any { chapter ->
                    collectionLocalPages(
                        CollectionChapterOrigin(collectionId, member.id, latest.reference, chapter, false),
                        localComics,
                        localLibrary,
                    ).isNotEmpty()
                }
            val localOnly = key.sourceKey == "local"
            val availabilityError =
                if (localOnly &&
                    !localAvailable
                ) {
                    error ?: "Local chapter files are unavailable"
                } else {
                    error
                }
            CollectionMemberState(
                member.id,
                if (localOnly) localAvailable else error == null || localAvailable,
                localAvailable,
                availabilityError,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            CollectionMemberState(member.id, false, error = error.message.orEmpty())
        }

    private fun buildDetails(
        collection: ComicCollection,
        states: List<CollectionMemberState>,
    ): ComicDetails {
        val settings = settingsStore.settings.value
        val groups =
            collection.members.flatMap { member ->
                val snapshot = member.snapshot ?: return@flatMap emptyList()
                val retainedLocal =
                    snapshot.retainedChapters.filter { chapter ->
                        collectionLocalPages(
                            CollectionChapterOrigin(collection.id, member.id, member.reference, chapter, true),
                            localComics,
                            localLibrary,
                        ).isNotEmpty()
                    }
                val originalGroups =
                    (snapshot.chapters + retainedLocal).groupBy { it.groupIndex }.map { (_, chapters) ->
                        ComicChapters.ChapterGroup(
                            chapters.first().group.orEmpty(),
                            chapters.map { ComicChapter(it.id, it.title, it.group) },
                        )
                    }
                resolveChapterGroups(
                    originalGroups,
                    settings.chapterOrderFor(member.reference.key.id, member.reference.key.sourceKey),
                ).map { group ->
                    val title = listOf(member.displayName, group.title).filter { it.isNotBlank() }.joinToString(" · ")
                    ComicChapters.ChapterGroup(
                        title,
                        group.chapters.map { chapter ->
                            chapter.copy(id = collectionChapterId(member, chapter.id), group = title)
                        },
                    )
                }
            }
        return ComicDetails(
            comicId = collection.id,
            sourceKey = COLLECTION_SOURCE_KEY,
            title = collection.name,
            cover = collectionCoverReference(collection),
            subtitle = collection.members.size.toString(),
            chapters = ComicChapters(groups),
            updateTime = collection.members.mapNotNull { it.snapshot?.updateTime }.maxOrNull(),
            collectionMemberStates = states,
        )
    }

    override suspend fun loadPages(
        sourceKey: String,
        comicId: String,
        chapterId: String,
    ): AppResult<List<String>> {
        if (!isCollectionSource(sourceKey)) return delegate.loadPages(sourceKey, comicId, chapterId)
        return withContext(Dispatchers.IO) {
            collectionResult {
                val origin = collections.resolveChapter(comicId, chapterId).valueOrThrow()
                val local = collectionLocalPages(origin, localComics, localLibrary)
                if (local.isNotEmpty()) return@collectionResult local
                check(!origin.retained) { "This chapter was removed from the original source and is not downloaded" }
                check(
                    delegate.sources.value.any {
                        it.key == origin.key.sourceKey && it.enabled
                    },
                ) { "Original source is unavailable; this chapter is not downloaded" }
                val pages = delegate.loadPages(origin.key.sourceKey, origin.key.id, origin.chapterId).valueOrThrow()
                // Validate again after the suspend point: a removed member cannot leave behind a usable page cache.
                val current = collections.resolveChapter(comicId, chapterId).valueOrThrow()
                check(current.key == origin.key && current.memberId == origin.memberId && !current.retained) {
                    "Collection membership changed"
                }
                pages
            }
        }
    }

    override fun resolveImageRequest(
        sourceKey: String,
        imageKey: String,
        comicId: String?,
        chapterId: String?,
    ): AppResult<ResolvedComicImage> {
        if (!isVirtualComicImage(
                sourceKey,
                imageKey,
            )
        ) {
            return AppResult.Success(originalImage(sourceKey, imageKey, comicId, chapterId))
        }
        if (!isCollectionSource(sourceKey)) return AppResult.Failure("Invalid collection image source")
        return try {
            if (comicId != null && chapterId != null) {
                val origin = collections.resolveChapter(comicId, chapterId).valueOrThrow()
                require(!imageKey.startsWith("file:", ignoreCase = true)) { "Unverified local image URI" }
                val remote =
                    imageKey.startsWith("http://", true) || imageKey.startsWith("https://", true) ||
                        imageKey.startsWith("//")
                require(remote || imageKey.split('/', '\\').none { it == ".." }) { "Invalid image path" }
                val localCandidate =
                    !remote && (imageKey.startsWith('/') || Regex("^[A-Za-z]:[\\\\/]").containsMatchIn(imageKey))
                val local =
                    localCandidate && collectionLocalImage(origin, imageKey, localComics, localLibrary, fileSystem)
                require(!localCandidate || local) { "Downloaded image is no longer available in this original chapter" }
                require(!origin.retained || local) { "This chapter was removed and its image is not downloaded" }
                if (!local) {
                    require(
                        delegate.sources.value.any {
                            it.key == origin.key.sourceKey && it.enabled
                        },
                    ) { "Original source is unavailable" }
                    require(!imageKey.startsWith(COLLECTION_COVER_PREFIX)) { "Invalid collection page image" }
                }
                AppResult.Success(originalImage(origin.key.sourceKey, imageKey, origin.key.id, origin.chapterId))
            } else {
                val parts = imageKey.removePrefix(COLLECTION_COVER_PREFIX).split(':')
                require(
                    imageKey.startsWith(COLLECTION_COVER_PREFIX) && parts.size == 2,
                ) { "Invalid collection cover reference" }
                val collection = collections.find(parts[0]) ?: error("Collection was deleted or is unavailable")
                val member =
                    collection.members
                        .firstOrNull { it.id == parts[1] && it.id !in collection.retiredMemberIds }
                        ?.takeIf(::isValidCollectionMember) ?: error("This collection member was removed")
                val key = member.reference.key
                val local = localComics.get(key.id, key.sourceKey)?.let(localLibrary::cover)?.takeIf(fileSystem::exists)
                val originalImageKey = local?.toString() ?: member.reference.cover
                require(originalImageKey.isNotBlank() && !originalImageKey.startsWith(COLLECTION_COVER_PREFIX)) {
                    "Original cover is unavailable"
                }
                if (local == null) {
                    require(
                        !originalImageKey.startsWith("file:", true) &&
                            !(originalImageKey.startsWith('/') && !originalImageKey.startsWith("//")) &&
                            !Regex("^[A-Za-z]:[\\\\/]").containsMatchIn(originalImageKey) &&
                            originalImageKey.split('/', '\\').none { it == ".." },
                    ) { "Unverified local cover reference" }
                    require(
                        delegate.sources.value.any { it.key == key.sourceKey && it.enabled },
                    ) { "Original source is unavailable" }
                }
                AppResult.Success(originalImage(key.sourceKey, originalImageKey, key.id))
            }
        } catch (error: Exception) {
            AppResult.Failure(error.message.orEmpty(), error)
        }
    }

    // Direct virtual configuration calls have no safe callback ownership; callers must resolve first.
    override suspend fun imageLoadingConfig(
        sourceKey: String,
        imageKey: String,
        comicId: String,
        chapterId: String,
    ): AppResult<ImageLoadingConfig> =
        if (isCollectionSource(
                sourceKey,
            )
        ) {
            unsupported()
        } else {
            delegate.imageLoadingConfig(sourceKey, imageKey, comicId, chapterId)
        }

    override suspend fun thumbnailLoadingConfig(
        sourceKey: String,
        imageKey: String,
        comicId: String?,
    ): AppResult<ImageLoadingConfig> =
        if (isCollectionSource(sourceKey)) {
            unsupported()
        } else {
            delegate.thumbnailLoadingConfig(sourceKey, imageKey, comicId)
        }

    override suspend fun sourceCode(sourceKey: String): AppResult<String> =
        if (isCollectionSource(sourceKey)) unsupported() else delegate.sourceCode(sourceKey)

    override suspend fun saveSourceCode(
        sourceKey: String,
        code: String,
    ): AppResult<ComicSourceInfo> =
        if (isCollectionSource(sourceKey)) unsupported() else delegate.saveSourceCode(sourceKey, code)

    override suspend fun update(sourceKey: String): AppResult<ComicSourceInfo> =
        if (isCollectionSource(sourceKey)) unsupported() else delegate.update(sourceKey)

    override suspend fun remove(sourceKey: String): AppResult<Unit> =
        if (isCollectionSource(sourceKey)) unsupported() else delegate.remove(sourceKey)

    override suspend fun setEnabled(
        sourceKey: String,
        enabled: Boolean,
    ) {
        require(!isCollectionSource(sourceKey)) { "Built-in collections cannot be disabled" }
        delegate.setEnabled(sourceKey, enabled)
    }

    override suspend fun bindSource(
        sourceKey: String,
        candidate: SourceCatalogEntry,
    ): AppResult<Unit> = if (isCollectionSource(sourceKey)) unsupported() else delegate.bindSource(sourceKey, candidate)

    override suspend fun login(
        sourceKey: String,
        account: String,
        password: String,
    ): AppResult<Unit> =
        if (isCollectionSource(sourceKey)) unsupported() else delegate.login(sourceKey, account, password)

    override suspend fun logout(sourceKey: String): AppResult<Unit> =
        if (isCollectionSource(sourceKey)) unsupported() else delegate.logout(sourceKey)

    override fun isLoggedIn(sourceKey: String): Boolean =
        !isCollectionSource(sourceKey) && delegate.isLoggedIn(sourceKey)

    override suspend fun sourceSettings(sourceKey: String): AppResult<JsonObject> =
        if (isCollectionSource(sourceKey)) unsupported() else delegate.sourceSettings(sourceKey)

    override suspend fun updateSourceSetting(
        sourceKey: String,
        settingKey: String,
        value: JsonElement,
    ): AppResult<Unit> =
        if (isCollectionSource(sourceKey)) unsupported() else delegate.updateSourceSetting(sourceKey, settingKey, value)

    override suspend fun invokeSourceSettingCallback(
        sourceKey: String,
        settingKey: String,
    ): AppResult<Unit> =
        if (isCollectionSource(
                sourceKey,
            )
        ) {
            unsupported()
        } else {
            delegate.invokeSourceSettingCallback(sourceKey, settingKey)
        }

    override fun close() {
        synchronized(closeLock) {
            if (closed) return
            closed = true
        }
        observerScope.cancel()
        delegate.close()
    }

    private fun originalImage(
        sourceKey: String,
        imageKey: String,
        comicId: String? = null,
        chapterId: String? = null,
    ): ResolvedComicImage =
        ResolvedComicImage(
            sourceKey,
            imageKey,
            comicId,
            chapterId,
            delegate.sources.value
                .firstOrNull {
                    it.key ==
                        sourceKey
                }?.version
                .orEmpty(),
        )
}

private fun withCollectionSource(
    sources: List<ComicSourceInfo>,
    hasCollections: Boolean,
): List<ComicSourceInfo> =
    sources.filterNot { isCollectionSource(it.key) } +
        if (hasCollections) {
            listOf(
                ComicSourceInfo(
                    key = COLLECTION_SOURCE_KEY,
                    name = "Collections",
                    version = "1",
                    fileName = "",
                    isBuiltIn = true,
                ),
            )
        } else {
            emptyList()
        }

private fun unsupported(): AppResult.Failure =
    AppResult.Failure("Built-in collections do not support script source operations")

private fun <T> AppResult<T>.valueOrThrow(): T =
    when (this) {
        is AppResult.Success -> value
        is AppResult.Failure -> throw throwable ?: IllegalStateException(message)
    }
