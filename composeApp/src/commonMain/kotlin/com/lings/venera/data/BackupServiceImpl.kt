package com.lings.venera.data

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.runCleanup
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.ImageFavorite
import com.lings.venera.network.NetworkClient
import com.lings.venera.network.NetworkRequest
import com.lings.venera.platform.AppPaths
import com.lings.venera.platform.PickedFile
import com.lings.venera.settings.SettingsCodec
import com.lings.venera.settings.compatibleBoolean
import com.lings.venera.settings.hasStoredPin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URLEncoder
import java.util.Base64
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.time.Clock

fun createBackupService(
    fileSystem: FileSystem,
    paths: AppPaths,
    databasePath: Path,
    database: AppDatabase,
    networkClient: NetworkClient,
): BackupService =
    JvmBackupService(
        fileSystem = fileSystem,
        paths = paths,
        databasePath = databasePath,
        database = database,
        networkClient = networkClient,
    )

fun applyPendingRestore(
    fileSystem: FileSystem,
    paths: AppPaths,
    databasePath: Path,
): AppResult<Unit> {
    val pending = paths.dataDirectory / PENDING_DIRECTORY
    val legacyRestore = fileSystem.exists(pending / LEGACY_RESTORE_MARKER)
    if (!legacyRestore && !fileSystem.exists(pending / MANIFEST_FILE)) return AppResult.Success(Unit)
    val previous = paths.dataDirectory / PREVIOUS_DIRECTORY
    var targets = emptyList<RestoreTarget>()
    var restoreStarted = false
    var restoreFailure: Throwable? = null
    runCatching {
        validateStagedRestore(fileSystem, pending, legacyRestore)
        val incoming = if (legacyRestore) pending else pending / "data"
        val keepLock = keepLocalAppLock(fileSystem, paths.dataDirectory, incoming)
        targets =
            if (legacyRestore) {
                legacyRestoreTargets(paths)
            } else {
                restoreTargets(paths, databasePath, keepLock, fileSystem.exists(incoming / "appdata.json"))
            }
        if (fileSystem.exists(previous)) fileSystem.deleteRecursively(previous)
        fileSystem.createDirectories(previous)
        targets.forEach { target ->
            if (fileSystem.exists(target.destination)) {
                copyRecursively(fileSystem, target.destination, previous / target.archivePath)
            }
        }

        restoreStarted = true
        targets.forEach { target ->
            val source = pending / target.archivePath
            if (legacyRestore && !target.clearIfMissing && !fileSystem.exists(source)) {
                return@forEach
            }
            if (fileSystem.exists(target.destination)) fileSystem.deleteRecursively(target.destination)
            if (keepLock && target.destination.name == "appdata.json") {
                val root = fileSystem.read(source) { SettingsCodec.parseDocument(readUtf8()) }
                val settings = (root["settings"] as? JsonObject).orEmpty()
                val locked = JsonObject(settings + ("authorizationRequired" to JsonPrimitive(true)))
                val restored = JsonObject(root + ("settings" to locked))
                fileSystem.write(target.destination) { writeUtf8(restored.toString()) }
            } else if (fileSystem.exists(source)) {
                copyRecursively(fileSystem, source, target.destination)
            }
        }
        if (legacyRestore) {
            LegacyFiles.markBackupImportPending(fileSystem, paths)
        }
        fileSystem.deleteRecursively(pending)
        AppLogger.info("Backup", "Applied the staged backup")
    }.onFailure { throwable ->
        restoreFailure = throwable
        if (legacyRestore) {
            throwable.runCleanup { LegacyFiles.clearPendingBackupImport(fileSystem, paths) }
        }
        val message =
            if (restoreStarted) {
                "Failed to apply the staged backup; rolling back"
            } else {
                "Rejected the staged backup before modifying application data"
            }
        AppLogger.error("Backup", message, throwable)
        if (restoreStarted) {
            runCatching {
                targets.forEach { target ->
                    if (fileSystem.exists(target.destination)) fileSystem.deleteRecursively(target.destination)
                    val backup = previous / target.archivePath
                    if (fileSystem.exists(backup)) copyRecursively(fileSystem, backup, target.destination)
                }
            }.onFailure { rollbackError ->
                AppLogger.error("Backup", "Failed to roll back the backup restore", rollbackError)
            }
        }
        runCatching {
            val failed = paths.dataDirectory / FAILED_DIRECTORY
            if (fileSystem.exists(failed)) fileSystem.deleteRecursively(failed)
            if (fileSystem.exists(pending)) fileSystem.atomicMove(pending, failed)
        }.onFailure { quarantineError ->
            AppLogger.error("Backup", "Failed to isolate the invalid staged backup", quarantineError)
            runCatching {
                if (fileSystem.exists(pending)) fileSystem.deleteRecursively(pending)
            }.onFailure { deleteError ->
                AppLogger.error("Backup", "Failed to discard the invalid staged backup", deleteError)
            }
        }
    }
    return restoreFailure?.let { throwable ->
        AppResult.Failure(throwable.message ?: "Failed to apply the staged backup", throwable)
    } ?: AppResult.Success(Unit)
}

