package com.lings.venera.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(kotlin.io.path.ExperimentalPathApi::class)
class DatabaseMigrationTest {
    private val directory: Path = Files.createTempDirectory("venera-db-migration")

    @AfterTest
    fun cleanUp() {
        directory.deleteRecursively()
    }

    @Test
    fun versionOneDatabaseIsMigratedAndKeepsItsData() {
        val path = versionOneDatabase(userVersion = 1)
        assertMigratedWithData(path)
    }

    @Test
    fun unversionedDatabaseWithTablesIsTreatedAsVersionOne() {
        // Tables exist but PRAGMA user_version is 0: creating them again would fail.
        val path = versionOneDatabase(userVersion = 0)
        assertMigratedWithData(path)
    }

    @Test
    fun unversionedCurrentSchemaIsOnlyStamped() {
        val path = directory.resolve("current.db")
        JdbcSqliteDriver("jdbc:sqlite:$path", schema = VeneraDatabaseSchema).close()
        JdbcSqliteDriver("jdbc:sqlite:$path").use { driver -> driver.execute(null, "PRAGMA user_version = 0", 0) }

        open(path).use { database ->
            assertEquals(VeneraDatabaseSchema.version, database.sqlDriver.userVersion())
            assertTrue(database.favorites.allItemsNow().isEmpty())
        }
    }

    @Test
    fun emptyDatabaseIsCreatedAtTheCurrentVersion() {
        val path = directory.resolve("new.db")
        open(path).use { database ->
            assertEquals(VeneraDatabaseSchema.version, database.sqlDriver.userVersion())
            assertTrue("last_update_chapters" in database.sqlDriver.favoriteColumns())
            assertTrue(database.sqlDriver.columns("reading_stat").isNotEmpty())
        }
    }

    @Test
    fun versionTwoDatabaseGainsReadingStatisticsAndKeepsItsData() {
        val path = versionTwoDatabase(userVersion = 2)
        assertVersionTwoMigrated(path)
    }

    @Test
    fun unversionedVersionTwoDatabaseIsTreatedAsVersionTwo() {
        val path = versionTwoDatabase(userVersion = 0)
        JdbcSqliteDriver("jdbc:sqlite:$path").use { driver ->
            assertEquals(2L, driver.detectUnversionedSchemaVersion())
        }
        assertVersionTwoMigrated(path)
    }

