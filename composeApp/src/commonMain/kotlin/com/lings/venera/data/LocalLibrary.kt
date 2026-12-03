package com.lings.venera.data

import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.suspendAppResultOf
import com.lings.venera.model.LocalComic
import com.lings.venera.platform.AppPaths
import com.lings.venera.settings.replaceFileSafely
import com.lings.venera.settings.replaceRecoveredFileSafely
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

class LocalLibrary(
    private val fileSystem: FileSystem,
    private val paths: AppPaths,
) {
    @Volatile
    private var warnedInvalidPathFiles = emptySet<String>()

    @Volatile
    private var cachedRootDirectory: Path? = null

    val rootDirectory: Path
        get() {
            cachedRootDirectory?.let { return it }
            return resolveRootDirectory().also { resolved -> cachedRootDirectory = resolved }
        }

    private fun resolveRootDirectory(): Path {
        val configured = paths.dataDirectory / "local_path"
        readConfiguredRoot(configured)?.let { return it }
        val backup = paths.dataDirectory / "local_path.bak"
        val recovered = readConfiguredRoot(backup)
        if (recovered != null) {
            AppLogger.warning("LocalLibrary", "Recovered the local library path from its backup")
            val temporary = paths.dataDirectory / "local_path.recovery.tmp"
            runCatching {
                fileSystem.write(temporary) { writeUtf8(recovered.toString()) }
                replaceRecoveredFileSafely(fileSystem, temporary, configured)
            }.onFailure { throwable ->
                runCatching { if (fileSystem.exists(temporary)) fileSystem.delete(temporary) }
                AppLogger.warning("LocalLibrary", "Could not restore the primary local library path", throwable)
            }
            return recovered
        }
        return (paths.externalDirectory ?: paths.dataDirectory) / "local"
    }

    internal fun updateRootDirectory(root: Path) {
        cachedRootDirectory = root.normalized()
    }

    private fun readConfiguredRoot(file: Path): Path? =
        if (!fileSystem.exists(file)) {
            null
        } else {
            runCatching {
                val value =
                    fileSystem
                        .read(file) { readUtf8() }
                        .trim()
                        .toPath()
                        .normalized()
                require(value.isAbsolute) { "The configured local library path is not absolute" }
                require(fileSystem.exists(value) && fileSystem.metadata(value).isDirectory) {
                    "The configured local library path is unavailable"
                }
                value
            }.onFailure { throwable ->
                val path = file.toString()
                if (path !in warnedInvalidPathFiles) {
                    warnedInvalidPathFiles = warnedInvalidPathFiles + path
                    AppLogger.warning("LocalLibrary", "Ignored an invalid ${file.name}", throwable)
                }
            }.getOrNull()
        }

    fun comicDirectory(comic: LocalComic): Path {
        val stored = comic.directory.toPath()
        return if (stored.isAbsolute) stored else rootDirectory / stored
    }

    fun cover(comic: LocalComic): Path = comicDirectory(comic) / comic.cover

    fun storedDirectory(directory: Path): String {
        val relative = runCatching { directory.relativeTo(rootDirectory) }.getOrNull()
        return if (relative != null && relative.segments.none { segment -> segment == ".." }) {
            relative.toString()
        } else {
            directory.toString()
        }
    }

    fun pages(
        comic: LocalComic,
        chapterId: String? = null,
    ): List<Path> {
        val base = comicDirectory(comic)
        val directory = chapterId?.let { base / sanitizePathSegment(it) } ?: base
        if (!fileSystem.exists(directory)) return emptyList()
        return fileSystem
            .list(directory)
            .filter { path -> path.isComicPage(chapterId) }
            .sortedNaturally()
    }

    fun pageCount(
        comic: LocalComic,
        chapterId: String? = null,
    ): Int {
        val base = comicDirectory(comic)
        val directory = chapterId?.let { base / sanitizePathSegment(it) } ?: base
        if (!fileSystem.exists(directory)) return 0
        return fileSystem.list(directory).count { path -> path.isComicPage(chapterId) }
    }

    fun delete(comic: LocalComic) {
        val directory = safeComicDirectory(comic)
        if (fileSystem.exists(directory)) fileSystem.deleteRecursively(directory)
    }

    fun deleteChapters(
        comic: LocalComic,
        chapterIds: Collection<String>,
    ) {
        val comicDirectory = safeComicDirectory(comic)
        chapterIds.forEach { chapterId ->
            val chapterDirectory = comicDirectory / sanitizePathSegment(chapterId)
            if (fileSystem.exists(chapterDirectory)) fileSystem.deleteRecursively(chapterDirectory)
        }
    }

    private fun safeComicDirectory(comic: LocalComic): Path {
        require(comic.directory.isNotBlank()) { "The comic directory is blank" }
        val directory = comicDirectory(comic).normalized()
        require(directory.segments.isNotEmpty()) { "The comic directory cannot be a filesystem root" }
        val protectedDirectories =
            buildList {
                add(paths.dataDirectory.normalized())
                add(paths.cacheDirectory.normalized())
                paths.externalDirectory?.let { path -> add(path.normalized()) }
                add(rootDirectory.normalized())
            }
        require(
            directory !in protectedDirectories,
        ) { "The comic directory points to a protected application directory" }
        return directory
    }
}

