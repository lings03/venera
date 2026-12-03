package com.lings.venera.data

import com.lings.venera.core.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import kotlin.time.Clock

private val cacheFilesMutex = Mutex()

internal suspend fun <T> withCacheFilesLocked(block: () -> T): T = cacheFilesMutex.withLock { block() }

suspend fun trimCache(
    fileSystem: FileSystem,
    directory: Path,
    maxSizeMegabytes: Int,
    entries: CacheEntryRepository? = null,
    protectedPaths: Set<Path> = emptySet(),
) = withContext(Dispatchers.IO) {
    cacheFilesMutex.withLock {
        try {
            trimCacheLocked(fileSystem, directory, maxSizeMegabytes, entries, protectedPaths)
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

private fun trimCacheLocked(
    fileSystem: FileSystem,
    directory: Path,
    maxSizeMegabytes: Int,
    entries: CacheEntryRepository?,
    protectedPaths: Set<Path>,
) {
    val imageDirectory = (directory / "images").normalized()
    if (!fileSystem.exists(imageDirectory)) {
        entries?.clear()
        return
    }
    val protected = protectedPaths.mapTo(mutableSetOf()) { path -> path.normalized() }
    val now = Clock.System.now().toEpochMilliseconds()
    val managed = linkedMapOf<Path, CacheEntry>()
    entries?.allOldestFirst()?.forEach { entry ->
        val path =
            runCatching { (entry.directory.toPath() / entry.fileName).normalized() }
                .getOrElse {
                    entries.remove(entry.key)
                    return@forEach
                }
        if (!path.isInside(imageDirectory)) {
            entries.remove(entry.key)
            return@forEach
        }
        if (!fileSystem.exists(path)) {
            entries.remove(entry.key)
            return@forEach
        }
        if (entry.expiresAt <= now && path !in protected) {
            if (deleteCacheFile(fileSystem, path)) {
                entries.remove(entry.key)
                return@forEach
            }
        }
        managed[path] = entry
    }

    val files = mutableListOf<CacheFile>()

    fun collect(current: Path) {
        fileSystem.list(current).forEach { path ->
            val metadata = fileSystem.metadata(path)
            if (metadata.isDirectory) {
                collect(path)
            } else {
                val normalized = path.normalized()
                val entry = managed[normalized]
                if (entries != null && entry == null && normalized !in protected) {
                    if (!deleteCacheFile(fileSystem, normalized)) {
                        files +=
                            CacheFile(
                                path = normalized,
                                size = metadata.size ?: 0L,
                                lastAccessAt = metadata.lastModifiedAtMillis ?: 0L,
                                entryKey = null,
                            )
                    }
                } else {
                    files +=
                        CacheFile(
                            path = normalized,
                            size = metadata.size ?: entry?.sizeBytes ?: 0L,
                            lastAccessAt = entry?.lastAccessAt ?: metadata.lastModifiedAtMillis ?: 0L,
                            entryKey = entry?.key,
                        )
                }
            }
        }
    }
    collect(imageDirectory)

    val limit = maxSizeMegabytes.coerceAtLeast(64).toLong() * 1_024L * 1_024L
    var total = files.sumOf(CacheFile::size)
    if (total <= limit) return
    files.sortedBy(CacheFile::lastAccessAt).forEach { file ->
        if (total <= limit || file.path in protected) return@forEach
        if (deleteCacheFile(fileSystem, file.path)) {
            total -= file.size
            file.entryKey?.let { key -> entries?.remove(key) }
        }
    }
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

private fun Path.isInside(parent: Path): Boolean {
    val relative = runCatching { normalized().relativeTo(parent.normalized()) }.getOrNull() ?: return false
    return relative.segments.none { segment -> segment == ".." }
}

private data class CacheFile(
    val path: Path,
    val size: Long,
    val lastAccessAt: Long,
    val entryKey: String?,
)
