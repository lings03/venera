package com.lings.venera.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.runCleanup
import com.lings.venera.model.DownloadState
import com.lings.venera.model.DownloadTask
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.ImageFavorite
import com.lings.venera.model.LocalComic
import com.lings.venera.model.ReadLaterItem
import com.lings.venera.platform.AppPaths
import io.ktor.http.CookieEncoding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import kotlin.time.Clock
import kotlin.time.Instant

data class LegacyMigrationReport(
    val importedItems: Int,
    val failedStores: List<String>,
)

object LegacyFiles {
    fun hasImportableData(
        fileSystem: FileSystem,
        paths: AppPaths,
    ): Boolean =
        LEGACY_DATA_FILES.any { fileName -> fileSystem.exists(paths.dataDirectory / fileName) } ||
            paths.legacyDataDirectories.any(fileSystem::exists)

    fun findExternalFile(
        fileSystem: FileSystem,
        paths: AppPaths,
        fileName: String,
    ): Path? =
        paths.legacyDataDirectories
            .asSequence()
            .map { directory -> directory / fileName }
            .firstOrNull(fileSystem::exists)

    suspend fun prepare(
        fileSystem: FileSystem,
        paths: AppPaths,
    ) = withContext(Dispatchers.Default) {
        fileSystem.createDirectories(paths.dataDirectory)
        val candidates = paths.legacyDataDirectories.filter(fileSystem::exists)
        copyFirstAvailable(fileSystem, candidates, paths.dataDirectory, "appdata.json")
        copyFirstAvailable(fileSystem, candidates, paths.dataDirectory, "implicitData.json")
        copyFirstAvailable(fileSystem, candidates, paths.dataDirectory, "local_path")
        copyFirstAvailable(fileSystem, candidates, paths.dataDirectory, "auth.json")

        val targetSources = paths.dataDirectory / "comic_source"
        fileSystem.createDirectories(targetSources)
        candidates.forEach { directory ->
            val sourceDirectory = directory / "comic_source"
            if (!fileSystem.exists(sourceDirectory) || sourceDirectory == targetSources) return@forEach
            fileSystem
                .list(sourceDirectory)
                .filter { file -> file.name.endsWith(".js") || file.name.endsWith(".data") }
                .forEach { source ->
                    val target = targetSources / source.name
                    if (!fileSystem.exists(target)) safeCopy(fileSystem, source, target)
                }
        }
    }

    fun hasPendingBackupImport(
        fileSystem: FileSystem,
        paths: AppPaths,
    ): Boolean = fileSystem.exists(paths.dataDirectory / LEGACY_BACKUP_IMPORT_MARKER)

    fun markBackupImportPending(
        fileSystem: FileSystem,
        paths: AppPaths,
    ) {
        fileSystem.write(paths.dataDirectory / LEGACY_BACKUP_IMPORT_MARKER) {
            writeUtf8(
                Clock.System
                    .now()
                    .toEpochMilliseconds()
                    .toString(),
            )
        }
    }

    fun clearPendingBackupImport(
        fileSystem: FileSystem,
        paths: AppPaths,
    ) {
        val marker = paths.dataDirectory / LEGACY_BACKUP_IMPORT_MARKER
        if (fileSystem.exists(marker)) fileSystem.delete(marker)
    }

    private fun copyFirstAvailable(
        fileSystem: FileSystem,
        candidates: List<Path>,
        targetDirectory: Path,
        fileName: String,
    ) {
        val target = targetDirectory / fileName
        if (fileSystem.exists(target)) return
        val source =
            candidates.asSequence().map { directory -> directory / fileName }.firstOrNull(fileSystem::exists) ?: return
        safeCopy(fileSystem, source, target)
    }

    private fun safeCopy(
        fileSystem: FileSystem,
        source: Path,
        target: Path,
    ) {
        val temporary = target.parent!! / "${target.name}.migrating"
        runCatching {
            if (fileSystem.exists(temporary)) fileSystem.delete(temporary)
            fileSystem.copy(source, temporary)
            fileSystem.atomicMove(temporary, target)
        }.onFailure { throwable ->
            throwable.runCleanup { fileSystem.delete(temporary) }
            AppLogger.warning("Migration", "Failed to copy legacy file ${source.name}", throwable)
        }
    }

