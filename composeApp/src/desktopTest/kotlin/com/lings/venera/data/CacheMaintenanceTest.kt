package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.data.db.VeneraDatabase
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

class CacheMaintenanceTest {
    @Test
    fun removesExpiredAndUnmanagedFilesWithoutTouchingExternalPaths() =
        runBlocking {
            val root = Files.createTempDirectory("venera-cache-maintenance-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        JdbcSqliteDriver.IN_MEMORY,
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                val imageDirectory = root / "images" / "ab"
                val valid = imageDirectory / "valid.jpg"
                val expired = imageDirectory / "expired.jpg"
                val unmanaged = imageDirectory / "unmanaged.part"
                val external = root / "external.jpg"
                fileSystem.createDirectories(imageDirectory)
                listOf(valid, expired, unmanaged, external).forEach { path ->
                    fileSystem.write(path) { writeUtf8(path.name) }
                }
                val now = Clock.System.now().toEpochMilliseconds()
                database.cache.put(
                    CacheEntry("valid", imageDirectory.toString(), valid.name, now + 60_000, null, 9, now),
                )
                database.cache.put(
                    CacheEntry("expired", imageDirectory.toString(), expired.name, now - 1, null, 11, now - 1),
                )
                database.cache.put(
                    CacheEntry("external", root.toString(), external.name, now + 60_000, null, 12, now),
                )

                trimCache(fileSystem, root, 256, database.cache)

                assertTrue(fileSystem.exists(valid))
                assertFalse(fileSystem.exists(expired))
                assertFalse(fileSystem.exists(unmanaged))
                assertTrue(fileSystem.exists(external))
                assertNull(database.cache.get("expired"))
                assertNull(database.cache.get("external"))
            } finally {
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }
}
