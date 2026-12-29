package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.data.db.VeneraDatabase
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okio.FileMetadata
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.measureTime

class CacheMaintenanceTest {
    @Test
    fun fullScanAllowsWritesAndRechecksFilesAddedOrReplacedDuringTheWalk() =
        runBlocking {
            val root = Files.createTempDirectory("venera-cache-concurrent-test").toFile().toOkioPath()
            val dir = root / "images" / "ab"
            val files = FileSystem.SYSTEM
            val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema))
            val cache = database.cache
            val scope = this
            try {
                files.createDirectories(dir)

                fun store(name: String, text: String, expires: Long) {
                    files.write(dir / name) { writeUtf8(text) }
                    cache.put(CacheEntry(name, dir.toString(), name, expires, null, text.length.toLong(), 0))
                }
                store("old.jpg", "old", 0)
                var injected = false
                var completedDuringScan = false
                val scanning =
                    object : ForwardingFileSystem(files) {
                        override fun metadataOrNull(path: Path): FileMetadata? {
                            val before = super.metadataOrNull(path)
                            if (!injected && path == dir / "old.jpg") {
                                injected = true
                                // Undispatched starts synchronously and returns if the file lock is already held.
                                val write =
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        withCacheFilesLocked {
                                            store("old.jpg", "replaced", Long.MAX_VALUE)
                                            store("new.jpg", "new", Long.MAX_VALUE)
                                        }
                                    }
                                completedDuringScan = write.isCompleted
                            }
                            return before
                        }
                    }
                trimCache(scanning, root, 64, cache)
                assertTrue(completedDuringScan)
                assertEquals(11L, cache.totalSize())
                assertEquals("replaced", files.read(dir / "old.jpg") { readUtf8() })
                assertEquals("new", files.read(dir / "new.jpg") { readUtf8() })
            } finally {
                database.close()
                files.deleteRecursively(root)
            }
        }

    @Test
    fun incrementalTrimSkipsProtectedFilesAndNeverScansOrDeletesOutsideTheCache() =
        runBlocking {
            val root = Files.createTempDirectory("venera-cache-eviction-test").toFile().toOkioPath()
            val files =
                object : ForwardingFileSystem(FileSystem.SYSTEM) {
                    override fun list(dir: Path): List<Path> = error("Unexpected directory scan: $dir")
                }
            val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema))
            val cache = database.cache
            try {
                val dir = root / "images" / "ab"
                val protected = dir / "0.jpg"
                val external = root / "external.jpg"
                files.createDirectories(dir)
                // Use the recorded size to force more than one batch of evictions, including a missing file.
                val mib = 1_024L * 1_024L
                repeat(100) { index ->
                    val path = if (index == 1) external else dir / "$index.jpg"
                    if (index != 2) files.write(path) { writeUtf8(path.name) }
                    val folder = path.parent.toString()
                    cache.put(CacheEntry("$index", folder, path.name, Long.MAX_VALUE, null, mib, index.toLong()))
                }
                cache.touch("3", 101L)
                trimCacheAfterWrite(files, root, 64, cache, protected)
                assertEquals(64L * mib, cache.totalSize())
                assertTrue(files.exists(protected))
                assertTrue(files.exists(external))
                assertTrue(files.exists(dir / "3.jpg"))
                assertFalse(files.exists(dir / "37.jpg"))
                assertTrue(files.exists(dir / "38.jpg"))
                assertNull(cache.get("1"))
                assertNull(cache.get("2"))
                assertNull(cache.get("37"))
            } finally {
                database.close()
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }

    /** Opt in with VENERA_CACHE_BENCHMARK=1. Both paths get the same tree and evict the same four files. */
    @Test
    fun compareFullScanAndIncrementalWriteMaintenance() =
        runBlocking(Dispatchers.IO) {
            if (System.getenv("VENERA_CACHE_BENCHMARK") != "1") return@runBlocking
            val root = Files.createTempDirectory("venera-cache-benchmark").toFile().toOkioPath()
            val files = FileSystem.SYSTEM
            val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema))
            val cache = database.cache
            try {
                val bytes = ByteArray(16 * 1_024)
                val limit = 64L * 1_024 * 1_024
                val dirs = List(256) { root / "images" / it.toString(16).padStart(2, '0') }
                dirs.forEach { files.createDirectories(it) }

                fun insert(i: Int) {
                    val dir = dirs[i % dirs.size]
                    files.write(dir / "$i.jpg") { write(bytes) }
                    val size = bytes.size.toLong()
                    cache.put(CacheEntry("$i", dir.toString(), "$i.jpg", Long.MAX_VALUE, null, size, i.toLong()))
                }
                database.database.transaction { (4 until 4_100).forEach(::insert) }
                val protected = dirs[4_099 % dirs.size] / "4099.jpg"
                val full = mutableListOf<Long>()
                val incremental = mutableListOf<Long>()
                repeat(6) { round ->
                    repeat(2) { side ->
                        val scan = (round + side) % 2 == 0
                        repeat(4, ::insert)
                        val elapsed =
                            measureTime {
                                if (scan) {
                                    if (cache.totalSize() > limit) trimCache(files, root, 64, cache, setOf(protected))
                                } else {
                                    trimCacheAfterWrite(files, root, 64, cache, protected)
                                }
                            }
                        assertEquals(limit, cache.totalSize())
                        repeat(4) { assertFalse(files.exists(dirs[it] / "$it.jpg")) }
                        if (round > 0) (if (scan) full else incremental).add(elapsed.inWholeMicroseconds)
                    }
                }
                println("Cache eviction, 4100 files, 4 removed. Full scan us $full, incremental us $incremental")
            } finally {
                database.close()
                files.deleteRecursively(root)
            }
        }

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