internal enum class DatabaseSnapshotMethod {
    VacuumInto,
    LockedCopy,
}

/**
 * Writes a consistent single-file copy of the live WAL database to [target].
 *
 * Copying `venera.db` after a checkpoint races with writes that land in between. `VACUUM INTO`
 * (SQLite 3.27+: sqlite-jdbc on desktop, Android 11+) reads one snapshot instead. Older SQLite
 * (Android 10 ships 3.22) empties the WAL with a TRUNCATE checkpoint and copies the main file
 * while holding the write lock; when a write slipped in first, the WAL is non-empty and it retries.
 */
internal fun exportDatabaseSnapshot(
    fileSystem: FileSystem,
    database: AppDatabase,
    databasePath: Path,
    target: Path,
    allowVacuumInto: Boolean = true,
): DatabaseSnapshotMethod {
    deleteDatabaseFiles(fileSystem, target)
    if (allowVacuumInto && database.supportsVacuumInto()) {
        val vacuumed =
            runCatching { database.vacuumInto(target.toString()) }.onFailure { throwable ->
                AppLogger.warning("Backup", "VACUUM INTO failed; falling back to a locked copy", throwable)
                deleteDatabaseFiles(fileSystem, target)
            }
        if (vacuumed.isSuccess) return DatabaseSnapshotMethod.VacuumInto
    }
    val wal = "$databasePath-wal".toPath()
    repeat(LOCKED_COPY_ATTEMPTS) { attempt ->
        runCatching { database.checkpointTruncate() }.onFailure { throwable ->
            AppLogger.warning("Backup", "Database checkpoint failed before export", throwable)
        }
        val copied =
            database.withWriteLock {
                val walIsEmpty = !fileSystem.exists(wal) || (fileSystem.metadata(wal).size ?: 0L) == 0L
                if (walIsEmpty) fileSystem.copy(databasePath, target)
                walIsEmpty
            }
        if (copied) return DatabaseSnapshotMethod.LockedCopy
        Thread.sleep(LOCKED_COPY_RETRY_MILLIS * (attempt + 1))
    }
    error("The database is busy. Try again.")
}

private fun deleteDatabaseFiles(
    fileSystem: FileSystem,
    path: Path,
) {
    listOf("", "-journal", "-wal", "-shm").forEach { suffix ->
        val file = "$path$suffix".toPath()
        runCatching { fileSystem.delete(file) }.onFailure { throwable ->
            AppLogger.warning("Backup", "Could not delete database snapshot file", throwable)
        }
    }
}

private const val LOCKED_COPY_ATTEMPTS = 5
private const val LOCKED_COPY_RETRY_MILLIS = 50L

