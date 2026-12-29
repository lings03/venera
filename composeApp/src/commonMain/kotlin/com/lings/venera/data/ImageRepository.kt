package com.lings.venera.data

import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.model.ImageLoadingConfig
import com.lings.venera.network.NetworkClient
import com.lings.venera.network.NetworkRequest
import com.lings.venera.platform.AppPaths
import com.lings.venera.settings.SettingsStore
import com.lings.venera.source.ComicSourceService
import com.lings.venera.source.ResolvedComicImage
import com.lings.venera.source.isVirtualComicImage
import com.lings.venera.source.resolveImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import kotlin.time.Clock

class ImageRepository(
    private val fileSystem: FileSystem,
    private val paths: AppPaths,
    private val cache: CacheEntryRepository,
    private val networkClient: NetworkClient,
    private val sourceService: ComicSourceService,
    private val settingsStore: SettingsStore,
    private val customImageProcessor: CustomImageProcessor,
) {
    private val requestMutexes = Array(IMAGE_REQUEST_MUTEX_COUNT) { Mutex() }
    private val requestSemaphore = Semaphore(MAX_CONCURRENT_IMAGE_REQUESTS)
    private val prefetchSemaphore = Semaphore(MAX_CONCURRENT_PREFETCH_REQUESTS)
    private val visibleReaderRequests = MutableStateFlow(0)
    private val cacheMaintenanceGate = CacheMaintenanceBatchGate()

    suspend fun loadThumbnail(
        sourceKey: String,
        imageKey: String,
        comicId: String? = null,
    ): AppResult<String> {
        val origin =
            when (val resolved = sourceService.resolveImageRequest(sourceKey, imageKey)) {
                is AppResult.Success -> resolved.value
                is AppResult.Failure -> return resolved
            }
        val sourceVersion =
            origin.sourceVersion ?: sourceService.sources.value
                .firstOrNull { it.key == origin.sourceKey }
                ?.version
                .orEmpty()
        // The same image key may be resolved to different URLs by onThumbnailLoad.
        // For a collection the callback and cache must agree on the original book.
        val thumbnailComicId = if (isVirtualComicImage(sourceKey, imageKey)) origin.comicId else comicId
        val result =
            load(
                sourceKey = origin.sourceKey,
                imageKey = origin.imageKey,
                type = "thumbnail",
                cacheKeyFactory = { value ->
                    thumbnailCacheKey(origin.sourceKey, sourceVersion, value, thumbnailComicId)
                },
            ) {
                sourceService.thumbnailLoadingConfig(origin.sourceKey, origin.imageKey, thumbnailComicId).valueOrThrow()
            }
        return validateImageResult(sourceKey, imageKey, null, null, origin, result)
    }

    suspend fun loadReaderImage(
        sourceKey: String,
        imageKey: String,
        comicId: String,
        chapterId: String,
        page: Int,
    ): AppResult<String> =
        withVisibleReaderRequest {
            loadReaderImage(
                sourceKey = sourceKey,
                imageKey = imageKey,
                comicId = comicId,
                chapterId = chapterId,
                page = page,
                priority = ImageRequestPriority.UserVisible,
            )
        }

    suspend fun prefetchReaderImage(
        sourceKey: String,
        imageKey: String,
        comicId: String,
        chapterId: String,
        page: Int,
    ): AppResult<String> =
        loadReaderImage(
            sourceKey = sourceKey,
            imageKey = imageKey,
            comicId = comicId,
            chapterId = chapterId,
            page = page,
            priority = ImageRequestPriority.Prefetch,
        )

    suspend fun loadDownloadImage(
        sourceKey: String,
        imageKey: String,
        comicId: String,
        chapterId: String,
        page: Int,
    ): AppResult<String> =
        loadReaderImage(
            sourceKey = sourceKey,
            imageKey = imageKey,
            comicId = comicId,
            chapterId = chapterId,
            page = page,
            priority = ImageRequestPriority.Unrestricted,
        )

    /** Fetches a reader image from the network even when it is cached, for availability checks. */
    suspend fun probeReaderImage(
        sourceKey: String,
        imageKey: String,
        comicId: String,
        chapterId: String,
        page: Int,
    ): AppResult<String> =
        loadReaderImage(
            sourceKey = sourceKey,
            imageKey = imageKey,
            comicId = comicId,
            chapterId = chapterId,
            page = page,
            priority = ImageRequestPriority.Unrestricted,
            bypassCache = true,
        )

    private suspend fun loadReaderImage(
        sourceKey: String,
        imageKey: String,
        comicId: String,
        chapterId: String,
        page: Int,
        priority: ImageRequestPriority,
        bypassCache: Boolean = false,
    ): AppResult<String> {
        val origin =
            when (val resolved = sourceService.resolveImageRequest(sourceKey, imageKey, comicId, chapterId)) {
                is AppResult.Success -> resolved.value
                is AppResult.Failure -> return resolved
            }
        val originalComicId = origin.comicId ?: comicId
        val originalChapterId = origin.chapterId ?: chapterId
        val settings = settingsStore.settings.value
        val customScript = settings.customImageProcessing.takeIf { settings.enableCustomImageProcessing }
        val customVariant = customScript?.encodeUtf8()?.sha256()?.hex() ?: "disabled"
        val sourceVersion =
            origin.sourceVersion ?: sourceService.sources.value
                .firstOrNull { it.key == origin.sourceKey }
                ?.version
                .orEmpty()
        val result =
            load(
                sourceKey = origin.sourceKey,
                imageKey = origin.imageKey,
                type = "reader",
                cacheKeyFactory = { value ->
                    imageCacheKey(
                        "reader",
                        origin.sourceKey,
                        sourceVersion,
                        value,
                        originalComicId,
                        originalChapterId,
                        page.toString(),
                        customVariant,
                    )
                },
                transform = { bytes ->
                    if (customScript == null) {
                        bytes
                    } else {
                        withContext(Dispatchers.Default) {
                            customImageProcessor.process(
                                image = bytes,
                                script = customScript,
                                comicId = originalComicId,
                                chapterId = originalChapterId,
                                page = page,
                                sourceKey = origin.sourceKey,
                            )
                        }
                    }
                },
                priority = priority,
                verifyCachedImage = priority == ImageRequestPriority.Unrestricted,
                bypassCache = bypassCache,
            ) {
                sourceService
                    .imageLoadingConfig(
                        origin.sourceKey,
                        origin.imageKey,
                        originalComicId,
                        originalChapterId,
                    ).valueOrThrow()
            }
        return validateImageResult(sourceKey, imageKey, comicId, chapterId, origin, result)
    }

    private fun validateImageResult(
        sourceKey: String,
        imageKey: String,
        comicId: String?,
        chapterId: String?,
        origin: ResolvedComicImage,
        result: AppResult<String>,
    ): AppResult<String> {
        if (result !is AppResult.Success || !isVirtualComicImage(sourceKey, imageKey)) return result
        return when (val current = sourceService.resolveImageRequest(sourceKey, imageKey, comicId, chapterId)) {
            is AppResult.Failure -> {
                current
            }

            is AppResult.Success -> {
                if (current.value ==
                    origin
                ) {
                    result
                } else {
                    AppResult.Failure("Collection image changed while loading")
                }
            }
        }
    }

    private suspend fun load(
        sourceKey: String,
        imageKey: String,
        type: String,
        cacheKeyFactory: (String) -> String,
        transform: suspend (ByteArray) -> ByteArray = { it },
        priority: ImageRequestPriority = ImageRequestPriority.Unrestricted,
        verifyCachedImage: Boolean = false,
        bypassCache: Boolean = false,
        configLoader: suspend () -> ImageLoadingConfig,
    ): AppResult<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                imageKey.localPathOrNull()?.takeIf(fileSystem::exists)?.let(Path::toString)?.let {
                    return@runCatching it
                }
                val requestCacheKey = cacheKeyFactory(imageKey)
                if (!bypassCache) cachedPath(requestCacheKey, verifyCachedImage)?.let { return@runCatching it }
                val (resolvedPath, storedBytes) =
                    withRequestPermit(priority) {
                        val config = configLoader()
                        val cacheKey =
                            config.cacheKey?.takeUnless { it == imageKey }?.let(cacheKeyFactory) ?: requestCacheKey
                        val callbackIds = mutableSetOf<String>()

                        fun trackCallbacks(value: ImageLoadingConfig) {
                            value.responseCallbackId?.let(callbackIds::add)
                            value.loadFailedCallbackId?.let(callbackIds::add)
                        }
                        trackCallbacks(config)
                        try {
                            requestMutex(cacheKey).withLock {
                                val cached = if (bypassCache) null else cachedPath(cacheKey, verifyCachedImage)
                                if (cached != null) return@withLock cached to null

                                val loaded =
                                    downloadImage(
                                        sourceKey = sourceKey,
                                        initialConfig = config,
                                        transform = transform,
                                        onConfigChanged = { recovered ->
                                            trackCallbacks(recovered)
                                        },
                                    )
                                val image = loaded.bytes
                                val hash = cacheKey.encodeUtf8().sha256().hex()
                                val directory = paths.cacheDirectory / "images" / hash.take(2)
                                val extension = image.imageExtension(loaded.config.url, loaded.responseHeaders)
                                val target = directory / "$hash.$extension"
                                val temporary = directory / "$hash.part"
                                val storedAt = Clock.System.now().toEpochMilliseconds()
                                withCacheFilesLocked {
                                    fileSystem.createDirectories(directory)
                                    try {
                                        fileSystem.write(temporary) { write(image) }
                                        if (fileSystem.exists(target)) fileSystem.delete(target)
                                        fileSystem.atomicMove(temporary, target)
                                        cache.put(
                                            CacheEntry(
                                                key = cacheKey,
                                                directory = directory.toString(),
                                                fileName = target.name,
                                                expiresAt = storedAt + CACHE_TTL_MILLIS,
                                                type = type,
                                                sizeBytes = image.size.toLong(),
                                                lastAccessAt = storedAt,
                                            ),
                                        )
                                    } finally {
                                        if (fileSystem.exists(temporary)) fileSystem.delete(temporary)
                                    }
                                }
                                target.toString() to image.size.toLong()
                            }
                        } finally {
                            withContext(NonCancellable) {
                                sourceService.releaseImageCallbacks(sourceKey, callbackIds)
                            }
                        }
                    }
                if (storedBytes != null) maintainCacheAfterWrite(storedBytes, resolvedPath.toPath())
                resolvedPath
            }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { throwable ->
                    if (throwable is CancellationException) throw throwable
                    AppLogger.warning("Image", "Failed to load $type image from $sourceKey", throwable)
                    AppResult.Failure(throwable.message ?: "Failed to load image", throwable)
                },
            )
        }

    private suspend fun downloadImage(
        sourceKey: String,
        initialConfig: ImageLoadingConfig,
        transform: suspend (ByteArray) -> ByteArray,
        onConfigChanged: (ImageLoadingConfig) -> Unit,
    ): LoadedImage {
        var config = initialConfig
        var retriesRemaining = MAX_IMAGE_RETRIES
        while (true) {
            try {
                val response =
                    networkClient.request(
                        NetworkRequest(
                            url = config.url.normalizedNetworkUrl(),
                            method = config.method,
                            headers = config.headers,
                            body = config.bodyBytes,
                            textBody = config.body,
                            timeoutMillis = config.timeoutMillis,
                            // A source's own timeout wins, so slow sources that ask for more time keep working.
                            responseHeaderTimeoutMillis =
                                IMAGE_RESPONSE_HEADER_TIMEOUT_MILLIS.takeIf { config.timeoutMillis == null },
                        ),
                    )
                require(response.status in 200..299) { "Image request failed with HTTP ${response.status}" }
                require(response.body.isNotEmpty()) { "Image response is empty" }
                var image =
                    config.responseCallbackId?.let { callbackId ->
                        sourceService.processImageResponse(sourceKey, callbackId, response.body).valueOrThrow()
                    } ?: response.body
                require(image.isNotEmpty()) { "Image onResponse callback returned empty data" }
                config.modifyImageScript?.takeIf(String::isNotBlank)?.let { script ->
                    image =
                        withContext(Dispatchers.Default) {
                            customImageProcessor.processSourceImage(image, script)
                        }
                }
                image = transform(image)
                require(image.isNotEmpty()) { "Processed image is empty" }
                requireImageBytes(image)
                return LoadedImage(image, config, response.headers)
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                val callbackId = config.loadFailedCallbackId
                if (callbackId == null || retriesRemaining == 0) throw throwable
                val recovered =
                    sourceService
                        .recoverImageLoadingConfig(sourceKey, callbackId, config.url)
                        .valueOrThrow() ?: throw throwable
                config = recovered
                onConfigChanged(config)
                retriesRemaining--
            }
        }
    }

    private fun requestMutex(key: String): Mutex =
        requestMutexes[(key.hashCode() and Int.MAX_VALUE) % requestMutexes.size]

    private suspend fun <T> withVisibleReaderRequest(block: suspend () -> T): T {
        visibleReaderRequests.update { count -> count + 1 }
        return try {
            block()
        } finally {
            visibleReaderRequests.update { count -> (count - 1).coerceAtLeast(0) }
        }
    }

    private suspend fun <T> withRequestPermit(
        priority: ImageRequestPriority,
        block: suspend () -> T,
    ): T =
        when (priority) {
            ImageRequestPriority.Unrestricted -> block()
            ImageRequestPriority.UserVisible -> requestSemaphore.withPermit { block() }
            ImageRequestPriority.Prefetch -> withPrefetchPermit(block)
        }

    private suspend fun <T> withPrefetchPermit(block: suspend () -> T): T {
        prefetchSemaphore.acquire()
        try {
            while (true) {
                visibleReaderRequests.first { count -> count == 0 }
                requestSemaphore.acquire()
                try {
                    currentCoroutineContext().ensureActive()
                    if (visibleReaderRequests.value == 0) return block()
                } finally {
                    requestSemaphore.release()
                }
            }
        } finally {
            prefetchSemaphore.release()
        }
    }

    private suspend fun maintainCacheAfterWrite(
        storedBytes: Long,
        protectedPath: Path,
    ) {
        if (!cacheMaintenanceGate.recordWrite(storedBytes)) return
        try {
            trimCacheAfterWrite(
                fileSystem = fileSystem,
                directory = paths.cacheDirectory,
                maxSizeMegabytes = settingsStore.settings.value.cacheSize,
                entries = cache,
                protectedPath = protectedPath,
            )
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            AppLogger.warning("Cache", "Deferred image cache maintenance failed", throwable)
        }
    }

    /**
     * [verifyImage] re-checks the file header. Downloads use it so an error page cached before
     * validation existed is fetched again instead of being copied into the library.
     */
    private suspend fun cachedPath(
        cacheKey: String,
        verifyImage: Boolean = false,
    ): String? {
        val now = Clock.System.now().toEpochMilliseconds()
        return withCacheFilesLocked {
            cache.get(cacheKey)?.let { entry ->
                val path = entry.directory.toPath() / entry.fileName
                val usable =
                    entry.expiresAt > now && fileSystem.exists(path) &&
                        (
                            !verifyImage ||
                                runCatching { fileSystem.checkImageFile(path) }.getOrNull() is ImageBytesCheck.Accepted
                        )
                if (usable) {
                    if (shouldTouchCacheEntry(entry.lastAccessAt, now)) cache.touch(cacheKey, now)
                    path.toString()
                } else {
                    runCatching { fileSystem.delete(path) }.onFailure { throwable ->
                        AppLogger.warning("Cache", "Could not delete invalid cache file", throwable)
                    }
                    cache.remove(cacheKey)
                    null
                }
            }
        }
    }
}

