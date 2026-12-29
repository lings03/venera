package com.lings.venera.data

import com.lings.venera.core.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import kotlin.time.Clock

private val cacheFilesMutex = Mutex()
private val cacheScanMutex = Mutex()

internal suspend fun <T> withCacheFilesLocked(block: () -> T): T = cacheFilesMutex.withLock { block() }

/**
 * A normal image write already recorded its size. Walk only the oldest rows needed to get
 * back under the limit. Startup and explicit limit changes still reconcile the whole tree
 * with [trimCache], including orphan files and legacy records.
 */
internal suspend fun trimCacheAfterWrite(
    fileSystem: FileSystem,
    directory: Path,
    maxSizeMegabytes: Int,
    entries: CacheEntryRepository,
    protectedPath: Path,
) {
    val limit = cacheLimitBytes(maxSizeMegabytes)
    // Most batches are below the limit. Do not hold up a visible cache hit for a SUM query.
    if (entries.totalSize() <= limit) return
    withCacheFilesLocked {
        var overage = entries.totalSize() - limit
        if (overage <= 0) return@withCacheFilesLocked
        val imageDirectory = (directory / "images").normalized()
        val protected = protectedPath.normalized()
        var skipped = 0L
        while (overage > 0) {
            val candidates = entries.evictionCandidates(EVICTION_BATCH_SIZE, skipped)
            val removed = mutableListOf<String>()
            for (entry in candidates) {
                val path = entry.pathInside(imageDirectory)
                if (path != null && (path == protected || !deleteCacheFile(fileSystem, path))) {
                    // These rows survive the deletion below. Advance past them on the next batch.
                    skipped++
                    continue
                }
                removed += entry.key
                overage -= entry.sizeBytes
                if (overage <= 0) break
            }
            entries.removeAll(removed)
            if (candidates.size < EVICTION_BATCH_SIZE) break
        }
    }
}

private const val EVICTION_BATCH_SIZE = 32L

private fun cacheLimitBytes(maxSizeMegabytes: Int): Long = maxSizeMegabytes.coerceAtLeast(64).toLong() * 1_024L * 1_024L

suspend fun trimCache(
    fileSystem: FileSystem,
    directory: Path,
    maxSizeMegabytes: Int,
    entries: CacheEntryRepository? = null,
    protectedPaths: Set<Path> = emptySet(),
) = withContext(Dispatchers.IO) {
    cacheScanMutex.withLock {
        try {
            val images = (directory / "images").normalized()
            // Directory walks can take seconds on a large library. Let loads and writes continue
            // during the walk, then reconcile against the latest records under the file lock.
            val snapshot = if (entries != null) scanCacheFiles(fileSystem, images) else null
            ensureActive()
            withCacheFilesLocked {
                trimCacheLocked(
                    fileSystem,
                    images,
                    maxSizeMegabytes,
                    entries,
                    protectedPaths,
                    snapshot ?: scanCacheFiles(fileSystem, images),
                )
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            AppLogger.warning("Cache", "Cache size maintenance failed", throwable)
        }
    }
}

suspend fun clearImageCache(
    fileSystem: FileSystem,
    directory: Path,
    entries: CacheEntryRepository,
) = withContext(Dispatchers.IO) {
    cacheFilesMutex.withLock {
        val imageDirectory = directory / "images"
        if (fileSystem.exists(imageDirectory)) fileSystem.deleteRecursively(imageDirectory)
        fileSystem.createDirectories(imageDirectory)
        entries.clear()
    }
}

private fun scanCacheFiles(fileSystem: FileSystem, directory: Path): MutableMap<Path, CacheFile> {
    val files = mutableMapOf<Path, CacheFile>()

    fun collect(current: Path) {
        fileSystem.list(current).forEach { path ->
            val metadata = fileSystem.metadataOrNull(path) ?: return@forEach
            if (metadata.isDirectory) {
                collect(path)
            } else {
                val normalized = path.normalized()
                files[normalized] = CacheFile(normalized, metadata.size ?: 0L, metadata.lastModifiedAtMillis ?: 0L)
            }
        }
    }
    if (fileSystem.exists(directory)) collect(directory)
    return files
}

private fun trimCacheLocked(
    fileSystem: FileSystem,
    imageDirectory: Path,
    maxSizeMegabytes: Int,
    entries: CacheEntryRepository?,
    protectedPaths: Set<Path>,
    files: MutableMap<Path, CacheFile>,
) {
    if (!fileSystem.exists(imageDirectory)) {
        entries?.clear()
        return
    }
    val protected = protectedPaths.mapTo(mutableSetOf()) { path -> path.normalized() }
    val now = Clock.System.now().toEpochMilliseconds()
    val removed = mutableListOf<String>()
    entries?.allOldestFirst()?.forEach { entry ->
        val path = entry.pathInside(imageDirectory)
        if (path == null) {
            removed += entry.key
            return@forEach
        }
        val scanned = files[path]
        // A download may have finished or replaced a file after its directory was listed.
        if (scanned == null || scanned.size != entry.sizeBytes) {
            val metadata = fileSystem.metadataOrNull(path)
            if (metadata == null || metadata.isDirectory) {
                removed += entry.key
                files.remove(path)
                return@forEach
            }
            files[path] = CacheFile(path, metadata.size ?: entry.sizeBytes, metadata.lastModifiedAtMillis ?: 0L)
        }
        files.getValue(path).entry = entry
    }

    val retained = mutableListOf<CacheFile>()
    var total = 0L
    for (file in files.values) {
        val entry = file.entry
        val stale = entries != null && (entry == null || entry.expiresAt <= now)
        if (stale && file.path !in protected && deleteCacheFile(fileSystem, file.path)) {
            if (entry != null) removed += entry.key
            continue
        }
        if (entry != null && file.size != entry.sizeBytes) entries?.put(entry.copy(sizeBytes = file.size))
        retained += file
        total += file.size
    }
    val limit = cacheLimitBytes(maxSizeMegabytes)
    if (total > limit) {
        retained.sortBy { it.entry?.lastAccessAt ?: it.lastModifiedAt }
        for (file in retained) {
            if (total <= limit) break
            if (file.path !in protected && deleteCacheFile(fileSystem, file.path)) {
                total -= file.size
                file.entry?.let { removed += it.key }
            }
        }
    }
    entries?.removeAll(removed)
}

private fun deleteCacheFile(
    fileSystem: FileSystem,
    path: Path,
): Boolean =
    !fileSystem.exists(path) ||
        runCatching {
            fileSystem.delete(path)
            true
        }.onFailure { throwable ->
            AppLogger.warning("Cache", "Could not delete cache file $path", throwable)
        }.getOrDefault(false)

private fun CacheEntry.pathInside(parent: Path): Path? =
    runCatching {
        val path = (directory.toPath() / fileName).normalized()
        path.takeIf { it != parent && ".." !in it.relativeTo(parent).segments }
    }.getOrNull()

private class CacheFile(
    val path: Path,
    val size: Long,
    val lastModifiedAt: Long,
    var entry: CacheEntry? = null,
)
