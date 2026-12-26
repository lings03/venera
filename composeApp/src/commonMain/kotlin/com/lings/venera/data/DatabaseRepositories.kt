package com.lings.venera.data

import app.cash.sqldelight.Query
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.array
import com.lings.venera.core.int
import com.lings.venera.core.string
import com.lings.venera.data.db.Cache_entry
import com.lings.venera.data.db.Comic_source
import com.lings.venera.data.db.Download_task
import com.lings.venera.data.db.Favorite_item
import com.lings.venera.data.db.History
import com.lings.venera.data.db.Image_favorite
import com.lings.venera.data.db.Local_comic
import com.lings.venera.data.db.Read_later
import com.lings.venera.data.db.SelectFavoriteFolders
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicKey
import com.lings.venera.model.DownloadState
import com.lings.venera.model.DownloadTask
import com.lings.venera.model.FavoriteFolder
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.ImageFavorite
import com.lings.venera.model.LocalComic
import com.lings.venera.model.ReadLaterItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlin.time.Clock

class AppDatabase(
    driver: SqlDriver,
) : AutoCloseable {
    val database = VeneraDatabase(driver)
    val history = HistoryRepository(database)
    val favorites = FavoritesRepository(database, driver)
    val localComics = LocalComicsRepository(database)
    val readLater = ReadLaterRepository(database)
    val imageFavorites = ImageFavoritesRepository(database)
    val downloads = DownloadsRepository(database)
    val sources = SourceStateRepository(database)
    val cache = CacheEntryRepository(database)
    val readingStats = ReadingStatisticsRepository(database)

    internal val sqlDriver = driver

    init {
        driver.configurePragma("PRAGMA foreign_keys = ON") {
            execute(null, "PRAGMA foreign_keys = ON", 0)
        }
        driver.configurePragma("PRAGMA journal_mode = WAL") {
            executeQueryPragma("PRAGMA journal_mode = WAL")
        }
        driver.configurePragma("PRAGMA busy_timeout = 5000") {
            executeQueryPragma("PRAGMA busy_timeout = 5000")
        }
        driver.configurePragma("query indexes") {
            execute(null, "CREATE INDEX IF NOT EXISTS history_updated_at ON history(updated_at DESC)", 0)
            execute(null, "CREATE INDEX IF NOT EXISTS local_comic_created_at ON local_comic(created_at DESC)", 0)
            execute(null, "CREATE INDEX IF NOT EXISTS read_later_added_at ON read_later(added_at DESC)", 0)
            execute(null, "CREATE INDEX IF NOT EXISTS image_favorite_created_at ON image_favorite(created_at DESC)", 0)
            execute(null, "CREATE INDEX IF NOT EXISTS cache_entry_last_access_at ON cache_entry(last_access_at)", 0)
            execute(null, "CREATE INDEX IF NOT EXISTS cookie_expires_at ON cookie(expires_at)", 0)
            execute(
                null,
                "CREATE INDEX IF NOT EXISTS favorite_item_folder_update ON favorite_item(folder_name, has_new_update)",
                0,
            )
            execute(
                null,
                "CREATE INDEX IF NOT EXISTS favorite_item_comic_source ON favorite_item(comic_id, source_key)",
                0,
            )
            execute(
                null,
                "CREATE INDEX IF NOT EXISTS favorite_item_unread " +
                    "ON favorite_item(comic_id, source_key, folder_name, last_check_time) WHERE has_new_update != 0",
                0,
            )
        }
    }

    override fun close() {
        sqlDriver.close()
    }

    fun checkpoint() {
        sqlDriver.executeQueryPragma("PRAGMA wal_checkpoint(FULL)")
    }

    /** Copies every WAL frame into the main file and empties the WAL when no reader blocks it. */
    internal fun checkpointTruncate() {
        sqlDriver.executeQueryPragma("PRAGMA wal_checkpoint(TRUNCATE)")
    }

    internal fun sqliteVersion(): String? {
        var version: String? = null
        sqlDriver
            .executeQuery(
                identifier = null,
                sql = "SELECT sqlite_version()",
                mapper = { cursor ->
                    if (cursor.next().value) version = cursor.getString(0)
                    QueryResult.Unit
                },
                parameters = 0,
            ).value
        return version
    }

    /** `VACUUM INTO` needs SQLite 3.27; Android 10 (API 29) ships 3.22. */
    internal fun supportsVacuumInto(): Boolean =
        runCatching { sqliteVersion()?.let(::isVacuumIntoSupported) == true }.getOrDefault(false)

    /** Writes a consistent, self-contained copy of the database to [target], which must not exist. */
    internal fun vacuumInto(target: String) {
        sqlDriver.execute(null, "VACUUM INTO '${target.replace("'", "''")}'", 0).value
    }

    /**
     * Runs [block] while this connection holds the database write lock, then rolls back. No other
     * connection can commit (and so append to the WAL) until [block] returns.
     */
    internal fun <T> withWriteLock(block: () -> T): T =
        database.transactionWithResult {
            sqlDriver.acquireWriteLock()
            rollback(block())
        }
}

// SQLDelight starts deferred transactions on desktop. Reserve the writer before the first
// SELECT so a concurrent WAL commit cannot invalidate the snapshot (SQLITE_BUSY_SNAPSHOT).
// This affects no rows and bypasses query notifications. Call only inside a transaction.
private fun SqlDriver.acquireWriteLock() {
    execute(null, "DELETE FROM cache_entry WHERE 0", 0).value
}

internal fun isVacuumIntoSupported(sqliteVersion: String): Boolean {
    val parts = sqliteVersion.trim().split('.').map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val major = parts.getOrElse(0) { 0 }
    val minor = parts.getOrElse(1) { 0 }
    return major > 3 || (major == 3 && minor >= 27)
}

private inline fun SqlDriver.configurePragma(
    sql: String,
    configure: SqlDriver.() -> Unit,
) {
    runCatching { configure() }.onFailure { throwable ->
        AppLogger.warning("Database", "Could not apply $sql; continuing with the driver default", throwable)
    }
}

private fun SqlDriver.executeQueryPragma(sql: String) {
    executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor ->
            while (cursor.next().value) {
                // Some PRAGMAs return status rows; consume them for both Android and JDBC.
            }
            QueryResult.Unit
        },
        parameters = 0,
    )
}