private class JvmBackupService(
    private val fileSystem: FileSystem,
    private val paths: AppPaths,
    private val databasePath: Path,
    private val database: AppDatabase,
    private val networkClient: NetworkClient,
) : BackupService {
    override suspend fun exportBackup(): AppResult<ByteArray> =
        operation("export backup") {
            require(fileSystem.exists(databasePath)) { "The application database is missing" }
            fileSystem.createDirectories(paths.cacheDirectory)
            val snapshot = paths.cacheDirectory / ".backup-database-${UUID.randomUUID()}.db"
            try {
                exportDatabaseSnapshot(fileSystem, database, databasePath, snapshot)
                zipBackup(snapshot)
            } finally {
                deleteDatabaseFiles(fileSystem, snapshot)
            }
        }

    private fun zipBackup(databaseSnapshot: Path): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putText(
                MANIFEST_FILE,
                """{"format":1,"application":"Venera","createdAt":${Clock.System.now().toEpochMilliseconds()}}""",
            )
            DATA_FILES.forEach { name ->
                val source = paths.dataDirectory / name
                if (fileSystem.exists(source)) zip.putFile(fileSystem, source, "data/$name")
            }
            val sourceDirectory = paths.dataDirectory / SOURCE_DIRECTORY
            zip.putNextEntry(ZipEntry("data/$SOURCE_DIRECTORY/"))
            zip.closeEntry()
            if (fileSystem.exists(sourceDirectory)) {
                zip.putDirectory(fileSystem, sourceDirectory, "data/$SOURCE_DIRECTORY")
            }
            zip.putFile(fileSystem, databaseSnapshot, DATABASE_ARCHIVE_PATH)
        }
        return output.toByteArray()
    }

    override suspend fun stageRestore(file: PickedFile): AppResult<Unit> =
        operation("import backup") {
            fileSystem.read(file.path) { stageBackup(inputStream()) }
        }

    override suspend fun stageRestore(bytes: ByteArray): AppResult<Unit> =
        operation("import backup") {
            stageBackup(ByteArrayInputStream(bytes))
        }

    override suspend fun importPicaData(file: PickedFile): AppResult<PicaImportResult> =
        operation("import Pica data") {
            val temporary = paths.cacheDirectory / ".pica-import-${UUID.randomUUID()}"
            fileSystem.createDirectories(temporary)
            try {
                val extracted = mutableSetOf<String>()
                var totalBytes = 0L
                fileSystem.read(file.path) {
                    ZipInputStream(inputStream()).use { zip ->
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            val name = normalizeEntry(entry.name).substringAfterLast('/').lowercase()
                            if (!entry.isDirectory && name in PICA_DATABASE_FILES) {
                                require(extracted.add(name)) { "The Pica archive contains duplicate databases" }
                                val target = temporary / name
                                var copied = 0L
                                fileSystem.write(target) {
                                    val buffer = ByteArray(64 * 1024)
                                    while (true) {
                                        val count = zip.read(buffer)
                                        if (count < 0) break
                                        copied += count
                                        totalBytes += count
                                        require(copied <= MAX_PICA_DATABASE_BYTES) { "A Pica database is too large" }
                                        require(totalBytes <= MAX_PICA_TOTAL_BYTES) { "The Pica archive is too large" }
                                        write(buffer, 0, count)
                                    }
                                }
                            }
                            zip.closeEntry()
                        }
                    }
                }
                require(extracted.isNotEmpty()) { "The archive does not contain Pica data" }
                val data =
                    readPicaData(
                        (temporary / "local_favorite.db").takeIf(fileSystem::exists),
                        (temporary / "history.db").takeIf(fileSystem::exists),
                    )
                importPicaData(data)
            } finally {
                if (fileSystem.exists(temporary)) fileSystem.deleteRecursively(temporary)
            }
        }

    override suspend fun uploadToWebDav(config: WebDavBackupConfig): AppResult<Unit> =
        operation("upload WebDAV backup") {
            val bytes = exportBackup().getOrThrow()
            val headers = config.authorizationHeaders() + ("Content-Type" to "application/zip")
            ensureCollection(config, headers)
            val response =
                networkClient.request(
                    NetworkRequest(
                        url = config.backupUrl(),
                        method = "PUT",
                        headers = headers,
                        body = bytes,
                        timeoutMillis = WEB_DAV_TIMEOUT,
                        isWebDav = true,
                    ),
                )
            require(response.status in 200..299) { "WebDAV upload failed (HTTP ${response.status})" }
        }

    override suspend fun downloadFromWebDav(config: WebDavBackupConfig): AppResult<Unit> =
        operation("download WebDAV backup") {
            val response =
                networkClient.request(
                    NetworkRequest(
                        url = config.backupUrl(),
                        headers = config.authorizationHeaders(),
                        timeoutMillis = WEB_DAV_TIMEOUT,
                        isWebDav = true,
                    ),
                )
            require(response.status in 200..299) { "WebDAV download failed (HTTP ${response.status})" }
            stageBackup(ByteArrayInputStream(response.body))
        }

    private fun stageBackup(input: InputStream) {
        val temporary = paths.dataDirectory / ".restore-stage-${UUID.randomUUID()}"
        val archive = paths.cacheDirectory / ".restore-input-${UUID.randomUUID()}.zip"
        val pending = paths.dataDirectory / PENDING_DIRECTORY
        fileSystem.createDirectories(temporary)
        fileSystem.createDirectories(paths.cacheDirectory)
        var hasManifest = false
        var hasDatabase = false
        var hasLegacySettings = false
        var hasLegacyDatabase = false
        var entryCount = 0
        var totalBytes = 0L
        val entries = mutableSetOf<String>()
        try {
            var archiveBytes = 0L
            fileSystem.write(archive) {
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    archiveBytes += count
                    require(archiveBytes <= MAX_BACKUP_ARCHIVE_BYTES) { "The backup file is too large" }
                    write(buffer, 0, count)
                }
            }
            ZipFile(archive.toString()).use { zip ->
                val zipEntries = zip.entries()
                while (zipEntries.hasMoreElements()) {
                    val entry = zipEntries.nextElement()
                    entryCount++
                    require(entryCount <= MAX_BACKUP_ENTRIES) { "The backup contains too many files" }
                    require(entry.size < 0L || entry.size <= MAX_BACKUP_ENTRY_BYTES) { "A backup entry is too large" }
                    val name = normalizeEntry(entry.name)
                    require(entries.add(name)) { "The backup contains a duplicate entry: $name" }
                    require(isAllowedEntry(name) || isAllowedLegacyEntry(name)) {
                        "The backup contains an unsupported file: $name"
                    }
                    if (name == MANIFEST_FILE) hasManifest = true
                    if (name == DATABASE_ARCHIVE_PATH) hasDatabase = true
                    if (name == "appdata.json") hasLegacySettings = true
                    if (name in LEGACY_DATABASE_FILES) hasLegacyDatabase = true
                    val target =
                        name.split('/').filter(String::isNotEmpty).fold(temporary) { path, segment ->
                            path /
                                segment
                        }
                    if (entry.isDirectory) {
                        fileSystem.createDirectories(target)
                    } else {
                        fileSystem.createDirectories(target.parent!!)
                        var copied = 0L
                        val checksum = CRC32()
                        fileSystem.write(target) {
                            val buffer = ByteArray(64 * 1024)
                            zip.getInputStream(entry).use { entryInput ->
                                while (true) {
                                    val count = entryInput.read(buffer)
                                    if (count < 0) break
                                    copied += count
                                    totalBytes += count
                                    require(copied <= MAX_BACKUP_ENTRY_BYTES) { "A backup entry is too large" }
                                    require(totalBytes <= MAX_BACKUP_TOTAL_BYTES) { "The backup is too large" }
                                    checksum.update(buffer, 0, count)
                                    write(buffer, 0, count)
                                }
                            }
                        }
                        require(entry.size < 0L || copied == entry.size) { "A backup entry has an invalid size: $name" }
                        require(entry.crc < 0L || checksum.value == entry.crc) {
                            "A backup entry has an invalid checksum: $name"
                        }
                    }
                }
            }
            val composeBackup = hasManifest && hasDatabase
            val legacyBackup = hasLegacySettings && hasLegacyDatabase
            require(composeBackup || legacyBackup) { "The file is not a valid Venera backup" }
            if (legacyBackup && !composeBackup) {
                fileSystem.write(temporary / LEGACY_RESTORE_MARKER) { writeUtf8("legacy-flutter") }
            }
            validateStagedRestore(fileSystem, temporary, legacyBackup && !composeBackup)
            if (fileSystem.exists(pending)) fileSystem.deleteRecursively(pending)
            fileSystem.atomicMove(temporary, pending)
        } finally {
            if (fileSystem.exists(archive)) fileSystem.delete(archive)
            if (fileSystem.exists(temporary)) fileSystem.deleteRecursively(temporary)
        }
    }

    private fun importPicaData(data: PicaData): PicaImportResult {
        val sourceKeys = database.sources.all().map { source -> source.key }
        val existingFolders = database.favorites.allFoldersNow().associateBy { folder -> folder.name }
        val knownFolders = existingFolders.keys.toMutableSet()
        var nextFolderOrder = (existingFolders.values.maxOfOrNull { folder -> folder.displayOrder } ?: -1L) + 1L
        data.folders.forEach { folder ->
            val current = existingFolders[folder.name]
            val sourceKey = folder.sourceKey?.normalizePicaSourceKey()
            if (current?.sourceKey == null) {
                database.favorites.createFolder(
                    name = folder.name,
                    displayOrder = current?.displayOrder ?: nextFolderOrder++,
                    sourceKey = sourceKey,
                    sourceFolder = folder.sourceFolder,
                )
            }
            knownFolders += folder.name
        }
        val nextOrders =
            data.favorites
                .map(PicaFavoriteRow::folder)
                .distinct()
                .associateWith { folder ->
                    (database.favorites.allNow(folder).maxOfOrNull(FavoriteItem::displayOrder) ?: -1L) + 1L
                }.toMutableMap()
        data.favorites.forEach { item ->
            if (item.folder !in knownFolders) {
                database.favorites.createFolder(item.folder)
                knownFolders += item.folder
            }
            val sourceKey = picaSourceKey(item.type, history = false, installedKeys = sourceKeys)
            val order = nextOrders.getValue(item.folder)
            database.favorites.add(
                FavoriteItem(
                    folderName = item.folder,
                    comicId = item.comicId,
                    sourceKey = sourceKey,
                    title = item.title,
                    cover = item.cover,
                    author = item.author,
                    tags = item.tags,
                    createdAt = Clock.System.now().toEpochMilliseconds(),
                    displayOrder = order,
                ),
            )
            nextOrders[item.folder] = order + 1L
        }
        data.histories.forEach { item ->
            val sourceKey = picaSourceKey(item.type, history = true, installedKeys = sourceKeys)
            val chapter = item.chapter.coerceAtLeast(1)
            database.history.put(
                HistoryItem(
                    comicId = item.comicId,
                    sourceKey = sourceKey,
                    title = item.title,
                    subtitle = item.subtitle,
                    cover = item.cover,
                    updatedAt = item.time.normalizedPicaTime(),
                    chapterIndex = chapter - 1,
                    pageIndex = item.page.coerceAtLeast(1) - 1,
                    readChapterIds = emptySet(),
                    maxPage = item.maxPage,
                ),
            )
        }
        val importedImages = data.imageFavorites.mapNotNull { row -> row.toImportedPage(sourceKeys) }
        importedImages.groupBy { page -> page.comicId to page.sourceKey }.forEach { (key, imported) ->
            val existing = database.imageFavorites.get(key.first, key.second)
            val pages =
                (existing?.importedPages().orEmpty() + imported)
                    .distinctBy { page -> Triple(page.chapter, page.chapterId, page.page) }
            val first = imported.first()
            database.imageFavorites.put(
                (
                    existing
                        ?: ImageFavorite(
                            comicId = first.comicId,
                            sourceKey = first.sourceKey,
                            title = first.title,
                            createdAt = Clock.System.now().toEpochMilliseconds(),
                        )
                ).copy(
                    chapters = pages.toJson(),
                    maxPage =
                        pages.groupBy { page -> page.chapter to page.chapterId }.values.sumOf { values ->
                            values.maxOfOrNull(ImportedPicaPage::maxPage) ?: 1
                        },
                ),
            )
        }
        return PicaImportResult(
            favorites = data.favorites.size,
            histories = data.histories.size,
            imageFavorites = importedImages.size,
        )
    }

    private suspend fun ensureCollection(
        config: WebDavBackupConfig,
        headers: Map<String, String>,
    ) {
        var current = config.serverUrl.trimEnd('/')
        config.remoteDirectory
            .trim('/')
            .split('/')
            .filter(String::isNotBlank)
            .forEach { segment ->
                current += "/${segment.urlPathSegment()}"
                val response =
                    networkClient.request(
                        NetworkRequest(
                            url = current,
                            method = "MKCOL",
                            headers = headers,
                            timeoutMillis = WEB_DAV_TIMEOUT,
                            isWebDav = true,
                        ),
                    )
                require(response.status in 200..299 || response.status == 405) {
                    "Could not create the WebDAV directory (HTTP ${response.status})"
                }
            }
    }

    private suspend fun <T> operation(
        title: String,
        block: suspend () -> T,
    ): AppResult<T> =
        withContext(Dispatchers.IO) {
            runCatching { block() }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { throwable ->
                    AppLogger.error("Backup", "$title failed", throwable)
                    AppResult.Failure(throwable.message ?: "$title failed", throwable)
                },
            )
        }
}