data class LocalLibraryMoveResult(
    val moved: Int,
    val missing: Int,
)

suspend fun moveLocalLibrary(
    fileSystem: FileSystem,
    paths: AppPaths,
    localLibrary: LocalLibrary,
    localComics: LocalComicsRepository,
    history: HistoryRepository,
    favorites: FavoritesRepository,
    readLater: ReadLaterRepository,
    downloads: DownloadsRepository,
    newRoot: Path,
): AppResult<LocalLibraryMoveResult> =
    withContext(Dispatchers.Default) {
        suspendAppResultOf {
            val oldRoot = localLibrary.rootDirectory.normalized()
            val targetRoot = newRoot.normalized()
            if (oldRoot == targetRoot) return@suspendAppResultOf LocalLibraryMoveResult(0, 0)
            fileSystem.createDirectories(targetRoot)
            require(fileSystem.list(targetRoot).isEmpty()) { "The new library directory must be empty" }
            val comics = localComics.allNow()
            val sources = comics.associateWith(localLibrary::comicDirectory)
            require(sources.values.none { source -> source.normalized() == oldRoot }) {
                "A comic directory cannot be the local library root"
            }
            val favoriteItems = favorites.allItemsNow().groupBy { item -> item.comicId to item.sourceKey }
            val historyItems = comics.associateWith { comic -> history.get(comic.comicId, comic.sourceKey) }
            val readLaterItems = readLater.allNow().associateBy { item -> item.comicId to item.sourceKey }
            val downloadTasks = downloads.allNow().groupBy { task -> task.comicId to task.sourceKey }
            require(sources.values.none { source -> targetRoot.isInside(source) }) {
                "The new library directory cannot be inside a comic directory"
            }
            var missing = 0
            val moves = mutableListOf<LocalLibraryMove>()
            try {
                comics.forEachIndexed { index, comic ->
                    val source = sources.getValue(comic)
                    if (!fileSystem.exists(source)) {
                        missing++
                        return@forEachIndexed
                    }
                    if (!source.isInside(oldRoot)) {
                        // Absolute paths outside the configured root are externally linked comics.
                        return@forEachIndexed
                    }
                    require(moves.none { move -> move.source.normalized() == source.normalized() }) {
                        "Multiple comics point to the same managed directory"
                    }
                    val destination = uniqueDirectory(fileSystem, targetRoot, source.name)
                    val temporary = targetRoot / ".moving-$index-${comic.comicId.take(12)}"
                    if (fileSystem.exists(temporary)) fileSystem.deleteRecursively(temporary)
                    try {
                        copyDirectory(fileSystem, source, temporary)
                        fileSystem.atomicMove(temporary, destination)
                    } finally {
                        if (fileSystem.exists(temporary)) fileSystem.deleteRecursively(temporary)
                    }
                    moves += LocalLibraryMove(comic, source, destination)
                }
            } catch (throwable: Throwable) {
                moves.forEach { move ->
                    runCatching {
                        if (fileSystem.exists(move.destination)) fileSystem.deleteRecursively(move.destination)
                    }
                }
                throw throwable
            }
            val pathFile = paths.dataDirectory / "local_path"
            val originalPath = fileSystem.takeIf { it.exists(pathFile) }?.read(pathFile) { readUtf8() }
            var pathUpdated = false
            try {
                moves.forEach { move ->
                    val updated = move.comic.copy(directory = move.destination.toString())
                    localComics.put(updated)
                    val key = move.comic.comicId to move.comic.sourceKey
                    val cover = (move.destination / updated.cover).toString()
                    historyItems[move.comic]?.let { item -> history.put(item.copy(cover = cover)) }
                    favoriteItems[key].orEmpty().forEach { item -> favorites.add(item.copy(cover = cover)) }
                    readLaterItems[key]?.let { item -> readLater.put(item.copy(cover = cover)) }
                    downloadTasks[key].orEmpty().forEach { task ->
                        downloads.put(task.copy(directory = move.destination.toString()))
                    }
                }
                writeLocalLibraryPath(fileSystem, paths, targetRoot.toString())
                pathUpdated = true
                localLibrary.updateRootDirectory(targetRoot)
                moves.forEach { move ->
                    localComics.put(
                        move.comic.copy(directory = move.destination.relativeTo(targetRoot).toString()),
                    )
                }
            } catch (throwable: Throwable) {
                runCatching {
                    if (pathUpdated) {
                        restoreLocalLibraryPath(fileSystem, paths, originalPath)
                        localLibrary.updateRootDirectory(oldRoot)
                    }
                    moves.forEach { move ->
                        localComics.put(move.comic)
                        val key = move.comic.comicId to move.comic.sourceKey
                        historyItems[move.comic]?.let(history::put)
                        favoriteItems[key].orEmpty().forEach(favorites::add)
                        readLaterItems[key]?.let(readLater::put)
                        downloadTasks[key].orEmpty().forEach(downloads::put)
                    }
                }.onFailure { rollbackError -> throwable.addSuppressed(rollbackError) }
                moves.forEach { move ->
                    runCatching {
                        if (fileSystem.exists(move.destination)) fileSystem.deleteRecursively(move.destination)
                    }.onFailure { cleanupError -> throwable.addSuppressed(cleanupError) }
                }
                throw throwable
            }
            moves.forEach { move ->
                runCatching {
                    if (fileSystem.exists(move.source)) fileSystem.deleteRecursively(move.source)
                }.onFailure { throwable ->
                    AppLogger.warning(
                        "LocalLibrary",
                        "Could not remove the old comic directory ${move.source.name}",
                        throwable,
                    )
                }
            }
            LocalLibraryMoveResult(moves.size, missing)
        }
    }