class HistoryRepository(
    private val database: VeneraDatabase,
) {
    val items: Flow<List<HistoryItem>> =
        database.historyQueries
            .selectHistories(Long.MAX_VALUE, 0)
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { histories -> histories.map(History::toModel) }
            .flowOn(Dispatchers.Default)

    val count: Flow<Long> =
        database.historyQueries
            .countHistories()
            .asFlow()
            .mapToOne(Dispatchers.Default)

    fun recent(limit: Long): Flow<List<HistoryItem>> =
        database.historyQueries
            .selectHistories(limit, 0)
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { histories -> histories.map(History::toModel) }
            .flowOn(Dispatchers.Default)

    fun forFavorites(folder: String?): Flow<List<HistoryItem>> {
        val query =
            if (folder == null) {
                database.historyQueries.selectHistoriesForAllFavorites()
            } else {
                database.historyQueries.selectHistoriesForFavoriteFolder(folder)
            }
        return query
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { histories -> histories.map(History::toModel) }
            .flowOn(Dispatchers.Default)
    }

    fun get(comicId: String, sourceKey: String): HistoryItem? =
        database.historyQueries
            .selectHistory(comicId, sourceKey)
            .executeAsOneOrNull()
            ?.toModel()

    fun observe(comicId: String, sourceKey: String): Flow<HistoryItem?> =
        database.historyQueries
            .selectHistory(comicId, sourceKey)
            .asFlow()
            .mapToOneOrNull(Dispatchers.Default)
            .map { it?.toModel() }
            .flowOn(Dispatchers.Default)

    fun refreshMetadata(key: ComicKey, details: ComicDetails) {
        val queries = database.historyQueries
        val old = queries.selectHistoryMetadata(key.id, key.sourceKey).executeAsOneOrNull() ?: return
        if (old.title == details.title && old.subtitle == details.subtitle && old.cover == details.cover) return
        queries.updateHistoryMetadata(details.title, details.subtitle, details.cover, key.id, key.sourceKey)
    }

    fun allNow(): List<HistoryItem> =
        database.historyQueries
            .selectHistories(Long.MAX_VALUE, 0)
            .executeAsList()
            .map(History::toModel)

    fun recentNow(limit: Long): List<HistoryItem> =
        database.historyQueries
            .selectHistories(limit, 0)
            .executeAsList()
            .map(History::toModel)

    fun countNow(): Long = database.historyQueries.countHistories().executeAsOne()

    fun put(item: HistoryItem) {
        database.historyQueries.upsertHistory(
            comic_id = item.comicId,
            source_key = item.sourceKey,
            title = item.title,
            subtitle = item.subtitle,
            cover = item.cover,
            updated_at = item.updatedAt,
            chapter_index = item.chapterIndex.toLong(),
            page_index = item.pageIndex.toLong(),
            chapter_id = item.chapterId,
            read_chapter_ids_json = encodeStringSet(item.readChapterIds),
            max_page = item.maxPage?.toLong(),
            chapter_group = item.chapterGroup?.toLong(),
        )
    }

    fun remove(comicId: String, sourceKey: String) {
        database.historyQueries.deleteHistory(comicId, sourceKey)
    }

    fun clearBefore(timestamp: Long) {
        database.historyQueries.deleteHistoriesBefore(timestamp)
    }

    fun clearUnfavorited() {
        database.historyQueries.deleteUnfavoritedHistories()
    }

    fun clear() {
        database.historyQueries.clearHistories()
    }
}