private data class RestoreTarget(
    val archivePath: String,
    val destination: Path,
    val clearIfMissing: Boolean = false,
)

/**
 * A full locked backup can still restore its own PIN. Older or incomplete archives may carry
 * only a system-authentication preference. Never let those discard an existing local lock.
 */
private fun keepLocalAppLock(
    fileSystem: FileSystem,
    local: Path,
    incoming: Path,
): Boolean {
    fun requiresLock(path: Path): Boolean? {
        if (!fileSystem.exists(path)) return null
        val text = fileSystem.read(path) { readUtf8() }
        val root =
            try {
                SettingsCodec.parseDocument(text)
            } catch (_: IllegalArgumentException) {
                return null
            }
        val settings = root["settings"] as? JsonObject
        return (settings?.get("authorizationRequired") as? JsonPrimitive)?.compatibleBoolean() ?: false
    }

    val locked = requiresLock(local / "appdata.json") ?: requiresLock(local / "appdata.json.bak")
    if (locked != true) return false
    val auth = incoming / "auth.json"
    if (!fileSystem.exists(auth) || requiresLock(incoming / "appdata.json") != true) return true
    return !validateJsonObject(fileSystem, auth, "auth.json").hasStoredPin()
}

private fun restoreTargets(
    paths: AppPaths,
    databasePath: Path,
    keepLock: Boolean,
    hasSettings: Boolean,
): List<RestoreTarget> =
    buildList {
        // Authentication and automatic WebDAV sync are tied to appdata.
        // A database-only restore must not pair foreign flags with local credentials.
        if (hasSettings) {
            DATA_FILES.forEach { name ->
                if (name != "auth.json" || !keepLock) addSettingsFile("data/$name", paths.dataDirectory / name)
            }
        }
        add(RestoreTarget("data/$SOURCE_DIRECTORY", paths.dataDirectory / SOURCE_DIRECTORY))
        addDatabaseSidecars(databasePath)
        add(RestoreTarget(DATABASE_ARCHIVE_PATH, databasePath))
    }