private enum class ImageRequestPriority {
    Unrestricted,
    UserVisible,
    Prefetch,
}

internal class CacheMaintenanceBatchGate(
    private val writeBatchSize: Int = CACHE_MAINTENANCE_WRITE_BATCH_SIZE,
    private val byteBatchSize: Long = CACHE_MAINTENANCE_BYTE_BATCH_SIZE,
) {
    private val mutex = Mutex()
    private var pendingWrites = 0
    private var pendingBytes = 0L

    suspend fun recordWrite(storedBytes: Long): Boolean =
        mutex.withLock {
            pendingWrites++
            pendingBytes += storedBytes.coerceAtLeast(0L)
            val shouldRun =
                pendingWrites >= writeBatchSize.coerceAtLeast(1) ||
                    pendingBytes >= byteBatchSize.coerceAtLeast(1L)
            if (shouldRun) {
                pendingWrites = 0
                pendingBytes = 0L
            }
            shouldRun
        }
}

private class LoadedImage(
    val bytes: ByteArray,
    val config: ImageLoadingConfig,
    val responseHeaders: Map<String, String>,
)

private fun <T> AppResult<T>.valueOrThrow(): T =
    when (this) {
        is AppResult.Success -> value
        is AppResult.Failure -> throw throwable ?: IllegalStateException(message)
    }