class FavoritesRepository(
    private val database: VeneraDatabase,
    private val driver: SqlDriver,
) {
    val folders: Flow<List<FavoriteFolder>> =
        database.favoritesQueries
            .selectFavoriteFolders()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(SelectFavoriteFolders::toModel) }
            .flowOn(Dispatchers.Default)

    val allItems: Flow<List<FavoriteItem>> =
        database.favoritesQueries.selectAllFavoriteItems().asItemsFlow()

    private fun Query<Favorite_item>.asItemsFlow(): Flow<List<FavoriteItem>> =
        asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(Favorite_item::toModel) }
            .flowOn(Dispatchers.Default)

    internal fun itemsInFolders(folders: Set<String>): Flow<List<FavoriteItem>> =
        database.favoritesQueries.selectFavoriteItemsInFolders(folders).asItemsFlow()

    internal fun itemsInFoldersNow(folders: Set<String>): List<FavoriteItem> =
        database.favoritesQueries
            .selectFavoriteItemsInFolders(folders)
            .executeAsList()
            .map(Favorite_item::toModel)

    internal fun followedUpdateCountQuery(scope: FollowUpdateScope): Query<Long> =
        if (scope.allFolders) {
            database.favoritesQueries.countFollowedUpdates(UNAVAILABLE_FOLLOW_UPDATE_CHECK_TIME)
        } else {
            database.favoritesQueries.countFollowedUpdatesInFolders(
                UNAVAILABLE_FOLLOW_UPDATE_CHECK_TIME,
                scope.folderNames,
            )
        }

    internal fun dueSources(scope: FollowUpdateScope, now: Long, intervalHours: Int): Set<String> {
        if (scope.needsInMemoryFilter) {
            return scope.select(allItemsNow()).mapNotNullTo(mutableSetOf()) {
                if (it.isDueForFollowUpdates(now, intervalHours)) it.sourceKey else null
            }
        }
        val folders = if (scope.allFolders) emptySet() else scope.folderNames
        return database.favoritesQueries
            .selectFollowCheckTimes(scope.allFolders.toLong(), folders)
            .executeAsList()
            .mapNotNullTo(mutableSetOf()) {
                if (isFollowCheckDue(it.oldest_check, now, intervalHours)) it.source_key else null
            }
    }

    val distinctItemCount: Flow<Long> =
        database.favoritesQueries
            .countDistinctFavoriteItems()
            .asFlow()
            .mapToOne(Dispatchers.Default)

    fun updateCount(folder: String): Flow<Long> =
        database.favoritesQueries
            .countFavoriteItemsWithUpdates(folder)
            .asFlow()
            .mapToOne(Dispatchers.Default)

    fun updateCountNow(folder: String): Long =
        database.favoritesQueries.countFavoriteItemsWithUpdates(folder).executeAsOne()

    val itemKeys: Flow<Set<Pair<String, String>>> =
        database.favoritesQueries
            .selectFavoriteItemKeys()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map { row -> row.comic_id to row.source_key }.toSet() }
            .flowOn(Dispatchers.Default)

    fun items(folder: String, descending: Boolean = false): Flow<List<FavoriteItem>> {
        val query =
            if (descending) {
                database.favoritesQueries.selectFavoriteItemsDescending(folder)
            } else {
                database.favoritesQueries.selectFavoriteItems(folder)
            }
        return query.asItemsFlow()
    }

    fun search(folder: String, keyword: String): List<FavoriteItem> =
        database.favoritesQueries
            .searchFavoriteItems(folder, keyword, keyword, keyword, keyword)
            .executeAsList()
            .map(Favorite_item::toModel)

    fun allNow(folder: String): List<FavoriteItem> =
        database.favoritesQueries
            .selectFavoriteItems(folder)
            .executeAsList()
            .map(Favorite_item::toModel)

    fun allFoldersNow(): List<FavoriteFolder> =
        database.favoritesQueries
            .selectFavoriteFolders()
            .executeAsList()
            .map(SelectFavoriteFolders::toModel)

    fun allItemsNow(): List<FavoriteItem> =
        database.favoritesQueries
            .selectAllFavoriteItems()
            .executeAsList()
            .map(Favorite_item::toModel)

    fun foldersContaining(comicId: String, sourceKey: String): List<String> =
        database.favoritesQueries.selectFoldersContainingComic(comicId, sourceKey).executeAsList()

    fun observeFoldersContaining(comicId: String, sourceKey: String): Flow<Set<String>> =
        database.favoritesQueries
            .selectFoldersContainingComic(comicId, sourceKey)
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { it.toSet() }

    internal fun copiesOf(comicId: String, sourceKey: String): List<FavoriteItem> =
        database.favoritesQueries
            .selectFavoriteCopies(comicId, sourceKey)
            .executeAsList()
            .map(Favorite_item::toModel)

    /** Updates only copies still present after an asynchronous check; never recreates removed favorites. */
    fun updateExistingCopies(
        comicId: String,
        sourceKey: String,
        transform: (FavoriteItem) -> FavoriteItem,
    ): List<FavoriteItem> =
        database.transactionWithResult {
            driver.acquireWriteLock()
            copiesOf(comicId, sourceKey).map { item -> transform(item).also(::add) }
        }

    fun createFolder(
        name: String,
        displayOrder: Long = nextFolderOrder(),
        sourceKey: String? = null,
        sourceFolder: String? = null,
    ) {
        require(name.isNotBlank()) { "Folder name cannot be blank" }
        database.favoritesQueries.insertFavoriteFolder(name, displayOrder, sourceKey, sourceFolder)
        database.favoritesQueries.updateFavoriteFolderMetadata(displayOrder, sourceKey, sourceFolder, name)
    }

    fun renameFolder(oldName: String, newName: String) {
        require(newName.isNotBlank()) { "Folder name cannot be blank" }
        if (oldName == newName) return
        database.transaction {
            driver.acquireWriteLock()
            val folder =
                requireNotNull(database.favoritesQueries.selectFavoriteFolder(oldName).executeAsOneOrNull()) {
                    "Favorite folder does not exist"
                }
            require(database.favoritesQueries.selectFavoriteFolder(newName).executeAsOneOrNull() == null) {
                "Favorite folder already exists"
            }
            database.favoritesQueries.insertFavoriteFolder(
                name = newName,
                display_order = folder.display_order,
                source_key = folder.source_key,
                source_folder = folder.source_folder,
            )
            database.favoritesQueries.moveFavoriteItems(newName, oldName)
            database.favoritesQueries.deleteFavoriteFolder(oldName)
        }
    }

    fun deleteFolder(name: String) {
        database.transaction {
            database.favoritesQueries.deleteFavoriteItemsInFolder(name)
            database.favoritesQueries.deleteFavoriteFolder(name)
        }
    }

    fun reorderFolders(orderedFolders: List<FavoriteFolder>) {
        database.transaction {
            orderedFolders.forEachIndexed { index, folder ->
                database.favoritesQueries.updateFavoriteFolderOrder(index.toLong(), folder.name)
            }
        }
    }

    fun clear() {
        database.transaction {
            database.favoritesQueries.clearFavoriteItems()
            database.favoritesQueries.clearFavoriteFolders()
        }
    }

    fun add(item: FavoriteItem) {
        if (database.favoritesQueries.selectFavoriteFolder(item.folderName).executeAsOneOrNull() == null) {
            createFolder(item.folderName)
        }
        database.favoritesQueries.upsertFavoriteItem(
            folder_name = item.folderName,
            comic_id = item.comicId,
            source_key = item.sourceKey,
            title = item.title,
            subtitle = item.subtitle,
            author = item.author,
            tags_json = encodeStringList(item.tags),
            translated_tags = item.translatedTags,
            cover = item.cover,
            created_at = item.createdAt,
            display_order = item.displayOrder,
            last_update_time = item.lastUpdateTime,
            has_new_update = item.hasNewUpdate.toLong(),
            last_check_time = item.lastCheckTime,
            last_update_chapters = item.lastUpdateChapters?.let(::encodeStringList),
        )
    }

    fun addAt(
        item: FavoriteItem,
        position: String,
    ) {
        database.transaction {
            driver.acquireWriteLock()
            add(item)
            moveToEdge(item.folderName, item.comicId, item.sourceKey, position == "start")
        }
    }

    // Keep the dense order used by the all-folders view, including after deletions or imports.
    private fun moveToEdge(folder: String, comicId: String, sourceKey: String, atStart: Boolean) {
        val rows = database.favoritesQueries.selectFavoriteOrder(folder).executeAsList()
        val target = if (atStart) 0L else rows.lastIndex.toLong()
        var next = if (atStart) 1L else 0L
        for (row in rows) {
            val order = if (row.comic_id == comicId && row.source_key == sourceKey) target else next++
            if (order != row.display_order) {
                database.favoritesQueries.updateFavoriteOrder(order, folder, row.comic_id, row.source_key)
            }
        }
    }

    fun remove(folder: String, comicId: String, sourceKey: String) {
        database.favoritesQueries.deleteFavoriteItem(folder, comicId, sourceKey)
    }

    fun markRead(
        comicId: String,
        sourceKey: String,
        moveTo: String = "none",
    ) {
        database.transaction {
            database.favoritesQueries.markFavoriteRead(comicId, sourceKey)
            if (moveTo != "start" && moveTo != "end") return@transaction
            database.favoritesQueries.touchFavoriteRead(
                created_at = Clock.System.now().toEpochMilliseconds(),
                comic_id = comicId,
                source_key = sourceKey,
            )
            foldersContaining(comicId, sourceKey).forEach { folder ->
                moveToEdge(folder, comicId, sourceKey, moveTo == "start")
            }
        }
    }

    fun updateStatus(item: FavoriteItem) {
        database.favoritesQueries.updateFavoriteStatus(
            last_update_time = item.lastUpdateTime,
            has_new_update = item.hasNewUpdate.toLong(),
            last_check_time = item.lastCheckTime,
            folder_name = item.folderName,
            comic_id = item.comicId,
            source_key = item.sourceKey,
        )
    }

    fun reorder(folder: String, orderedItems: List<FavoriteItem>) {
        database.transaction {
            orderedItems.forEachIndexed { index, item ->
                database.favoritesQueries.updateFavoriteOrder(
                    display_order = index.toLong(),
                    folder_name = folder,
                    comic_id = item.comicId,
                    source_key = item.sourceKey,
                )
            }
        }
    }

    private fun nextFolderOrder(): Long =
        database.favoritesQueries
            .selectFavoriteFolders()
            .executeAsList()
            .maxOfOrNull { it.display_order + 1 } ?: 0
}