private fun legacyRestoreTargets(paths: AppPaths): List<RestoreTarget> =
    buildList {
        addSettingsFile("appdata.json", paths.dataDirectory / "appdata.json")
        add(RestoreTarget(SOURCE_DIRECTORY, paths.dataDirectory / SOURCE_DIRECTORY))
        LEGACY_DATABASE_FILES.forEach { name -> add(RestoreTarget(name, paths.dataDirectory / name)) }
    }

/** Retire the preceding installation's recovery copy in the same transaction as its primary. */
private fun MutableList<RestoreTarget>.addSettingsFile(archivePath: String, destination: Path) {
    add(RestoreTarget(archivePath, destination))
    add(RestoreTarget("$archivePath.bak", "$destination.bak".toPath(), clearIfMissing = true))
}

private fun MutableList<RestoreTarget>.addDatabaseSidecars(databasePath: Path) {
    add(RestoreTarget("$DATABASE_ARCHIVE_PATH-wal", "$databasePath-wal".toPath()))
    add(RestoreTarget("$DATABASE_ARCHIVE_PATH-shm", "$databasePath-shm".toPath()))
}

private fun validateStagedRestore(
    fileSystem: FileSystem,
    directory: Path,
    legacy: Boolean,
) {
    if (legacy) {
        validateJsonObject(fileSystem, directory / "appdata.json", "legacy settings")
        val databases = LEGACY_DATABASE_FILES.map { name -> directory / name }.filter(fileSystem::exists)
        require(databases.isNotEmpty()) { "The legacy backup does not contain a database" }
        databases.forEach { path -> validateSqliteDatabase(fileSystem, path) }
        return
    }

    val manifest = validateJsonObject(fileSystem, directory / MANIFEST_FILE, "backup manifest")
    require(manifest.int("format") == BACKUP_FORMAT) { "The backup format is not supported" }
    require(manifest.string("application") == "Venera") { "The backup belongs to another application" }
    DATA_FILES.forEach { name ->
        val path = directory / "data" / name
        if (fileSystem.exists(path)) validateJsonObject(fileSystem, path, name)
    }
    validateSqliteDatabase(fileSystem, directory / DATABASE_ARCHIVE_PATH)
}

