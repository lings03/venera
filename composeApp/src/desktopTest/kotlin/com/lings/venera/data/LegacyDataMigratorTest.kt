package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.DownloadState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LegacyDataMigratorTest {
    @Test
    fun preparesSettingsAndSourcesFromLegacyApplicationDirectory() =
        runBlocking {
            val root = Files.createTempDirectory("venera-legacy-files-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val current = root / "current"
            val legacy = root / "io.github.haukuen" / "venera"
            try {
                fileSystem.createDirectories(legacy / "comic_source")
                fileSystem.write(legacy / "appdata.json") { writeUtf8("{\"settings\":{}}") }
                fileSystem.write(legacy / "local_path") { writeUtf8("C:/Comics") }
                fileSystem.write(legacy / "comic_source" / "source.js") { writeUtf8("class Source {}") }
                fileSystem.write(legacy / "comic_source" / "source.data") { writeUtf8("{\"token\":1}") }

                LegacyFiles.prepare(
                    fileSystem,
                    com.lings.venera.platform.AppPaths(
                        dataDirectory = current,
                        cacheDirectory = root / "cache",
                        legacyDataDirectories = listOf(legacy),
                    ),
                )

                assertEquals("{\"settings\":{}}", fileSystem.read(current / "appdata.json") { readUtf8() })
                assertEquals("C:/Comics", fileSystem.read(current / "local_path") { readUtf8() })
                assertTrue(fileSystem.exists(current / "comic_source" / "source.js"))
                assertTrue(fileSystem.exists(current / "comic_source" / "source.data"))
            } finally {
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun migratesLegacyPendingDownloads() =
        runBlocking {
            val root = Files.createTempDirectory("venera-download-migration-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            fileSystem.write(root / "downloading_tasks.json") {
                writeUtf8(
                    """
                    [{
                      "type":"ImagesDownloadTask",
                      "source":"custom_source",
                      "comicId":"comic-download",
                      "comic":{"title":"Pending Comic","cover":"cover-key"},
                      "chapters":null,
                      "path":"C:/downloads/Pending Comic",
                      "downloadedCount":3,
                      "totalCount":10
                    }]
                    """.trimIndent(),
                )
            }
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        JdbcSqliteDriver.IN_MEMORY,
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                val report =
                    LegacyDataMigrator(
                        fileSystem = fileSystem,
                        paths =
                            com.lings.venera.platform
                                .AppPaths(root, root / "cache"),
                        appDatabase = database,
                        sourceKeys = listOf("custom_source"),
                    ).migrate()
                assertEquals(1, report.importedItems)
                assertTrue(report.failedStores.isEmpty())
                val task = database.downloads.allNow().single()
                assertEquals("comic-download", task.comicId)
                assertEquals("custom_source", task.sourceKey)
                assertEquals("Pending Comic", task.title)
                assertEquals(DownloadState.Paused, task.state)
                assertTrue(task.chapters.isEmpty())
                assertEquals(3, task.completedItems)
                assertEquals(10, task.totalItems)

                val second =
                    LegacyDataMigrator(
                        fileSystem = fileSystem,
                        paths =
                            com.lings.venera.platform
                                .AppPaths(root, root / "cache"),
                        appDatabase = database,
                        sourceKeys = listOf("custom_source"),
                    ).migrate()
                assertEquals(0, second.importedItems)
                assertEquals(1, database.downloads.allNow().size)
            } finally {
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun retriesFailedStoresAndRepairsDeferredSourceKeys() =
        runBlocking {
            val root = Files.createTempDirectory("venera-migration-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val historyPath = root / "history.db"
            val readLaterPath = root / "read_later.db"
            createHistoryDatabase(historyPath.toString(), dartStringHash("custom_source"))
            createBrokenReadLaterDatabase(readLaterPath.toString())
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        JdbcSqliteDriver.IN_MEMORY,
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                val first =
                    LegacyDataMigrator(
                        fileSystem = fileSystem,
                        paths =
                            com.lings.venera.platform
                                .AppPaths(root, root / "cache"),
                        appDatabase = database,
                        sourceKeys = emptyList(),
                    ).migrate()
                assertEquals(1, first.importedItems)
                assertEquals(listOf("read_later.db"), first.failedStores)
                assertNotNull(database.history.get("comic-1", "legacy:${dartStringHash("custom_source")}"))

                repairReadLaterDatabase(readLaterPath.toString())
                val second =
                    LegacyDataMigrator(
                        fileSystem = fileSystem,
                        paths =
                            com.lings.venera.platform
                                .AppPaths(root, root / "cache"),
                        appDatabase = database,
                        sourceKeys = listOf("custom_source"),
                    ).migrate()
                assertEquals(1, second.importedItems)
                assertTrue(second.failedStores.isEmpty())
                assertNotNull(database.history.get("comic-1", "custom_source"))
                assertEquals(
                    "comic-2",
                    database.readLater.items
                        .first()
                        .single()
                        .comicId,
                )
            } finally {
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }
}

private fun createHistoryDatabase(
    path: String,
    sourceHash: Int,
) {
    JdbcSqliteDriver("jdbc:sqlite:$path").use { driver ->
        driver.execute(
            null,
            """
            CREATE TABLE history(
                id TEXT, title TEXT, subtitle TEXT, cover TEXT, time INTEGER, type INTEGER,
                ep INTEGER, page INTEGER, readEpisode TEXT, max_page INTEGER, chapter_group INTEGER
            )
            """.trimIndent(),
            0,
        )
        driver.execute(
            null,
            "INSERT INTO history VALUES('comic-1','Title',NULL,'cover',1,$sourceHash,1,1,'chapter-1',2,NULL)",
            0,
        )
    }
}

private fun createBrokenReadLaterDatabase(path: String) {
    JdbcSqliteDriver("jdbc:sqlite:$path").use { driver ->
        driver.execute(null, "CREATE TABLE unrelated(value TEXT)", 0)
    }
}

private fun repairReadLaterDatabase(path: String) {
    JdbcSqliteDriver("jdbc:sqlite:$path").use { driver ->
        driver.execute(
            null,
            "CREATE TABLE read_later(id TEXT, title TEXT, subtitle TEXT, cover TEXT, source_key TEXT, added_time INTEGER)",
            0,
        )
        driver.execute(
            null,
            "INSERT INTO read_later VALUES('comic-2','Later',NULL,'cover','custom_source',2)",
            0,
        )
    }
}