class LocalComicsRepository(
    private val database: VeneraDatabase,
) {
    val items: Flow<List<LocalComic>> =
        database.localComicsQueries
            .selectLocalComics()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(Local_comic::toModel) }
            .flowOn(Dispatchers.Default)

    val count: Flow<Long> =
        database.localComicsQueries
            .countLocalComics()
            .asFlow()
            .mapToOne(Dispatchers.Default)

    fun recent(limit: Long): Flow<List<LocalComic>> =
        database.localComicsQueries
            .selectRecentLocalComics(limit)
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(Local_comic::toModel) }
            .flowOn(Dispatchers.Default)

    fun allNow(): List<LocalComic> =
        database.localComicsQueries
            .selectLocalComics()
            .executeAsList()
            .map(Local_comic::toModel)

    fun recentNow(limit: Long): List<LocalComic> =
        database.localComicsQueries
            .selectRecentLocalComics(limit)
            .executeAsList()
            .map(Local_comic::toModel)

    fun countNow(): Long = database.localComicsQueries.countLocalComics().executeAsOne()

    fun search(keyword: String): List<LocalComic> =
        database.localComicsQueries
            .selectLocalComicsByTitle(keyword, keyword, keyword)
            .executeAsList()
            .map(Local_comic::toModel)

    fun get(comicId: String, sourceKey: String = "local"): LocalComic? =
        database.localComicsQueries
            .selectLocalComic(comicId, sourceKey)
            .executeAsOneOrNull()
            ?.toModel()

    fun put(item: LocalComic) {
        database.localComicsQueries.upsertLocalComic(
            comic_id = item.comicId,
            source_key = item.sourceKey,
            title = item.title,
            subtitle = item.subtitle,
            tags_json = encodeStringList(item.tags),
            directory = item.directory,
            chapters_json = item.chapters.toString(),
            cover = item.cover,
            comic_type = item.comicType.toLong(),
            downloaded_chapters_json = encodeStringList(item.downloadedChapters),
            created_at = item.createdAt,
        )
    }

    fun remove(comicId: String, sourceKey: String = "local") {
        database.localComicsQueries.deleteLocalComic(comicId, sourceKey)
    }
}