private fun validateJsonObject(
    fileSystem: FileSystem,
    path: Path,
    description: String,
): JsonObject {
    require(fileSystem.exists(path) && fileSystem.metadata(path).isRegularFile) { "The $description is missing" }
    val text = fileSystem.read(path) { readUtf8() }
    val element =
        when (path.name) {
            "appdata.json" -> SettingsCodec.parseDocument(text)
            "implicitData.json" -> SettingsCodec.parseObject(text)
            else -> AppJson.parseToJsonElement(text)
        }
    return element as? JsonObject ?: error("The $description is invalid")
}

private fun validateSqliteDatabase(
    fileSystem: FileSystem,
    path: Path,
) {
    require(fileSystem.exists(path) && fileSystem.metadata(path).isRegularFile) {
        "The backup database is missing"
    }
    val header = fileSystem.read(path) { readByteArray(SQLITE_HEADER.size.toLong()) }
    require(header.contentEquals(SQLITE_HEADER)) { "The backup database is invalid" }
}

private fun copyRecursively(
    fileSystem: FileSystem,
    source: Path,
    target: Path,
) {
    if (fileSystem.metadata(source).isDirectory) {
        fileSystem.createDirectories(target)
        fileSystem.list(source).forEach { child -> copyRecursively(fileSystem, child, target / child.name) }
    } else {
        fileSystem.createDirectories(target.parent!!)
        fileSystem.copy(source, target)
    }
}

