package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DatabaseRepositoriesTest {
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