    private val LEGACY_DATA_FILES =
        listOf(
            "history.db",
            "local_favorite.db",
            "local.db",
            "read_later.db",
            "cookie.db",
            "cache.db",
            "downloading_tasks.json",
        )

    private const val LEGACY_BACKUP_IMPORT_MARKER = ".legacy-backup-import-pending"
}

class LegacyDataMigrator(
    private val fileSystem: FileSystem,
    private val paths: AppPaths,
    private val appDatabase: AppDatabase,
    sourceKeys: Collection<String>,
) {
    private val driver = appDatabase.sqlDriver
    private val sourceKeysByHash = sourceKeys.associateBy(::dartStringHash)

    suspend fun migrate(force: Boolean = false): LegacyMigrationReport =
        withContext(Dispatchers.Default) {
            val marker =
                appDatabase.database.metadataQueries
                    .selectMetadata(MIGRATION_KEY)
                    .executeAsOneOrNull()
            val previouslyFailed =
                marker
                    ?.split(':', limit = 3)
                    ?.getOrNull(2)
                    ?.split(',')
                    ?.filter(String::isNotBlank)
            var imported = 0
            val failures = mutableListOf<String>()
            migrateDownloadTasks(force)
                .onSuccess { count -> imported += count }
                .onFailure { throwable ->
                    failures += LEGACY_DOWNLOAD_TASKS_FILE
                    AppLogger.error("Migration", "Failed to migrate $LEGACY_DOWNLOAD_TASKS_FILE", throwable)
                }
            if (!force && marker != null && previouslyFailed.isNullOrEmpty()) {
                repairLegacySourceKeys()
                return@withContext LegacyMigrationReport(imported, failures)
            }

            val migrations =
                listOf(
                    "history.db" to ::migrateHistory,
                    "local_favorite.db" to ::migrateFavorites,
                    "local.db" to ::migrateLocalComics,
                    "read_later.db" to ::migrateReadLater,
                    "cookie.db" to ::migrateCookies,
                    "cache.db" to ::migrateCache,
                )
            migrations.forEach { (fileName, migration) ->
                if (!force && marker != null && fileName !in previouslyFailed.orEmpty()) return@forEach
                val storeMarker = "$MIGRATION_STORE_PREFIX$fileName"
                if (!force && appDatabase.database.metadataQueries
                        .selectMetadata(storeMarker)
                        .executeAsOneOrNull() != null
                ) {
                    return@forEach
                }
                val databasePath = findLegacyFile(fileName) ?: return@forEach
                runCatching { withAttachedDatabase(databasePath, migration) }
                    .onSuccess { count ->
                        imported += count
                        appDatabase.database.metadataQueries.upsertMetadata(
                            storeMarker,
                            Clock.System
                                .now()
                                .toEpochMilliseconds()
                                .toString(),
                        )
                    }.onFailure { throwable ->
                        failures += fileName
                        AppLogger.error("Migration", "Failed to migrate $fileName", throwable)
                    }
            }
            appDatabase.database.metadataQueries.upsertMetadata(
                MIGRATION_KEY,
                "${Clock.System.now().toEpochMilliseconds()}:$imported:${failures.joinToString(",")}",
            )
            repairLegacySourceKeys()
            LegacyMigrationReport(imported, failures)
        }

    private fun migrateDownloadTasks(force: Boolean): Result<Int> {
        val storeMarker = "$MIGRATION_STORE_PREFIX$LEGACY_DOWNLOAD_TASKS_FILE"
        if (!force && appDatabase.database.metadataQueries
                .selectMetadata(storeMarker)
                .executeAsOneOrNull() != null
        ) {
            return Result.success(0)
        }
        val path = findLegacyFile(LEGACY_DOWNLOAD_TASKS_FILE) ?: return Result.success(0)
        return runCatching {
            val tasks =
                AppJson.parseToJsonElement(fileSystem.read(path) { readUtf8() }) as? JsonArray
                    ?: error("Legacy download tasks must be a JSON array")
            var imported = 0
            tasks.forEachIndexed { index, element ->
                val value = element as? JsonObject ?: return@forEachIndexed
                val comic = value["comic"] as? JsonObject
                val type = value.stringValue("type")
                val sourceKey = value.stringValue("source").ifBlank { comic?.stringValue("sourceKey").orEmpty() }
                val comicId = value.stringValue("comicId").ifBlank { comic?.stringValue("comicId").orEmpty() }
                if (sourceKey.isBlank() || comicId.isBlank()) return@forEachIndexed
                val archiveUrl = value.stringValue("archiveUrl")
                val chapters =
                    if (type == "ArchiveDownloadTask" && archiveUrl.isNotBlank()) {
                        listOf(ARCHIVE_TASK_PREFIX + archiveUrl)
                    } else {
                        (value["chapters"] as? JsonArray)
                            ?.mapNotNull { chapter -> (chapter as? JsonPrimitive)?.contentOrNull }
                            .orEmpty()
                    }
                val taskId = "legacy:$sourceKey:$comicId:$index"
                if (appDatabase.downloads.get(taskId) != null) return@forEachIndexed
                val now = Clock.System.now().toEpochMilliseconds() + index
                appDatabase.downloads.put(
                    DownloadTask(
                        taskId = taskId,
                        comicId = comicId,
                        sourceKey = sourceKey,
                        title = comic?.stringValue("title").orEmpty().ifBlank { comicId },
                        cover = value.stringValue("cover").ifBlank { comic?.stringValue("cover").orEmpty() },
                        chapters = chapters,
                        state = DownloadState.Paused,
                        completedItems = value.longValue("downloadedCount"),
                        totalItems = value.longValue("totalCount"),
                        directory = value.stringValue("path").takeIf(String::isNotBlank),
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                imported++
            }
            appDatabase.database.metadataQueries.upsertMetadata(
                storeMarker,
                Clock.System
                    .now()
                    .toEpochMilliseconds()
                    .toString(),
            )
            imported
        }
    }

    private fun repairLegacySourceKeys() {
        sourceKeysByHash.forEach { (hash, sourceKey) ->
            val legacyKey = "legacy:$hash"
            listOf("history", "favorite_item", "local_comic", "image_favorite", "read_later", "download_task")
                .forEach { table ->
                    driver.execute(
                        identifier = null,
                        sql = "UPDATE OR IGNORE $table SET source_key = ? WHERE source_key = ?",
                        parameters = 2,
                    ) {
                        bindString(0, sourceKey)
                        bindString(1, legacyKey)
                    }
                    driver.execute(
                        identifier = null,
                        sql = "DELETE FROM $table WHERE source_key = ?",
                        parameters = 1,
                    ) {
                        bindString(0, legacyKey)
                    }
                }
        }
    }

    private fun migrateHistory(): Int {
        val columns = tableColumns("history")
        var count = 0
        appDatabase.database.transaction {
            query(
                """
                SELECT id, title,
                       ${columnOr(columns, "subtitle", "''")},
                       ${columnOr(columns, "cover", "''")},
                       ${columnOr(columns, "time", "0")},
                       type,
                       ${columnOr(columns, "ep", "1")},
                       ${columnOr(columns, "page", "1")},
                       ${columnOr(columns, "readEpisode", "''")},
                       ${columnOr(columns, "max_page", "NULL")},
                       ${columnOr(columns, "chapter_group", "NULL")}
                FROM legacy.history
                """.trimIndent(),
            ) { cursor ->
                val type = cursor.long(5).toInt()
                appDatabase.history.put(
                    HistoryItem(
                        comicId = cursor.string(0),
                        sourceKey = resolveSourceKey(type),
                        title = cursor.string(1),
                        subtitle = cursor.getString(2),
                        cover = cursor.string(3),
                        updatedAt = cursor.long(4),
                        chapterIndex = (cursor.long(6).toInt() - 1).coerceAtLeast(0),
                        pageIndex = (cursor.long(7).toInt() - 1).coerceAtLeast(0),
                        readChapterIds =
                            cursor
                                .getString(8)
                                ?.split(',')
                                ?.filter(String::isNotBlank)
                                ?.toSet()
                                .orEmpty(),
                        maxPage = cursor.getLong(9)?.toInt(),
                        chapterGroup =
                            cursor
                                .getLong(10)
                                ?.toInt()
                                ?.minus(1)
                                ?.coerceAtLeast(0),
                    ),
                )
                count++
            }
            if (tableExists("image_favorites")) {
                runCatching { migrateImageFavorites() }
                    .onSuccess { imported -> count += imported }
                    .onFailure { throwable ->
                        AppLogger.warning(
                            "Migration",
                            "Skipped incompatible legacy image favorites while preserving history",
                            throwable,
                        )
                    }
            }
        }
        return count
    }

    private fun migrateImageFavorites(): Int {
        val columns = tableColumns("image_favorites")
        if ("id" !in columns || "title" !in columns || "source_key" !in columns ||
            "image_favorites_ep" !in columns
        ) {
            AppLogger.warning("Migration", "Skipped unsupported legacy image favorites schema")
            return 0
        }
        var count = 0
        query(
            """
            SELECT id, title,
                   ${columnOr(columns, "sub_title", "''")},
                   ${columnOr(columns, "author", "''")},
                   ${columnOr(columns, "tags", "''")},
                   ${columnOr(columns, "translated_tags", "''")},
                   ${columnOr(columns, "time", "0")},
                   ${columnOr(columns, "max_page", "NULL")},
                   source_key, image_favorites_ep,
                   ${columnOr(columns, "other", "'{}'")}
            FROM legacy.image_favorites
            """.trimIndent(),
        ) { cursor ->
            appDatabase.imageFavorites.put(
                ImageFavorite(
                    comicId = cursor.string(0),
                    title = cursor.string(1),
                    subtitle = cursor.getString(2),
                    author = cursor.getString(3),
                    tags = splitTags(cursor.getString(4)),
                    translatedTags = cursor.getString(5),
                    createdAt = cursor.getLong(6) ?: 0L,
                    maxPage = cursor.getLong(7)?.toInt(),
                    sourceKey = cursor.string(8),
                    chapters = parseArray(cursor.getString(9)),
                    other = parseObject(cursor.getString(10)),
                ),
            )
            count++
        }
        return count
    }

    private fun migrateFavorites(): Int {
        val tableNames = mutableListOf<String>()
        query(
            """
            SELECT name FROM legacy.sqlite_master
            WHERE type = 'table'
              AND name NOT IN ('folder_order', 'folder_sync', 'sqlite_sequence')
              AND name NOT LIKE 'sqlite_%'
            """.trimIndent(),
        ) { cursor -> tableNames += cursor.string(0) }
        val order = readFolderOrder()
        val sync = readFolderSync()
        var count = 0
        appDatabase.database.transaction {
            tableNames.forEachIndexed { folderIndex, folder ->
                val linked = sync[folder]
                appDatabase.favorites.createFolder(
                    name = folder,
                    displayOrder = order[folder] ?: folderIndex.toLong(),
                    sourceKey = linked?.first,
                    sourceFolder = linked?.second,
                )
                val columns = tableColumns(folder)
                val sql =
                    """
                    SELECT id, name, author, type, tags, cover_path, time,
                           ${columnOr(columns, "display_order", "rowid")},
                           ${columnOr(columns, "translated_tags", "NULL")},
                           ${columnOr(columns, "last_update_time", "NULL")},
                           ${columnOr(columns, "has_new_update", "0")},
                           ${columnOr(columns, "last_check_time", "NULL")}
                    FROM legacy.${quoteIdentifier(folder)}
                    """.trimIndent()
                query(sql) { cursor ->
                    val type = cursor.long(3).toInt()
                    appDatabase.favorites.add(
                        FavoriteItem(
                            folderName = folder,
                            comicId = cursor.string(0),
                            title = cursor.string(1),
                            subtitle = cursor.getString(2),
                            author = cursor.getString(2),
                            sourceKey = resolveSourceKey(type),
                            tags = splitTags(cursor.getString(4)),
                            cover = cursor.string(5),
                            createdAt = parseLegacyTime(cursor.getString(6)),
                            displayOrder = cursor.getLong(7) ?: count.toLong(),
                            translatedTags = cursor.getString(8),
                            lastUpdateTime = cursor.getString(9),
                            hasNewUpdate = cursor.getLong(10) == 1L,
                            lastCheckTime = cursor.getLong(11),
                        ),
                    )
                    count++
                }
            }
        }
        return count
    }

    private fun migrateLocalComics(): Int {
        var count = 0
        appDatabase.database.transaction {
            query(
                """
                SELECT id, title, subtitle, tags, directory, chapters, cover,
                       comic_type, downloadedChapters, created_at
                FROM legacy.comics
                """.trimIndent(),
            ) { cursor ->
                val comicType = cursor.long(7).toInt()
                appDatabase.localComics.put(
                    LocalComic(
                        comicId = cursor.string(0),
                        title = cursor.string(1),
                        subtitle = cursor.string(2),
                        tags = parseStringList(cursor.getString(3)),
                        directory = cursor.string(4),
                        chapters = parseObject(cursor.getString(5)),
                        cover = cursor.string(6),
                        comicType = comicType,
                        downloadedChapters = parseStringList(cursor.getString(8)),
                        createdAt = cursor.getLong(9) ?: 0L,
                        sourceKey = resolveSourceKey(comicType),
                    ),
                )
                count++
            }
        }
        return count
    }

    private fun migrateReadLater(): Int {
        var count = 0
        appDatabase.database.transaction {
            query("SELECT id, title, subtitle, cover, source_key, added_time FROM legacy.read_later") { cursor ->
                appDatabase.readLater.put(
                    ReadLaterItem(
                        comicId = cursor.string(0),
                        title = cursor.string(1),
                        subtitle = cursor.getString(2),
                        cover = cursor.string(3),
                        sourceKey = cursor.string(4),
                        addedAt = cursor.long(5),
                    ),
                )
                count++
            }
        }
        return count
    }

    private fun migrateCookies(): Int {
        var count = 0
        appDatabase.database.transaction {
            query("SELECT name, value, domain, path, expires, secure, httpOnly FROM legacy.cookies") { cursor ->
                appDatabase.database.cookiesQueries.upsertCookie(
                    name = cursor.string(0),
                    value_ = cursor.string(1),
                    encoding = CookieEncoding.URI_ENCODING.name,
                    domain = cursor.string(2),
                    path = cursor.getString(3) ?: "/",
                    expires_at = cursor.getLong(4),
                    secure = if (cursor.getLong(5) == 1L) 1L else 0L,
                    http_only = if (cursor.getLong(6) == 1L) 1L else 0L,
                    host_only = 0L,
                )
                count++
            }
        }
        return count
    }

    private fun migrateCache(): Int {
        var count = 0
        val now = Clock.System.now().toEpochMilliseconds()
        appDatabase.database.transaction {
            query("SELECT key, dir, name, expires, type FROM legacy.cache") { cursor ->
                val directory = cursor.string(1)
                val fileName = cursor.string(2)
                val cacheFile = directory.toPathOrNull()?.let { it / fileName }
                appDatabase.cache.put(
                    CacheEntry(
                        key = cursor.string(0),
                        directory = directory,
                        fileName = fileName,
                        expiresAt = cursor.long(3),
                        type = cursor.getString(4),
                        sizeBytes = cacheFile?.let { fileSystem.metadataOrNull(it)?.size } ?: 0L,
                        lastAccessAt = now,
                    ),
                )
                count++
            }
        }
        return count
    }

    private fun readFolderOrder(): Map<String, Long> {
        if (!tableExists("folder_order")) return emptyMap()
        val result = mutableMapOf<String, Long>()
        query("SELECT folder_name, order_value FROM legacy.folder_order") { cursor ->
            result[cursor.string(0)] = cursor.getLong(1) ?: 0L
        }
        return result
    }

    private fun readFolderSync(): Map<String, Pair<String?, String?>> {
        if (!tableExists("folder_sync")) return emptyMap()
        val result = mutableMapOf<String, Pair<String?, String?>>()
        query("SELECT folder_name, source_key, source_folder FROM legacy.folder_sync") { cursor ->
            result[cursor.string(0)] = cursor.getString(1) to cursor.getString(2)
        }
        return result
    }

    private fun tableColumns(table: String): Set<String> {
        val result = mutableSetOf<String>()
        query("PRAGMA legacy.table_info(${quoteIdentifier(table)})") { cursor -> result += cursor.string(1) }
        return result
    }

    private fun tableExists(table: String): Boolean {
        var exists = false
        query(
            "SELECT 1 FROM legacy.sqlite_master WHERE type = 'table' AND name = '${table.replace("'", "''")}' LIMIT 1",
        ) { exists = true }
        return exists
    }

    private fun <T> withAttachedDatabase(
        path: Path,
        block: () -> T,
    ): T {
        val result =
            runCatching {
                appDatabase.database.transactionWithResult {
                    // ATTACH is scoped to a SQLite connection. Opening the outer transaction first
                    // keeps every legacy query and nested repository transaction on that connection.
                    driver
                        .execute(null, "ATTACH DATABASE ? AS legacy", 1) {
                            bindString(0, path.toString())
                        }.value
                    block()
                }
            }
        // Android keeps a single connection while JdbcSqliteDriver can release the transaction
        // connection (and its attachment). Cleanup is therefore intentionally best effort.
        runCatching { driver.execute(null, "DETACH DATABASE legacy", 0).value }.onFailure { detachError ->
            result.exceptionOrNull()?.addSuppressed(detachError)
        }
        return result.getOrThrow()
    }

    private fun query(
        sql: String,
        row: (SqlCursor) -> Unit,
    ) {
        driver
            .executeQuery(
                identifier = null,
                sql = sql,
                mapper = { cursor ->
                    while (cursor.next().value) row(cursor)
                    QueryResult.Value(Unit)
                },
                parameters = 0,
                binders = null,
            ).value
    }

    private fun findLegacyFile(fileName: String): Path? =
        sequenceOf(paths.dataDirectory)
            .plus(paths.legacyDataDirectories.asSequence())
            .map { directory -> directory / fileName }
            .firstOrNull(fileSystem::exists)

    private fun resolveSourceKey(type: Int): String =
        when (type) {
            0 -> "local"
            else -> sourceKeysByHash[type] ?: LEGACY_TYPE_KEYS[type] ?: "legacy:$type"
        }

    private fun SqlCursor.string(index: Int): String = getString(index).orEmpty()

    private fun SqlCursor.long(index: Int): Long = getLong(index) ?: 0L

    private companion object {
        const val MIGRATION_KEY = "flutter_legacy_migration_v1"
        const val MIGRATION_STORE_PREFIX = "flutter_legacy_migration_v2:"
        const val LEGACY_DOWNLOAD_TASKS_FILE = "downloading_tasks.json"
        val LEGACY_TYPE_KEYS =
            mapOf(
                1 to "ehentai",
                2 to "jm",
                3 to "hitomi",
                4 to "wnacg",
                6 to "nhentai",
            )
    }
}

internal fun dartStringHash(value: String): Int {
    var hash = 0
    value.forEach { character ->
        hash += character.code
        hash += hash shl 10
        hash = hash xor (hash ushr 6)
    }
    hash += hash shl 3
    hash = hash xor (hash ushr 11)
    hash += hash shl 15
    hash = hash and 0x3FFFFFFF
    return if (hash == 0) 1 else hash
}

private fun columnOr(
    columns: Set<String>,
    name: String,
    fallback: String,
): String = if (name in columns) quoteIdentifier(name) else fallback

private fun quoteIdentifier(value: String): String = "\"${value.replace("\"", "\"\"")}\""