class ReadLaterRepository(
    private val database: VeneraDatabase,
) {
    val items: Flow<List<ReadLaterItem>> =
        database.readLaterQueries
            .selectReadLaterItems()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(Read_later::toModel) }
            .flowOn(Dispatchers.Default)

    val count: Flow<Long> =
        database.readLaterQueries
            .countReadLaterItems()
            .asFlow()
            .mapToOne(Dispatchers.Default)

    fun recent(limit: Long): Flow<List<ReadLaterItem>> =
        database.readLaterQueries
            .selectRecentReadLaterItems(limit)
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(Read_later::toModel) }
            .flowOn(Dispatchers.Default)

    fun contains(comicId: String, sourceKey: String): Boolean =
        database.readLaterQueries.selectReadLaterItem(comicId, sourceKey).executeAsOneOrNull() != null

    fun observeContains(comicId: String, sourceKey: String): Flow<Boolean> =
        database.readLaterQueries
            .selectReadLaterItem(comicId, sourceKey)
            .asFlow()
            .mapToOneOrNull(Dispatchers.Default)
            .map { it != null }

    fun allNow(): List<ReadLaterItem> =
        database.readLaterQueries
            .selectReadLaterItems()
            .executeAsList()
            .map(Read_later::toModel)

    fun recentNow(limit: Long): List<ReadLaterItem> =
        database.readLaterQueries
            .selectRecentReadLaterItems(limit)
            .executeAsList()
            .map(Read_later::toModel)

    fun countNow(): Long = database.readLaterQueries.countReadLaterItems().executeAsOne()

    fun put(item: ReadLaterItem) {
        database.readLaterQueries.upsertReadLaterItem(
            comic_id = item.comicId,
            source_key = item.sourceKey,
            title = item.title,
            subtitle = item.subtitle,
            cover = item.cover,
            added_at = item.addedAt,
        )
    }

    fun remove(comicId: String, sourceKey: String) {
        database.readLaterQueries.deleteReadLaterItem(comicId, sourceKey)
    }

    fun clear() {
        database.readLaterQueries.clearReadLaterItems()
    }
}

data class HomeImageFavoriteStatistics(
    val itemCount: Long = 0,
    val favoritePageCount: Int = 0,
    val entries: List<HomeImageFavoriteStatisticEntry> = emptyList(),
)

data class HomeImageFavoriteStatisticEntry(
    val label: String,
    val count: Int,
)

private data class HomeImageFavoriteStatisticsRow(
    val title: String,
    val author: String?,
    val tags: List<String>,
    val chapters: JsonArray,
)