private fun ZipOutputStream.putDirectory(
    fileSystem: FileSystem,
    directory: Path,
    archiveDirectory: String,
) {
    fileSystem.list(directory).forEach { path ->
        val name = "$archiveDirectory/${path.name}"
        if (fileSystem.metadata(path).isDirectory) {
            putNextEntry(ZipEntry("$name/"))
            closeEntry()
            putDirectory(fileSystem, path, name)
        } else {
            putFile(fileSystem, path, name)
        }
    }
}

private fun ZipOutputStream.putFile(
    fileSystem: FileSystem,
    source: Path,
    name: String,
) {
    putNextEntry(ZipEntry(name))
    fileSystem.read(source) { inputStream().copyTo(this@putFile) }
    closeEntry()
}

private fun ZipOutputStream.putText(
    name: String,
    text: String,
) {
    putNextEntry(ZipEntry(name))
    write(text.encodeToByteArray())
    closeEntry()
}

private fun normalizeEntry(value: String): String {
    val segments = value.replace('\\', '/').split('/').filter { it.isNotBlank() && it != "." }
    require(segments.none { it == ".." }) { "The backup contains an unsafe path" }
    return segments.joinToString("/")
}

private fun isAllowedEntry(name: String): Boolean =
    name == MANIFEST_FILE ||
        name == DATABASE_ARCHIVE_PATH ||
        DATA_FILES.any { file -> name == "data/$file" } ||
        name == "data/$SOURCE_DIRECTORY" ||
        name.startsWith("data/$SOURCE_DIRECTORY/")

private fun isAllowedLegacyEntry(name: String): Boolean =
    name == "appdata.json" ||
        name in LEGACY_DATABASE_FILES ||
        name == SOURCE_DIRECTORY ||
        name.startsWith("$SOURCE_DIRECTORY/")

private fun WebDavBackupConfig.authorizationHeaders(): Map<String, String> {
    require(serverUrl.startsWith("http://") || serverUrl.startsWith("https://")) { "The WebDAV URL is invalid" }
    if (username.isBlank() && password.isBlank()) return emptyMap()
    val token = Base64.getEncoder().encodeToString("$username:$password".encodeToByteArray())
    return mapOf("Authorization" to "Basic $token")
}

private fun WebDavBackupConfig.backupUrl(): String =
    buildString {
        append(serverUrl.trimEnd('/'))
        remoteDirectory
            .trim('/')
            .split('/')
            .filter(String::isNotBlank)
            .forEach { segment -> append('/').append(segment.urlPathSegment()) }
        append('/').append(BACKUP_FILE_NAME)
    }

private fun String.urlPathSegment(): String = URLEncoder.encode(this, Charsets.UTF_8.name()).replace("+", "%20")

private fun <T> AppResult<T>.getOrThrow(): T =
    when (this) {
        is AppResult.Success -> value
        is AppResult.Failure -> throw throwable ?: IllegalStateException(message)
    }

private data class ImportedPicaPage(
    val comicId: String,
    val sourceKey: String,
    val title: String,
    val chapter: Int,
    val chapterId: String,
    val page: Int,
    val maxPage: Int,
    val imageKey: String = "",
)

private fun PicaImageFavoriteRow.toImportedPage(installedKeys: List<String>): ImportedPicaPage? {
    val separator = encodedComicId.indexOf('-')
    if (separator <= 0 || separator == encodedComicId.lastIndex) return null
    val rawSource = encodedComicId.substring(0, separator).normalizePicaSourceKey()
    val sourceKey =
        installedKeys.firstOrNull { key -> key.equals(rawSource, ignoreCase = true) }
            ?: rawSource
    val normalizedChapter = chapter.coerceAtLeast(1)
    val normalizedPage = page.coerceAtLeast(1)
    return ImportedPicaPage(
        comicId = encodedComicId.substring(separator + 1),
        sourceKey = sourceKey,
        title = title,
        chapter = normalizedChapter,
        chapterId = "",
        page = normalizedPage,
        maxPage = normalizedPage,
    )
}