private fun splitTags(value: String?): List<String> = value?.split(',')?.filter(String::isNotBlank).orEmpty()

private fun parseStringList(value: String?): List<String> =
    runCatching {
        (value?.let(AppJson::parseToJsonElement) as? JsonArray)
            ?.mapNotNull { item ->
                (item as? JsonPrimitive)?.contentOrNull
            }.orEmpty()
    }.getOrElse { splitTags(value) }

private fun parseObject(value: String?): JsonObject =
    runCatching { value?.let(AppJson::parseToJsonElement) as? JsonObject }.getOrNull() ?: JsonObject(emptyMap())

private fun parseArray(value: String?): JsonArray =
    runCatching { value?.let(AppJson::parseToJsonElement) as? JsonArray }.getOrNull() ?: JsonArray(emptyList())

private fun JsonObject.stringValue(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonObject.longValue(key: String): Long =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L

private fun parseLegacyTime(value: String?): Long {
    if (value.isNullOrBlank()) return 0L
    value.toLongOrNull()?.let { return it }
    val normalized = value.trim().replace(' ', 'T').let { if (it.endsWith('Z')) it else "${it}Z" }
    return runCatching { Instant.parse(normalized).toEpochMilliseconds() }.getOrDefault(0L)
}

private fun String.toPathOrNull(): Path? = runCatching { toPath() }.getOrNull()