class ImageFavoritesRepository(
    private val database: VeneraDatabase,
) {
    val items: Flow<List<ImageFavorite>> =
        database.imageFavoritesQueries
            .selectImageFavorites()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(Image_favorite::toModel) }
            .flowOn(Dispatchers.Default)

    val count: Flow<Long> =
        database.imageFavoritesQueries
            .countImageFavorites()
            .asFlow()
            .mapToOne(Dispatchers.Default)

    fun get(comicId: String, sourceKey: String): ImageFavorite? =
        database.imageFavoritesQueries
            .selectImageFavorite(comicId, sourceKey)
            .executeAsOneOrNull()
            ?.toModel()

    /** One-based page numbers, including automatically collected covers. */
    fun observeChapterPages(key: ComicKey, chapterId: String): Flow<Set<Int>> =
        database.imageFavoritesQueries
            .selectImageFavorite(key.id, key.sourceKey)
            .asFlow()
            .mapToOneOrNull(Dispatchers.Default)
            .map { it?.chapters_json }
            .distinctUntilChanged()
            .map { json ->
                if (json == null) return@map emptySet<Int>()
                buildSet {
                    for (entry in decodeJsonArray(json)) {
                        val chapter = entry as? JsonObject ?: continue
                        if (chapter.string("eid").orEmpty() != chapterId) continue
                        for (page in chapter.array("imageFavorites").orEmpty()) {
                            add((page as? JsonObject)?.int("page") ?: continue)
                        }
                    }
                }
            }.flowOn(Dispatchers.Default)

    fun allNow(): List<ImageFavorite> =
        database.imageFavoritesQueries
            .selectImageFavorites()
            .executeAsList()
            .map(Image_favorite::toModel)

    fun countNow(): Long = database.imageFavoritesQueries.countImageFavorites().executeAsOne()

    fun homeStatistics(displayType: Int): Flow<HomeImageFavoriteStatistics> =
        homeStatisticsQuery(displayType)
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.toHomeStatistics(displayType) }
            .flowOn(Dispatchers.Default)

    fun homeStatisticsNow(displayType: Int): HomeImageFavoriteStatistics =
        homeStatisticsQuery(displayType).executeAsList().toHomeStatistics(displayType)

    private fun homeStatisticsQuery(displayType: Int) =
        database.imageFavoritesQueries.selectImageFavoriteHomeStatistics { title, author, tagsJson, chaptersJson ->
            HomeImageFavoriteStatisticsRow(
                title = title,
                author = author,
                tags = if (displayType == 1 || displayType == 2) emptyList() else decodeStringList(tagsJson),
                chapters = decodeJsonArray(chaptersJson),
            )
        }

    fun put(item: ImageFavorite) {
        database.imageFavoritesQueries.upsertImageFavorite(
            comic_id = item.comicId,
            source_key = item.sourceKey,
            title = item.title,
            subtitle = item.subtitle,
            author = item.author,
            tags_json = encodeStringList(item.tags),
            translated_tags = item.translatedTags,
            created_at = item.createdAt,
            max_page = item.maxPage?.toLong(),
            chapters_json = item.chapters.toString(),
            other_json = item.other.toString(),
        )
    }

    fun remove(comicId: String, sourceKey: String) {
        database.imageFavoritesQueries.deleteImageFavorite(comicId, sourceKey)
    }

    fun clear() {
        database.imageFavoritesQueries.clearImageFavorites()
    }
}

private fun List<HomeImageFavoriteStatisticsRow>.toHomeStatistics(displayType: Int): HomeImageFavoriteStatistics {
    val pageCounts = map(HomeImageFavoriteStatisticsRow::favoritePageCount)
    val statistics =
        when (displayType) {
            1 -> {
                mapNotNull(HomeImageFavoriteStatisticsRow::author)
                    .filter(String::isNotBlank)
                    .groupingBy(String::lowercase)
                    .eachCount()
            }

            2 -> {
                mapIndexed { index, row -> row.title to pageCounts[index] }.toMap()
            }

            else -> {
                flatMap(HomeImageFavoriteStatisticsRow::tags).groupingBy(String::lowercase).eachCount()
            }
        }
    return HomeImageFavoriteStatistics(
        itemCount = size.toLong(),
        favoritePageCount = pageCounts.sum(),
        entries =
            statistics.entries
                .sortedByDescending { entry -> entry.value }
                .take(HOME_IMAGE_FAVORITE_STATISTIC_LIMIT)
                .map { entry -> HomeImageFavoriteStatisticEntry(entry.key, entry.value) },
    )
}

private fun HomeImageFavoriteStatisticsRow.favoritePageCount(): Int =
    chapters.sumOf { chapterElement ->
        val chapter = chapterElement as? JsonObject ?: return@sumOf 0
        (chapter["imageFavorites"] as? JsonArray)?.size ?: 0
    }

private const val HOME_IMAGE_FAVORITE_STATISTIC_LIMIT = 8

class DownloadsRepository(
    private val database: VeneraDatabase,
) {
    val items: Flow<List<DownloadTask>> =
        database.downloadsQueries
            .selectDownloadTasks()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(Download_task::toModel) }
            .flowOn(Dispatchers.Default)

    fun get(taskId: String): DownloadTask? =
        database.downloadsQueries
            .selectDownloadTask(taskId)
            .executeAsOneOrNull()
            ?.toModel()

    fun allNow(): List<DownloadTask> =
        database.downloadsQueries.selectDownloadTasks().executeAsList().map(
            Download_task::toModel,
        )

    fun pauseInterrupted(updatedAt: Long) {
        database.downloadsQueries.pauseInterruptedDownloadTasks(updatedAt)
    }

    fun put(task: DownloadTask) {
        database.downloadsQueries.upsertDownloadTask(
            task_id = task.taskId,
            comic_id = task.comicId,
            source_key = task.sourceKey,
            title = task.title,
            cover = task.cover,
            chapters_json = encodeStringList(task.chapters),
            state = task.state.name.lowercase(),
            completed_items = task.completedItems,
            total_items = task.totalItems,
            error_message = task.errorMessage,
            directory = task.directory,
            created_at = task.createdAt,
            updated_at = task.updatedAt,
        )
    }

    fun remove(taskId: String) {
        database.downloadsQueries.deleteDownloadTask(taskId)
    }

    fun clearFinished() {
        database.downloadsQueries.clearFinishedDownloadTasks()
    }
}