private data class LocalLibraryMove(
    val comic: LocalComic,
    val source: Path,
    val destination: Path,
)

private fun writeLocalLibraryPath(
    fileSystem: FileSystem,
    paths: AppPaths,
    value: String,
) {
    val pathFile = paths.dataDirectory / "local_path"
    val temporary = paths.dataDirectory / "local_path.tmp"
    val backup = paths.dataDirectory / "local_path.bak"
    fileSystem.createDirectories(paths.dataDirectory)
    fileSystem.write(temporary) { writeUtf8(value) }
    replaceFileSafely(fileSystem, temporary, pathFile, backup)
    val backupTemporary = paths.dataDirectory / "local_path.bak.tmp"
    runCatching {
        fileSystem.write(backupTemporary) { writeUtf8(value) }
        if (fileSystem.exists(backup)) fileSystem.delete(backup)
        fileSystem.atomicMove(backupTemporary, backup)
    }.onFailure { throwable ->
        runCatching { if (fileSystem.exists(backupTemporary)) fileSystem.delete(backupTemporary) }
        AppLogger.warning("LocalLibrary", "Could not mirror the local library path backup", throwable)
    }
}

private fun restoreLocalLibraryPath(
    fileSystem: FileSystem,
    paths: AppPaths,
    original: String?,
) {
    val pathFile = paths.dataDirectory / "local_path"
    if (original == null) {
        if (fileSystem.exists(pathFile)) fileSystem.delete(pathFile)
        val backup = paths.dataDirectory / "local_path.bak"
        if (fileSystem.exists(backup)) fileSystem.delete(backup)
    } else {
        writeLocalLibraryPath(fileSystem, paths, original)
    }
}

private fun Path.isInside(parent: Path): Boolean {
    val relative = runCatching { normalized().relativeTo(parent.normalized()) }.getOrNull() ?: return false
    return relative.segments.none { segment -> segment == ".." }
}

private fun uniqueDirectory(
    fileSystem: FileSystem,
    root: Path,
    preferredName: String,
): Path {
    val name = sanitizePathSegment(preferredName)
    var target = root / name
    var suffix = 2
    while (fileSystem.exists(target)) {
        target = root / "$name ($suffix)"
        suffix++
    }
    return target
}

private fun copyDirectory(
    fileSystem: FileSystem,
    source: Path,
    target: Path,
) {
    fileSystem.createDirectories(target)
    fileSystem.list(source).forEach { item ->
        val metadata = fileSystem.metadata(item)
        require(metadata.symlinkTarget == null) { "Symbolic links are not supported in the local library" }
        val destination = target / item.name
        if (metadata.isDirectory) {
            copyDirectory(fileSystem, item, destination)
        } else {
            fileSystem.copy(item, destination)
        }
    }
}

internal fun sanitizePathSegment(value: String): String =
    value
        .replace(UNSAFE_PATH_SEGMENT, "_")
        .trim()
        .take(96)
        .ifBlank { "untitled" }

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "jpe", "png", "webp", "gif", "avif", "bmp")

private val UNSAFE_PATH_SEGMENT = Regex("""[\\/:*?"<>|\p{Cc}]""")
private val NATURAL_PART = Regex("\\d+|\\D+")

private fun Path.isComicPage(chapterId: String?): Boolean =
    name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS &&
        !name.startsWith('.') &&
        (chapterId != null || !name.startsWith("cover.", ignoreCase = true))

private data class NaturalPath(
    val path: Path,
    val parts: List<String>,
)

private fun List<Path>.sortedNaturally(): List<Path> =
    map { path -> NaturalPath(path, NATURAL_PART.findAll(path.name).map { match -> match.value }.toList()) }
        .sortedWith { left, right -> naturalCompare(left.parts, right.parts) }
        .map(NaturalPath::path)

private fun naturalCompare(
    leftParts: List<String>,
    rightParts: List<String>,
): Int {
    for (index in 0 until minOf(leftParts.size, rightParts.size)) {
        val a = leftParts[index]
        val b = rightParts[index]
        val result =
            if (a.all(Char::isDigit) && b.all(Char::isDigit)) {
                a.toLongOrNull()?.compareTo(b.toLongOrNull() ?: 0L) ?: a.compareTo(b)
            } else {
                a.compareTo(b, ignoreCase = true)
            }
        if (result != 0) return result
    }
    return leftParts.size.compareTo(rightParts.size)
}