    @Test
    fun unversionedDetectionRecognisesEveryReleasedSchema() {
        for (version in 1..2) {
            val path = directory.resolve("detect-$version.db")
            Files.copy(schemaSnapshot(version), path, StandardCopyOption.REPLACE_EXISTING)
            JdbcSqliteDriver("jdbc:sqlite:$path").use { driver ->
                assertEquals(version.toLong(), driver.detectUnversionedSchemaVersion())
            }
        }
        val current = directory.resolve("detect-current.db")
        JdbcSqliteDriver("jdbc:sqlite:$current", schema = VeneraDatabaseSchema).use { driver ->
            assertEquals(VeneraDatabaseSchema.version, driver.detectUnversionedSchemaVersion())
        }
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            assertNull(driver.detectUnversionedSchemaVersion())
        }
    }

    private fun assertVersionTwoMigrated(path: Path) {
        open(path).use { database ->
            assertEquals(VeneraDatabaseSchema.version, database.sqlDriver.userVersion())
            assertEquals(
                listOf("c1"),
                database.favorites
                    .allItemsNow()
                    .single()
                    .lastUpdateChapters,
            )
            database.readingStats.add(
                listOf(
                    ReadingStatEntry("2026-11-15", "comic-1", "source", "Title", durationMs = 1_000, lastReadTime = 1),
                ),
            )
        }
        open(path).use { database ->
            assertEquals(
                1_000L,
                database.readingStats
                    .allNow()
                    .single()
                    .durationMs,
            )
        }
    }

    /** A copy of the released v2 schema snapshot with a favorite that uses the v2 column. */
    private fun versionTwoDatabase(userVersion: Int): Path {
        val path = directory.resolve("v2.db")
        Files.copy(schemaSnapshot(2), path, StandardCopyOption.REPLACE_EXISTING)
        JdbcSqliteDriver("jdbc:sqlite:$path").use { driver ->
            assertTrue(driver.columns("reading_stat").isEmpty())
            driver.execute(
                null,
                "INSERT INTO favorite_folder(name, display_order, source_key, source_folder) " +
                    "VALUES ('Followed', 0, NULL, NULL)",
                0,
            )
            driver.execute(
                null,
                """
                INSERT INTO favorite_item(
                    folder_name, comic_id, source_key, title, subtitle, author, tags_json, translated_tags,
                    cover, created_at, display_order, last_update_time, has_new_update, last_check_time,
                    last_update_chapters
                ) VALUES (
                    'Followed', 'comic-1', 'source', 'Title', NULL, 'Author', '[]', NULL,
                    'cover', 1, 0, NULL, 0, 0, '["c1"]'
                )
                """.trimIndent(),
                0,
            )
            driver.execute(null, "PRAGMA user_version = $userVersion", 0)
        }
        return path
    }

    private fun assertMigratedWithData(path: Path) {
        open(path).use { database ->
            assertEquals(VeneraDatabaseSchema.version, database.sqlDriver.userVersion())
            val item = database.favorites.allItemsNow().single()
            assertEquals("comic-1", item.comicId)
            assertEquals("Title", item.title)
            assertEquals(listOf("tag:a"), item.tags)
            assertEquals("2026-11-01", item.lastUpdateTime)
            assertTrue(item.hasNewUpdate)
            assertEquals(1234L, item.lastCheckTime)
            assertNull(item.lastUpdateChapters)
            assertEquals(listOf("Followed"), database.favorites.allFoldersNow().map { it.name })
            assertEquals(1L, database.sqlDriver.count("history"))

            database.favorites.add(item.copy(lastUpdateChapters = listOf("c1", "c2")))
        }
        // Reopening a migrated file is a no-op and keeps the new column.
        open(path).use { database ->
            assertEquals(
                listOf("c1", "c2"),
                database.favorites
                    .allItemsNow()
                    .single()
                    .lastUpdateChapters,
            )
        }
    }

    private fun open(path: Path) = AppDatabase(JdbcSqliteDriver("jdbc:sqlite:$path", schema = VeneraDatabaseSchema))

    /** A copy of the released v1 schema snapshot, filled the way an older build would have. */
    private fun versionOneDatabase(userVersion: Int): Path {
        val path = directory.resolve("v1.db")
        Files.copy(schemaSnapshot(1), path, StandardCopyOption.REPLACE_EXISTING)
        JdbcSqliteDriver("jdbc:sqlite:$path").use { driver ->
            assertTrue("last_update_chapters" !in driver.favoriteColumns())
            driver.execute(
                null,
                "INSERT INTO favorite_folder(name, display_order, source_key, source_folder) " +
                    "VALUES ('Followed', 0, NULL, NULL)",
                0,
            )
            driver.execute(
                null,
                """
                INSERT INTO favorite_item(
                    folder_name, comic_id, source_key, title, subtitle, author, tags_json, translated_tags,
                    cover, created_at, display_order, last_update_time, has_new_update, last_check_time
                ) VALUES (
                    'Followed', 'comic-1', 'source', 'Title', NULL, 'Author', '["tag:a"]', NULL,
                    'cover', 1, 0, '2026-11-01', 1, 1234
                )
                """.trimIndent(),
                0,
            )
            val historyColumns = driver.columns("history")
            val values =
                historyColumns.joinToString { column ->
                    when (column.second) {
                        "INTEGER" -> "0"
                        "REAL" -> "0"
                        else -> "'x'"
                    }
                }
            driver.execute(
                null,
                "INSERT INTO history(${historyColumns.joinToString { it.first }}) VALUES ($values)",
                0,
            )
            driver.execute(null, "PRAGMA user_version = $userVersion", 0)
        }
        return path
    }

    private fun schemaSnapshot(version: Int): Path {
        val relative = "composeApp/src/commonMain/sqldelight/databases/$version.db"
        return generateSequence(Path.of(System.getProperty("user.dir")).toAbsolutePath()) { it.parent }
            .map { it.resolve(relative) }
            .first { it.exists() }
    }
}

private fun SqlDriver.userVersion(): Long =
    executeQuery(
        null,
        "PRAGMA user_version",
        { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null) },
        0,
    ).value ?: 0L

private fun SqlDriver.count(table: String): Long =
    executeQuery(
        null,
        "SELECT COUNT(*) FROM $table",
        { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null) },
        0,
    ).value ?: 0L

private fun SqlDriver.favoriteColumns(): Set<String> = columns("favorite_item").map { it.first }.toSet()

/** Column name and declared type. */
private fun SqlDriver.columns(table: String): List<Pair<String, String>> =
    executeQuery(
        null,
        "PRAGMA table_info($table)",
        { cursor ->
            val columns = mutableListOf<Pair<String, String>>()
            while (cursor.next().value) columns += cursor.getString(1)!! to cursor.getString(2).orEmpty()
            QueryResult.Value(columns)
        },
        0,
    ).value