data class StoredComicSource(
    val key: String,
    val name: String,
    val version: String,
    val fileName: String,
    val enabled: Boolean,
    val codeHash: String,
    val updatedAt: Long,
)

@Serializable
data class SourceDataEntry(
    val sourceKey: String,
    val key: String,
    val valueJson: String,
)

class SourceStateRepository(
    private val database: VeneraDatabase,
) {
    private val mutableChanges = MutableStateFlow(0L)
    val changes: StateFlow<Long> = mutableChanges.asStateFlow()

    val sources: Flow<List<StoredComicSource>> =
        database.sourcesQueries
            .selectComicSources()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(Comic_source::toModel) }
            .flowOn(Dispatchers.Default)

    fun all(): List<StoredComicSource> =
        database.sourcesQueries.selectComicSources().executeAsList().map(
            Comic_source::toModel,
        )

    fun put(source: StoredComicSource) {
        writeSource(source)
        notifyChanged()
    }

    /** Commits source metadata and provisional init() writes as one database transaction. */
    internal fun commitSourceChange(source: StoredComicSource, data: Map<String, String?>) {
        database.transaction {
            writeSource(source)
            data.forEach { (key, value) ->
                if (value == null) {
                    database.sourcesQueries.deleteSourceData(source.key, key)
                } else {
                    database.sourcesQueries.upsertSourceData(source.key, key, value)
                }
            }
        }
        notifyChanged()
    }

    private fun writeSource(source: StoredComicSource) {
        database.sourcesQueries.insertComicSource(
            source_key = source.key,
            name = source.name,
            version = source.version,
            file_name = source.fileName,
            enabled = source.enabled.toLong(),
            code_hash = source.codeHash,
            updated_at = source.updatedAt,
        )
        database.sourcesQueries.updateComicSource(
            name = source.name,
            version = source.version,
            file_name = source.fileName,
            enabled = source.enabled.toLong(),
            code_hash = source.codeHash,
            updated_at = source.updatedAt,
            source_key = source.key,
        )
    }

    fun setEnabled(key: String, enabled: Boolean) {
        database.sourcesQueries.setComicSourceEnabled(enabled.toLong(), key)
        notifyChanged()
    }

    fun remove(key: String) {
        database.transaction {
            database.sourcesQueries.deleteAllSourceData(key)
            database.sourcesQueries.deleteComicSource(key)
        }
        notifyChanged()
    }

    fun getData(sourceKey: String, key: String): String? =
        database.sourcesQueries.selectSourceData(sourceKey, key).executeAsOneOrNull()

    fun putData(sourceKey: String, key: String, valueJson: String) {
        database.sourcesQueries.upsertSourceData(sourceKey, key, valueJson)
        notifyChanged()
    }

    fun allData(): List<SourceDataEntry> =
        database.sourcesQueries.selectAllSourceData().executeAsList().map { row ->
            SourceDataEntry(row.source_key, row.data_key, row.value_json)
        }

    fun replaceData(entries: List<SourceDataEntry>) {
        database.transaction {
            database.sourcesQueries.clearSourceData()
            entries.forEach { entry ->
                if (database.sourcesQueries.selectComicSource(entry.sourceKey).executeAsOneOrNull() != null) {
                    database.sourcesQueries.upsertSourceData(entry.sourceKey, entry.key, entry.valueJson)
                }
            }
        }
        notifyChanged()
    }

    fun deleteData(sourceKey: String, key: String) {
        database.sourcesQueries.deleteSourceData(sourceKey, key)
        notifyChanged()
    }

    private fun notifyChanged() {
        mutableChanges.value += 1
    }
}

data class CacheEntry(
    val key: String,
    val directory: String,
    val fileName: String,
    val expiresAt: Long,
    val type: String?,
    val sizeBytes: Long,
    val lastAccessAt: Long,
)

/** Keep equal to the TTL ImageRepository stamps on a fresh entry. */
internal const val CACHE_ENTRY_SLIDING_TTL_MILLIS = 30L * 24L * 60L * 60L * 1_000L

class CacheEntryRepository(
    private val database: VeneraDatabase,
) {
    fun get(key: String): CacheEntry? =
        database.cacheQueries
            .selectCacheEntry(key)
            .executeAsOneOrNull()
            ?.toModel()

    fun allOldestFirst(): List<CacheEntry> =
        database.cacheQueries
            .selectCacheEntriesOldestFirst()
            .executeAsList()
            .map(Cache_entry::toModel)

    fun totalSize(): Long = database.cacheQueries.sumCacheSize().executeAsOne()

    fun put(entry: CacheEntry) {
        database.cacheQueries.upsertCacheEntry(
            cache_key = entry.key,
            directory = entry.directory,
            file_name = entry.fileName,
            expires_at = entry.expiresAt,
            type = entry.type,
            size_bytes = entry.sizeBytes,
            last_access_at = entry.lastAccessAt,
        )
    }

    /** Records an access and slides the expiry out to [timestamp] plus the cache TTL; it never shortens it. */
    fun touch(key: String, timestamp: Long) {
        database.cacheQueries.touchCacheEntry(timestamp, timestamp + CACHE_ENTRY_SLIDING_TTL_MILLIS, key)
    }

    fun remove(key: String) {
        database.cacheQueries.deleteCacheEntry(key)
    }

    fun clear() {
        database.cacheQueries.clearCacheEntries()
    }
}