internal fun String.localPathOrNull(): Path? {
    if (startsWith("//")) return null
    val colon = indexOf(':')
    val windowsDrive = colon == 1 && first().isLetter() && getOrNull(2) in listOf('/', '\\')
    if (colon >= 0 && !windowsDrive) return null
    return runCatching { toPath() }.getOrNull()
}

private fun String.normalizedNetworkUrl(): String = if (startsWith("//")) "https:$this" else this

internal fun thumbnailCacheKey(
    sourceKey: String,
    sourceVersion: String,
    imageKey: String,
    comicId: String?,
): String =
    if (comicId == null) {
        imageCacheKey("thumbnail", sourceKey, sourceVersion, imageKey)
    } else {
        imageCacheKey("thumbnail", sourceKey, sourceVersion, imageKey, comicId)
    }

private fun imageCacheKey(
    type: String,
    vararg parts: String,
): String {
    val identity = parts.joinToString(separator = "") { part -> "${part.length}:$part" }
    return "$type:${identity.encodeUtf8().sha256().hex()}"
}

private fun ByteArray.imageExtension(
    url: String,
    headers: Map<String, String>,
): String {
    detectImageFormat(this)?.extension?.let { return it }
    val contentType =
        headers.entries
            .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
            ?.value
            .orEmpty()
    return when {
        "avif" in contentType -> {
            "avif"
        }

        "bmp" in contentType -> {
            "bmp"
        }

        "png" in contentType -> {
            "png"
        }

        "gif" in contentType -> {
            "gif"
        }

        "webp" in contentType -> {
            "webp"
        }

        else -> {
            url
                .substringBefore('?')
                .substringAfterLast('.', "jpg")
                .lowercase()
                .takeIf { it in IMAGE_EXTENSIONS }
                ?: "jpg"
        }
    }
}

internal fun shouldTouchCacheEntry(
    lastAccessAt: Long,
    now: Long,
    intervalMillis: Long = CACHE_ACCESS_TOUCH_INTERVAL_MILLIS,
): Boolean = lastAccessAt > now || now - lastAccessAt >= intervalMillis.coerceAtLeast(0L)

private const val CACHE_TTL_MILLIS = 30L * 24L * 60L * 60L * 1_000L
private const val CACHE_ACCESS_TOUCH_INTERVAL_MILLIS = 5L * 60L * 1_000L
private const val IMAGE_REQUEST_MUTEX_COUNT = 64
private const val MAX_CONCURRENT_IMAGE_REQUESTS = 3
private const val MAX_CONCURRENT_PREFETCH_REQUESTS = 2
private const val CACHE_MAINTENANCE_WRITE_BATCH_SIZE = 4
private const val CACHE_MAINTENANCE_BYTE_BATCH_SIZE = 8L * 1_024L * 1_024L
private const val MAX_IMAGE_RETRIES = 5
private const val IMAGE_RESPONSE_HEADER_TIMEOUT_MILLIS = 30_000L
private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "avif", "bmp")
