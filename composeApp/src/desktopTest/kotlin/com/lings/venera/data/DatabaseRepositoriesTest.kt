package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppJson
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicKey
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.ImageFavorite
import com.lings.venera.model.ReadLaterItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.jsonArray
import java.nio.file.Files
import java.sql.DriverManager
import java.sql.SQLException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DatabaseRepositoriesTest {
    @Test
    fun followUpdatesReserveTheWriterBeforeReadingFavoriteCopies() {
        val file = Files.createTempFile("venera-follow-wal", ".db")
        val url = "jdbc:sqlite:$file"
        try {
            AppDatabase(JdbcSqliteDriver(url, schema = VeneraDatabaseSchema)).use { db ->
                val favorite = FavoriteItem("A", "id", "source", "Title", "cover", createdAt = 1, displayOrder = 0)
                db.favorites.add(favorite)
                db.favorites.add(favorite.copy(folderName = "B"))
                DriverManager.getConnection(url).use { other ->
                    other.createStatement().use { statement ->
                        // Probe the read/write gap synchronously, without sleeps or a second thread.
                        statement.execute("PRAGMA busy_timeout = 0")
                        val write = "INSERT OR REPLACE INTO metadata(key, value) VALUES ('probe', '1')"
                        var blocked = false
                        db.favorites.updateExistingCopies("id", "source") { item ->
                            if (item.folderName == "A") {
                                try {
                                    statement.executeUpdate(write)
                                } catch (failure: SQLException) {
                                    if (failure.errorCode != 5) throw failure // SQLITE_BUSY
                                    blocked = true
                                }
                            }
                            item.copy(hasNewUpdate = true)
                        }
                        assertTrue(blocked, "Another connection must not commit between the read and write")
                        assertEquals(1, statement.executeUpdate(write), "The writer must be released after commit")
                    }
                }
                assertEquals(
                    listOf("A", "B"),
                    db.favorites
                        .allItemsNow()
                        .filter { it.hasNewUpdate }
                        .map { it.folderName },
                )
            }
        } finally {
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun readerFavoritePagesRespectComicSourceChapterAndRemoval() =
        runBlocking {
            AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)).use { database ->
                val repository = database.imageFavorites
                val key = ComicKey("id", "source")
                val chapters =
                    AppJson
                        .parseToJsonElement(
                            """
                            [
                                {"eid":"first","imageFavorites":[{"page":1,"isAutoFavorite":true},{"page":"3"}]},
                                {"eid":"second","imageFavorites":[{"page":2}]},
                                {"eid":"","imageFavorites":[{"page":4}]}
                            ]
                            """.trimIndent(),
                        ).jsonArray
                val item = ImageFavorite("id", "source", "Title", createdAt = 1, chapters = chapters)
                repository.put(item.copy(sourceKey = "local"))
                assertEquals(setOf(4), repository.observeChapterPages(ComicKey("id", "local"), "").first())
                assertTrue(repository.observeChapterPages(key, "first").first().isEmpty())
                repository.put(item)
                val emissions =
                    withTimeout(5_000) {
                        repository
                            .observeChapterPages(key, "first")
                            .take(2)
                            .onEach { pages ->
                                if (pages.isNotEmpty()) repository.remove(key.id, key.sourceKey)
                            }.toList()
                    }
                assertEquals(listOf(setOf(1, 3), emptySet()), emissions)
            }
        }

    @Test
    fun comicStateAndHistoryCleanupRespectBothIdAndSource() =
        runBlocking {
            AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)).use { database ->
                val history = HistoryItem("id", "source", "Title", "cover", updatedAt = 1, readChapterIds = setOf("c1"))
                database.history.put(history)
                database.history.put(history.copy(sourceKey = "other"))
                database.history.put(history.copy(comicId = "another"))
                database.readLater.put(ReadLaterItem("id", "other", "Title", "cover", addedAt = 1))
                val favorite = FavoriteItem("A", "id", "source", "Title", "cover", createdAt = 1, displayOrder = 0)
                database.favorites.add(favorite)
                database.favorites.add(favorite.copy(folderName = "B"))
                database.favorites.add(favorite.copy(folderName = "C", sourceKey = "other", comicId = "another"))

                assertEquals(history, database.history.observe("id", "source").first())
                assertFalse(database.readLater.observeContains("id", "source").first())
                assertTrue(database.readLater.observeContains("id", "other").first())
                assertEquals(setOf("A", "B"), database.favorites.observeFoldersContaining("id", "source").first())
                database.history.clearUnfavorited()
                assertEquals(listOf(history), database.history.allNow())
                assertNull(database.history.observe("id", "other").first())
                val details = ComicDetails("id", "source", "New title", "updated", subtitle = "author")
                database.history.refreshMetadata(history.key, details)
                assertEquals(
                    history.copy(title = "New title", cover = "updated", subtitle = "author"),
                    database.history.observe("id", "source").first(),
                )
            }
        }

    @Test
    fun edgeMovesKeepDenseOrderingAndDoNotMoveMatchingIdsFromOtherSources() {
        AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)).use { database ->
            val favorites = database.favorites
            val first = FavoriteItem("A", "one", "s", "Title", "cover", createdAt = 1, displayOrder = 3)
            val other = first.copy(sourceKey = "other", displayOrder = 7)
            val last = first.copy(comicId = "two", displayOrder = 10)
            listOf(first, other, last, first.copy(folderName = "B"), last.copy(folderName = "B"))
                .forEach(favorites::add)

            fun assertOrder(folder: String, vararg expected: FavoriteItem) {
                val rows = favorites.allNow(folder)
                assertEquals(expected.map { it.key }, rows.map { it.key })
                assertEquals(rows.indices.map(Int::toLong), rows.map { it.displayOrder })
            }

            favorites.addAt(first, "end")
            assertOrder("A", other, last, first)
            favorites.addAt(last, "start")
            assertOrder("A", last, other, first)
            favorites.markRead("one", "s", "start")
            assertOrder("A", first, last, other)
            assertOrder("B", first, last)
            favorites.markRead("one", "s", "end")
            assertOrder("A", last, other, first)
            assertOrder("B", last, first)
        }
    }

    @Test
    fun favoriteSummaryQueriesDoNotDuplicateComicsAcrossFolders() =
        runBlocking {
            AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)).use { database ->
                listOf("First", "Second").forEach(database.favorites::createFolder)
                database.favorites.add(
                    FavoriteItem(
                        folderName = "First",
                        comicId = "shared",
                        sourceKey = "source",
                        title = "Shared",
                        cover = "cover",
                        createdAt = 1,
                        displayOrder = 1,
                    ),
                )
                database.favorites.add(
                    FavoriteItem(
                        folderName = "Second",
                        comicId = "shared",
                        sourceKey = "source",
                        title = "Shared",
                        cover = "cover",
                        createdAt = 1,
                        displayOrder = 1,
                    ),
                )
                database.favorites.add(
                    FavoriteItem(
                        folderName = "Second",
                        comicId = "unique",
                        sourceKey = "source",
                        title = "Unique",
                        cover = "cover",
                        createdAt = 2,
                        displayOrder = 2,
                    ),
                )
                listOf("shared", "unique", "unrelated").forEachIndexed { index, comicId ->
                    database.history.put(
                        HistoryItem(
                            comicId = comicId,
                            sourceKey = "source",
                            title = comicId,
                            cover = "cover",
                            updatedAt = index.toLong(),
                        ),
                    )
                }

                assertEquals(2, database.favorites.distinctItemCount.first())
                assertEquals(
                    setOf("shared" to "source", "unique" to "source"),
                    database.favorites.itemKeys.first(),
                )
                assertEquals(
                    listOf("shared"),
                    database.history
                        .forFavorites("First")
                        .first()
                        .map(HistoryItem::comicId),
                )
                assertEquals(
                    setOf("shared", "unique"),
                    database.history
                        .forFavorites(null)
                        .first()
                        .map(HistoryItem::comicId)
                        .toSet(),
                )
            }
        }

    @Test
    fun destructiveOperationsDoNotDependOnForeignKeyCascades() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)
        AppDatabase(driver).use { database ->
            driver.execute(null, "PRAGMA foreign_keys = OFF", 0)
            database.favorites.createFolder("Old")
            database.favorites.add(
                FavoriteItem(
                    folderName = "Old",
                    comicId = "comic",
                    sourceKey = "source",
                    title = "Comic",
                    cover = "cover",
                    createdAt = 1,
                    displayOrder = 0,
                ),
            )

            database.favorites.renameFolder("Old", "New")
            assertEquals(
                "New",
                database.favorites
                    .allItemsNow()
                    .single()
                    .folderName,
            )
            assertFalse(database.favorites.allFoldersNow().any { folder -> folder.name == "Old" })

            database.favorites.deleteFolder("New")
            assertTrue(database.favorites.allItemsNow().isEmpty())

            database.favorites.createFolder("Clear")
            database.favorites.add(
                FavoriteItem(
                    folderName = "Clear",
                    comicId = "clear-comic",
                    sourceKey = "source",
                    title = "Clear Comic",
                    cover = "cover",
                    createdAt = 1,
                    displayOrder = 0,
                ),
            )
            database.favorites.clear()
            assertTrue(database.favorites.allItemsNow().isEmpty())

            database.sources.put(
                StoredComicSource(
                    key = "source",
                    name = "Source",
                    version = "1",
                    fileName = "source.js",
                    enabled = true,
                    codeHash = "hash",
                    updatedAt = 1,
                ),
            )
            database.sources.putData("source", "key", "{}")
            database.sources.remove("source")
            assertTrue(database.sources.allData().isEmpty())
        }
    }

    @Test
    fun movingFavoriteAfterReadAlsoRefreshesItsTimeSortValue() {
        AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)).use { database ->
            database.favorites.createFolder("Folder")
            database.favorites.add(
                FavoriteItem(
                    folderName = "Folder",
                    comicId = "comic",
                    sourceKey = "source",
                    title = "Comic",
                    cover = "cover",
                    createdAt = 1,
                    displayOrder = 1,
                    hasNewUpdate = true,
                ),
            )

            database.favorites.markRead("comic", "source", moveTo = "start")

            val updated = database.favorites.allNow("Folder").single()
            assertTrue(updated.createdAt > 1)
            assertEquals(0, updated.displayOrder)
            assertEquals(false, updated.hasNewUpdate)
        }
    }

    @Test
    fun historyFlowDoesNotDropOlderEntries() =
        runBlocking {
            AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)).use { database ->
                repeat(520) { index ->
                    database.history.put(
                        HistoryItem(
                            comicId = "comic-$index",
                            sourceKey = "source",
                            title = "Comic $index",
                            cover = "cover",
                            updatedAt = index.toLong(),
                        ),
                    )
                }

                assertEquals(
                    520,
                    database.history.items
                        .first()
                        .size,
                )
            }
        }
}