private fun History.toModel() =
    HistoryItem(
        comicId = comic_id,
        sourceKey = source_key,
        title = title,
        subtitle = subtitle,
        cover = cover,
        updatedAt = updated_at,
        chapterIndex = chapter_index.toInt(),
        pageIndex = page_index.toInt(),
        chapterId = chapter_id,
        readChapterIds = decodeStringSet(read_chapter_ids_json),
        maxPage = max_page?.toInt(),
        chapterGroup = chapter_group?.toInt(),
    )

private fun SelectFavoriteFolders.toModel() =
    FavoriteFolder(
        name = name,
        displayOrder = display_order,
        itemCount = item_count,
        sourceKey = source_key,
        sourceFolder = source_folder,
    )

private fun Favorite_item.toModel() =
    FavoriteItem(
        folderName = folder_name,
        comicId = comic_id,
        sourceKey = source_key,
        title = title,
        subtitle = subtitle,
        author = author,
        tags = decodeStringList(tags_json),
        translatedTags = translated_tags,
        cover = cover,
        createdAt = created_at,
        displayOrder = display_order,
        lastUpdateTime = last_update_time,
        hasNewUpdate = has_new_update != 0L,
        lastCheckTime = last_check_time,
        lastUpdateChapters = last_update_chapters?.let(::decodeStringList),
    )

private fun Local_comic.toModel() =
    LocalComic(
        comicId = comic_id,
        sourceKey = source_key,
        title = title,
        subtitle = subtitle,
        tags = decodeStringList(tags_json),
        directory = directory,
        chapters = decodeJsonObject(chapters_json),
        cover = cover,
        comicType = comic_type.toInt(),
        downloadedChapters = decodeStringList(downloaded_chapters_json),
        createdAt = created_at,
    )

private fun Read_later.toModel() =
    ReadLaterItem(
        comicId = comic_id,
        sourceKey = source_key,
        title = title,
        subtitle = subtitle,
        cover = cover,
        addedAt = added_at,
    )

private fun Image_favorite.toModel() =
    ImageFavorite(
        comicId = comic_id,
        sourceKey = source_key,
        title = title,
        subtitle = subtitle,
        author = author,
        tags = decodeStringList(tags_json),
        translatedTags = translated_tags,
        createdAt = created_at,
        maxPage = max_page?.toInt(),
        chapters = decodeJsonArray(chapters_json),
        other = decodeJsonObject(other_json),
    )

private fun Download_task.toModel() =
    DownloadTask(
        taskId = task_id,
        comicId = comic_id,
        sourceKey = source_key,
        title = title,
        cover = cover,
        chapters = decodeStringList(chapters_json),
        state = DownloadState.entries.firstOrNull { it.name.equals(state, ignoreCase = true) } ?: DownloadState.Failed,
        completedItems = completed_items,
        totalItems = total_items,
        errorMessage = error_message,
        directory = directory,
        createdAt = created_at,
        updatedAt = updated_at,
    )

private fun Comic_source.toModel() =
    StoredComicSource(
        key = source_key,
        name = name,
        version = version,
        fileName = file_name,
        enabled = enabled != 0L,
        codeHash = code_hash,
        updatedAt = updated_at,
    )

private fun Cache_entry.toModel() =
    CacheEntry(
        key = cache_key,
        directory = directory,
        fileName = file_name,
        expiresAt = expires_at,
        type = type,
        sizeBytes = size_bytes,
        lastAccessAt = last_access_at,
    )

private val stringListSerializer = ListSerializer(String.serializer())
private val stringSetSerializer = SetSerializer(String.serializer())

private fun encodeStringList(values: List<String>): String = AppJson.encodeToString(stringListSerializer, values)

private fun decodeStringList(value: String): List<String> =
    runCatching {
        AppJson.decodeFromString(stringListSerializer, value)
    }.onFailure {
        AppLogger.warning("Database", "Failed to decode string list")
    }.getOrDefault(emptyList())

private fun encodeStringSet(values: Set<String>): String = AppJson.encodeToString(stringSetSerializer, values)

private fun decodeStringSet(value: String): Set<String> =
    runCatching {
        AppJson.decodeFromString(stringSetSerializer, value)
    }.onFailure {
        AppLogger.warning("Database", "Failed to decode string set")
    }.getOrDefault(emptySet())

private fun decodeJsonObject(value: String): JsonObject =
    runCatching {
        AppJson.parseToJsonElement(value) as JsonObject
    }.getOrDefault(JsonObject(emptyMap()))

private fun decodeJsonArray(value: String): JsonArray =
    runCatching {
        AppJson.parseToJsonElement(value) as JsonArray
    }.getOrDefault(JsonArray(emptyList()))

private fun Boolean.toLong(): Long = if (this) 1L else 0L