private fun ImageFavorite.importedPages(): List<ImportedPicaPage> =
    chapters.flatMap { chapterElement ->
        val chapter = chapterElement as? JsonObject ?: return@flatMap emptyList()
        val chapterIndex = chapter.int("ep") ?: 1
        val chapterId = chapter.string("eid")
        val maxPage = chapter.int("maxPage") ?: 1
        (chapter["imageFavorites"] as? JsonArray).orEmpty().mapNotNull { pageElement ->
            val page = pageElement as? JsonObject ?: return@mapNotNull null
            ImportedPicaPage(
                comicId = comicId,
                sourceKey = sourceKey,
                title = title,
                chapter = chapterIndex,
                chapterId = chapterId,
                page = page.int("page") ?: return@mapNotNull null,
                maxPage = maxPage,
                imageKey = page.string("imageKey"),
            )
        }
    }

private fun List<ImportedPicaPage>.toJson(): JsonArray =
    buildJsonArray {
        groupBy { page -> page.chapter to page.chapterId }
            .values
            .sortedBy { pages -> pages.first().chapter }
            .forEach { pages ->
                val first = pages.first()
                add(
                    buildJsonObject {
                        put("eid", JsonPrimitive(first.chapterId))
                        put("ep", JsonPrimitive(first.chapter))
                        put("maxPage", JsonPrimitive(pages.maxOf(ImportedPicaPage::maxPage)))
                        put("epName", JsonPrimitive(first.chapter.toString()))
                        put(
                            "imageFavorites",
                            buildJsonArray {
                                pages.sortedBy(ImportedPicaPage::page).forEach { page ->
                                    add(
                                        buildJsonObject {
                                            put("page", JsonPrimitive(page.page))
                                            put("imageKey", JsonPrimitive(page.imageKey))
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
            }
    }

private fun JsonObject.string(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

private fun String.normalizePicaSourceKey(): String = if (equals("htmanga", true)) "wnacg" else lowercase()

private fun picaSourceKey(
    type: Int,
    history: Boolean,
    installedKeys: List<String>,
): String {
    val known =
        if (history) {
            mapOf(0 to "picacg", 1 to "ehentai", 2 to "jm", 3 to "hitomi", 4 to "wnacg", 5 to "nhentai")
        } else {
            mapOf(0 to "picacg", 1 to "ehentai", 2 to "jm", 3 to "hitomi", 4 to "wnacg", 6 to "nhentai")
        }
    return known[type]
        ?: installedKeys.firstOrNull { key -> dartStringHash(key) == type }
        ?: "Unknown:$type"
}

private fun Long.normalizedPicaTime(): Long =
    when {
        this <= 0L -> Clock.System.now().toEpochMilliseconds()
        this < 10_000_000_000L -> this * 1_000L
        else -> this
    }

private const val MANIFEST_FILE = "manifest.json"
private const val BACKUP_FORMAT = 1
private const val DATABASE_ARCHIVE_PATH = "database/venera.db"
private const val SOURCE_DIRECTORY = "comic_source"
private const val PENDING_DIRECTORY = ".restore-pending"
private const val PREVIOUS_DIRECTORY = ".restore-previous"
private const val FAILED_DIRECTORY = ".restore-failed"
private const val LEGACY_RESTORE_MARKER = "legacy-restore.txt"
private const val BACKUP_FILE_NAME = "venera-backup.zip"
private const val WEB_DAV_TIMEOUT = 120_000L
private const val MAX_PICA_DATABASE_BYTES = 2L * 1_024L * 1_024L * 1_024L
private const val MAX_PICA_TOTAL_BYTES = 3L * 1_024L * 1_024L * 1_024L
private const val MAX_BACKUP_ENTRIES = 8_192
private const val MAX_BACKUP_ENTRY_BYTES = 4L * 1_024L * 1_024L * 1_024L
private const val MAX_BACKUP_TOTAL_BYTES = 8L * 1_024L * 1_024L * 1_024L
private const val MAX_BACKUP_ARCHIVE_BYTES = MAX_BACKUP_TOTAL_BYTES
private val PICA_DATABASE_FILES = setOf("local_favorite.db", "history.db")
private val DATA_FILES = listOf("appdata.json", "implicitData.json", "auth.json")
private val LEGACY_DATABASE_FILES =
    setOf(
        "history.db",
        "local_favorite.db",
        "local.db",
        "read_later.db",
        "cookie.db",
        "cache.db",
    )
private val SQLITE_HEADER = "SQLite format 3\u0000".encodeToByteArray()
