package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppResult
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.ReadLaterItem
import com.lings.venera.network.NetworkClient
import com.lings.venera.platform.AppPaths
import com.lings.venera.platform.PickedFile
import com.lings.venera.settings.AuthStore
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Files
import java.sql.DriverManager
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BackupServiceTest {
    @Test
    fun databaseOnlyRestoreDoesNotPairForeignAutoSyncWithLocalCredentials() {
        val root = Files.createTempDirectory("venera-db-only").toFile().toOkioPath()
        val fs = FileSystem.SYSTEM
        val paths = AppPaths(root, root / "cache")
        val pending = root / ".restore-pending"
        try {
            fs.createDirectories(pending / "database")
            fs.createDirectories(pending / "data")
            fs.write(pending / "manifest.json") { writeUtf8("""{"format":1,"application":"Venera"}""") }
            val staged = pending / "database" / "venera.db"
            JdbcSqliteDriver(url = "jdbc:sqlite:$staged", schema = VeneraDatabase.Schema).close()
            fs.write(pending / "data" / "implicitData.json") { writeUtf8("""{"webdavAutoSync":true}""") }
            val files =
                mapOf(
                    "appdata.json" to """{"settings":{"webdav":["https://local.invalid"]}}""",
                    "implicitData.json" to """{"webdavAutoSync":false}""",
                    "implicitData.json.bak" to """{"webdavAutoSync":false,"previous":true}""",
                    "auth.json" to """{"local":true}""",
                )
            files.forEach { (name, text) -> fs.write(root / name) { writeUtf8(text) } }
            assertIs<AppResult.Success<Unit>>(applyPendingRestore(fs, paths, root / "venera.db"))
            files.forEach { (name, text) -> assertEquals(text, fs.read(root / name) { readUtf8() }) }
        } finally {
            fs.deleteRecursively(root)
        }
    }

    @Test
    fun rejectsBackupWithInvalidDatabaseOrSettingsBeforeReplacingLiveData() =
        runBlocking {
            val root = Files.createTempDirectory("venera-invalid-backup-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val databasePath = root / "venera.db"
            val settings = SettingsStore(fileSystem, root).also { it.load() }
            val database =
                AppDatabase(JdbcSqliteDriver(url = "jdbc:sqlite:$databasePath", schema = VeneraDatabase.Schema))
            val cookies = DatabaseCookieStorage(database.database)
            val network = NetworkClient(cookies, settings.settings.value)
            try {
                fun archive(appData: String, dbHeader: String): ByteArray =
                    ByteArrayOutputStream()
                        .also { output ->
                            ZipOutputStream(output).use { zip ->
                                zip.putNextEntry(ZipEntry("manifest.json"))
                                zip.write("""{"format":1,"application":"Venera"}""".encodeToByteArray())
                                zip.closeEntry()
                                zip.putNextEntry(ZipEntry("data/appdata.json"))
                                zip.write(appData.encodeToByteArray())
                                zip.closeEntry()
                                zip.putNextEntry(ZipEntry("database/venera.db"))
                                zip.write(dbHeader.encodeToByteArray())
                                zip.closeEntry()
                            }
                        }.toByteArray()

                val service = createBackupService(fileSystem, paths, databasePath, database, network)
                assertIs<AppResult.Failure>(
                    service.stageRestore(archive("""{"settings":{}}""", "not-a-sqlite-database")),
                )
                assertIs<AppResult.Failure>(
                    service.stageRestore(archive("""{"settings":[]}""", "SQLite format 3\u0000")),
                )
                assertFalse(fileSystem.exists(root / ".restore-pending"))
            } finally {
                network.close()
                cookies.close()
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun importsLegacyPicaData() =
        runBlocking {
            val root = Files.createTempDirectory("venera-pica-import-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val databasePath = root / "venera.db"
            val favoriteDatabase = root / "pica-favorites.db"
            val historyDatabase = root / "pica-history.db"
            createPicaFavorites(favoriteDatabase.toString())
            createPicaHistory(historyDatabase.toString())
            val archive = root / "backup.picadata"
            fileSystem.write(archive) {
                ZipOutputStream(outputStream()).use { zip ->
                    zip.putNextEntry(ZipEntry("local_favorite.db"))
                    fileSystem.read(favoriteDatabase) { inputStream().copyTo(zip) }
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("history.db"))
                    fileSystem.read(historyDatabase) { inputStream().copyTo(zip) }
                    zip.closeEntry()
                }
            }
            val settings = SettingsStore(fileSystem, root).also { it.load() }
            val database =
                AppDatabase(JdbcSqliteDriver(url = "jdbc:sqlite:$databasePath", schema = VeneraDatabase.Schema))
            val cookies = DatabaseCookieStorage(database.database)
            val network = NetworkClient(cookies, settings.settings.value)
            try {
                val service = createBackupService(fileSystem, paths, databasePath, database, network)
                val result =
                    assertIs<AppResult.Success<PicaImportResult>>(
                        service.importPicaData(PickedFile("backup.picadata", archive)),
                    ).value
                assertEquals(PicaImportResult(1, 1, 1), result)
                assertEquals(
                    "ehentai",
                    database.favorites
                        .allNow("Imported")
                        .single()
                        .sourceKey,
                )
                assertEquals(
                    "remote-folder",
                    database.favorites
                        .allFoldersNow()
                        .single()
                        .sourceFolder,
                )
                assertEquals(2, database.history.get("history-id", "jm")!!.chapterIndex)
                assertEquals(1, database.history.get("history-id", "jm")!!.pageIndex)
                assertNotNull(database.imageFavorites.get("image-id-with-dash", "wnacg"))
                Unit
            } finally {
                network.close()
                cookies.close()
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun exportsStagesAndAppliesBackup() = restoreBackup(lockedArchive = false)

    @Test
    fun completeLockedBackupRestoresItsOwnPin() = restoreBackup(lockedArchive = true)

    private fun restoreBackup(lockedArchive: Boolean) =
        runBlocking {
            val root = Files.createTempDirectory("venera-backup-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val databasePath = root / "venera.db"
            fileSystem.createDirectories(root / "comic_source")
            fileSystem.write(root / "comic_source" / "test.js") { writeUtf8("class TestSource {}") }
            val settings = SettingsStore(fileSystem, root).also { it.load() }
            val auth = AuthStore(fileSystem, root)
            if (lockedArchive) {
                auth.setPin("2468")
                settings.update { it.copy(authorizationRequired = true) }
            }
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        url = "jdbc:sqlite:$databasePath",
                        schema = VeneraDatabase.Schema,
                    ),
                )
            database.readLater.put(
                ReadLaterItem(
                    comicId = "comic-1",
                    sourceKey = "source-1",
                    title = "Backup Comic",
                    cover = "cover.jpg",
                    addedAt = 1,
                ),
            )
            val cookies = DatabaseCookieStorage(database.database)
            val network = NetworkClient(cookies, settings.settings.value)
            val service = createBackupService(fileSystem, paths, databasePath, database, network)
            try {
                val exported = assertIs<AppResult.Success<ByteArray>>(service.exportBackup()).value
                val names =
                    ZipInputStream(exported.inputStream()).use { zip ->
                        buildList {
                            while (true) add(zip.nextEntry?.name ?: break)
                        }
                    }
                assertTrue("manifest.json" in names)
                assertTrue("database/venera.db" in names)
                assertTrue("data/comic_source/test.js" in names)

                val backupFile = root / "backup.zip"
                fileSystem.write(backupFile) { write(exported) }
                auth.setPin("1357")
                settings.update { it.copy(authorizationRequired = true, color = "purple") }
                settings.update { it.copy(color = "blue") }
                fileSystem.write(root / "appdata.json") { writeUtf8("corrupted") }
                fileSystem.write(root / "implicitData.json.bak") { writeUtf8("""{"webdavAutoSync":true}""") }
                assertIs<AppResult.Success<Unit>>(
                    service.stageRestore(PickedFile("backup.zip", backupFile, "application/zip")),
                )
            } finally {
                network.close()
                cookies.close()
                database.close()
            }

            fileSystem.write("$databasePath-wal".toPath()) { writeUtf8("stale-wal") }
            fileSystem.write("$databasePath-shm".toPath()) { writeUtf8("stale-shm") }
            assertIs<AppResult.Success<Unit>>(applyPendingRestore(fileSystem, paths, databasePath))
            assertFalse(fileSystem.exists("$databasePath-wal".toPath()))
            assertFalse(fileSystem.exists("$databasePath-shm".toPath()))
            assertTrue(fileSystem.read(root / "appdata.json") { readUtf8() }.contains("settings"))
            assertFalse(fileSystem.exists(root / "appdata.json.bak"))
            assertFalse(fileSystem.exists(root / "implicitData.json.bak"))
            assertFalse(fileSystem.exists(root / "auth.json.bak"))
            assertTrue(fileSystem.exists(root / ".restore-previous" / "data" / "implicitData.json.bak"))
            assertTrue(
                SettingsStore(fileSystem, root)
                    .also { it.load() }
                    .settings.value.authorizationRequired,
            )
            val restoredAuth = AuthStore(fileSystem, root).also { it.load() }
            assertTrue(restoredAuth.verifyPin(if (lockedArchive) "2468" else "1357"))
            assertEquals("class TestSource {}", fileSystem.read(root / "comic_source" / "test.js") { readUtf8() })

            val restored =
                AppDatabase(
                    JdbcSqliteDriver(
                        url = "jdbc:sqlite:$databasePath",
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                assertTrue(restored.readLater.contains("comic-1", "source-1"))
            } finally {
                restored.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun exportedDatabaseContainsRowsStillInTheWal() =
        runBlocking {
            for (allowVacuumInto in listOf(true, false)) {
                val root = Files.createTempDirectory("venera-snapshot-test").toFile().toOkioPath()
                val fileSystem = FileSystem.SYSTEM
                val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
                val databasePath = root / "venera.db"
                val settings = SettingsStore(fileSystem, root).also { it.load() }
                val database =
                    AppDatabase(JdbcSqliteDriver(url = "jdbc:sqlite:$databasePath", schema = VeneraDatabase.Schema))
                val cookies = DatabaseCookieStorage(database.database)
                val network = NetworkClient(cookies, settings.settings.value)
                // A long-lived connection, like the running app's, keeps the WAL from being folded
                // into the main file when the writer's connection closes.
                val holder = DriverManager.getConnection("jdbc:sqlite:$databasePath")
                try {
                    holder.createStatement().use { it.executeQuery("SELECT count(*) FROM read_later").close() }
                    repeat(20) { index ->
                        database.readLater.put(
                            ReadLaterItem("comic-$index", "source", "Comic $index", "cover", addedAt = index.toLong()),
                        )
                    }
                    assertTrue(fileSystem.metadata("$databasePath-wal".toPath()).size!! > 0L)

                    val snapshot = paths.cacheDirectory / "snapshot.db"
                    fileSystem.createDirectories(paths.cacheDirectory)
                    val method = exportDatabaseSnapshot(fileSystem, database, databasePath, snapshot, allowVacuumInto)
                    assertEquals(
                        if (allowVacuumInto) DatabaseSnapshotMethod.VacuumInto else DatabaseSnapshotMethod.LockedCopy,
                        method,
                    )
                    assertSnapshotRows(snapshot.toString(), expected = 20)

                    database.readLater.put(ReadLaterItem("comic-last", "source", "Last", "cover", addedAt = 99))
                    val archive =
                        assertIs<AppResult.Success<ByteArray>>(
                            createBackupService(fileSystem, paths, databasePath, database, network).exportBackup(),
                        ).value
                    val exported = root / "exported.db"
                    ZipInputStream(archive.inputStream()).use { zip ->
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            if (entry.name == "database/venera.db") {
                                fileSystem.write(exported) { write(zip.readBytes()) }
                            }
                        }
                    }
                    assertSnapshotRows(exported.toString(), expected = 21)
                    // The temporary snapshot never outlives the export.
                    assertTrue(fileSystem.list(paths.cacheDirectory).none { it.name.startsWith(".backup-database-") })
                } finally {
                    holder.close()
                    network.close()
                    cookies.close()
                    database.close()
                    fileSystem.deleteRecursively(root)
                }
            }
        }

    @Test
    fun rollsBackEveryTargetAndIsolatesBackupWhenRestoreFails() =
        runBlocking {
            val root = Files.createTempDirectory("venera-backup-rollback-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val databasePath = root / "venera.db"
            val sourceFile = root / "comic_source" / "test.js"
            fileSystem.createDirectories(sourceFile.parent!!)
            fileSystem.write(sourceFile) { writeUtf8("backup source") }
            fileSystem.write(root / "auth.json") { writeUtf8("{\"pinHash\":\"backup\"}") }
            val settings = SettingsStore(fileSystem, root).also { it.load() }
            val database =
                AppDatabase(JdbcSqliteDriver(url = "jdbc:sqlite:$databasePath", schema = VeneraDatabase.Schema))
            val cookies = DatabaseCookieStorage(database.database)
            val network = NetworkClient(cookies, settings.settings.value)
            val currentSettings = """{"settings":{"language":"en"}}"""
            try {
                val service = createBackupService(fileSystem, paths, databasePath, database, network)
                val archive = assertIs<AppResult.Success<ByteArray>>(service.exportBackup()).value
                assertIs<AppResult.Success<Unit>>(service.stageRestore(archive))

                fileSystem.write(root / "appdata.json") { writeUtf8(currentSettings) }
                fileSystem.write(root / "appdata.json.bak") { writeUtf8("previous recovery file") }
                fileSystem.write(sourceFile) { writeUtf8("current source") }
                fileSystem.delete(root / "auth.json")
                database.readLater.put(
                    ReadLaterItem(
                        comicId = "current-comic",
                        sourceKey = "source",
                        title = "Current Comic",
                        cover = "cover",
                        addedAt = 2,
                    ),
                )
                database.checkpoint()
            } finally {
                network.close()
                cookies.close()
                database.close()
            }

            val pendingDatabase = root / ".restore-pending" / "database" / "venera.db"
            val failingFileSystem =
                object : ForwardingFileSystem(fileSystem) {
                    override fun copy(
                        source: Path,
                        target: Path,
                    ) {
                        if (source == pendingDatabase) throw IOException("Injected restore failure")
                        super.copy(source, target)
                    }
                }
            val restoreFailure =
                assertIs<AppResult.Failure>(applyPendingRestore(failingFileSystem, paths, databasePath))
            assertTrue(restoreFailure.message.contains("Injected restore failure"))

            assertEquals(currentSettings, fileSystem.read(root / "appdata.json") { readUtf8() })
            assertEquals("previous recovery file", fileSystem.read(root / "appdata.json.bak") { readUtf8() })
            assertEquals("current source", fileSystem.read(sourceFile) { readUtf8() })
            assertFalse(fileSystem.exists(root / "auth.json"))
            assertFalse(fileSystem.exists(root / ".restore-pending"))
            assertTrue(fileSystem.exists(root / ".restore-failed"))
            val restored =
                AppDatabase(JdbcSqliteDriver(url = "jdbc:sqlite:$databasePath", schema = VeneraDatabase.Schema))
            try {
                assertTrue(restored.readLater.contains("current-comic", "source"))
            } finally {
                restored.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun restoresLegacyFlutterBackupAndMigratesItsDatabase() =
        runBlocking {
            val root = Files.createTempDirectory("venera-legacy-backup-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val databasePath = root / "venera.db"
            val legacyHistory = root / "legacy-history.db"
            createLegacyBackupHistory(legacyHistory.toString())
            val legacyArchive =
                ByteArrayOutputStream()
                    .also { output ->
                        ZipOutputStream(output).use { zip ->
                            zip.putNextEntry(ZipEntry("appdata.json"))
                            zip.write("\uFEFF{\"settings\":{\"initialPage\":2,}}".encodeToByteArray())
                            zip.closeEntry()
                            zip.putNextEntry(ZipEntry("history.db"))
                            fileSystem.read(legacyHistory) { inputStream().copyTo(zip) }
                            zip.closeEntry()
                        }
                    }.toByteArray()
                    .withLegacyLocalHeaderSizeMetadata()
            val legacyStreamError =
                assertFailsWith<ZipException> {
                    ZipInputStream(legacyArchive.inputStream()).use { zip ->
                        checkNotNull(zip.nextEntry)
                        zip.readBytes()
                    }
                }
            assertTrue(legacyStreamError.message.orEmpty().contains("expected 0"))
            val archivePath = root / "legacy.venera"
            fileSystem.write(archivePath) { write(legacyArchive) }

            val settings = SettingsStore(fileSystem, root).also { it.load() }
            val database =
                AppDatabase(JdbcSqliteDriver(url = "jdbc:sqlite:$databasePath", schema = VeneraDatabase.Schema))
            val cookies = DatabaseCookieStorage(database.database)
            val network = NetworkClient(cookies, settings.settings.value)
            try {
                database.readLater.put(
                    ReadLaterItem(
                        comicId = "current-comic",
                        sourceKey = "current-source",
                        title = "Current Compose Data",
                        cover = "current-cover",
                        addedAt = 1,
                    ),
                )
                database.checkpoint()
                AuthStore(fileSystem, root).setPin("1357")
                settings.update { it.copy(authorizationRequired = true) }
                val service = createBackupService(fileSystem, paths, databasePath, database, network)
                assertIs<AppResult.Success<Unit>>(
                    service.stageRestore(PickedFile("legacy.venera", archivePath, "application/octet-stream")),
                )
            } finally {
                network.close()
                cookies.close()
                database.close()
            }

            assertIs<AppResult.Success<Unit>>(applyPendingRestore(fileSystem, paths, databasePath))
            assertTrue(fileSystem.exists(root / "history.db"))
            assertFalse(fileSystem.exists(root / "appdata.json.bak"))
            val restoredSettings = SettingsStore(fileSystem, root).also { it.load() }.settings.value
            assertEquals("2", restoredSettings.initialPage)
            assertTrue(restoredSettings.authorizationRequired)
            assertTrue(AuthStore(fileSystem, root).also { it.load() }.verifyPin("1357"))
            assertTrue(LegacyFiles.hasPendingBackupImport(fileSystem, paths))
            val restored =
                AppDatabase(JdbcSqliteDriver(url = "jdbc:sqlite:$databasePath", schema = VeneraDatabase.Schema))
            try {
                assertTrue(restored.readLater.contains("current-comic", "current-source"))
                val migrator = LegacyDataMigrator(fileSystem, paths, restored, listOf("test_source"))
                val report = migrator.migrate(force = true)
                assertEquals(1, report.importedItems)
                assertNotNull(restored.history.get("legacy-comic", "test_source"))
                assertEquals(1, migrator.migrate(force = true).importedItems)
                LegacyFiles.clearPendingBackupImport(fileSystem, paths)
                assertFalse(LegacyFiles.hasPendingBackupImport(fileSystem, paths))
            } finally {
                restored.close()
                fileSystem.deleteRecursively(root)
            }
        }
}

private fun ByteArray.withLegacyLocalHeaderSizeMetadata(): ByteArray =
    copyOf().apply {
        require(size >= 30 && readLittleEndianInt(0) == 0x04034B50)
        val flags = (this[6].toInt() and 0xFF) or ((this[7].toInt() and 0xFF) shl 8)
        require(flags and 0x08 != 0)
        val patchedFlags = flags and 0x08.inv()
        this[6] = patchedFlags.toByte()
        this[7] = (patchedFlags ushr 8).toByte()
    }

private fun ByteArray.readLittleEndianInt(offset: Int): Int =
    (this[offset].toInt() and 0xFF) or
        ((this[offset + 1].toInt() and 0xFF) shl 8) or
        ((this[offset + 2].toInt() and 0xFF) shl 16) or
        ((this[offset + 3].toInt() and 0xFF) shl 24)

private fun createPicaFavorites(path: String) {
    JdbcSqliteDriver("jdbc:sqlite:$path").use { driver ->
        driver.execute(null, "CREATE TABLE folder_sync(folder_name TEXT, key TEXT, sync_data TEXT)", 0)
        driver.execute(
            null,
            "INSERT INTO folder_sync VALUES('Imported','ehentai','{\"folderId\":\"remote-folder\"}')",
            0,
        )
        driver.execute(
            null,
            "CREATE TABLE \"Imported\"(target TEXT, name TEXT, cover_path TEXT, author TEXT, type INTEGER, tags TEXT)",
            0,
        )
        driver.execute(
            null,
            "INSERT INTO \"Imported\" VALUES('favorite-id','Favorite','cover','Author',1,'tag-a,tag-b')",
            0,
        )
    }
}

private fun createPicaHistory(path: String) {
    JdbcSqliteDriver("jdbc:sqlite:$path").use { driver ->
        driver.execute(
            null,
            "CREATE TABLE history(target TEXT, title TEXT, subtitle TEXT, cover TEXT, type INTEGER, ep INTEGER, page INTEGER, max_page INTEGER, time INTEGER)",
            0,
        )
        driver.execute(
            null,
            "INSERT INTO history VALUES('history-id','History','Subtitle','cover',2,3,2,10,1000)",
            0,
        )
        driver.execute(
            null,
            "CREATE TABLE image_favorites(id TEXT, title TEXT, ep INTEGER, page INTEGER)",
            0,
        )
        driver.execute(
            null,
            "INSERT INTO image_favorites VALUES('htmanga-image-id-with-dash','Images',1,4)",
            0,
        )
    }
}

private fun createLegacyBackupHistory(path: String) {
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
            "INSERT INTO history VALUES('legacy-comic','Legacy',NULL,'cover',1,${
                dartStringHash(
                    "test_source",
                )
            },1,1,'chapter',1,NULL)",
            0,
        )
    }
}

private fun assertSnapshotRows(
    path: String,
    expected: Int,
) {
    DriverManager.getConnection("jdbc:sqlite:$path").use { connection ->
        connection.createStatement().use { statement ->
            statement.executeQuery("PRAGMA integrity_check").use { result ->
                assertTrue(result.next())
                assertEquals("ok", result.getString(1))
            }
            statement.executeQuery("SELECT count(*) FROM read_later").use { result ->
                assertTrue(result.next())
                assertEquals(expected, result.getInt(1))
            }
            statement.executeQuery("PRAGMA user_version").use { result ->
                assertTrue(result.next())
                assertTrue(result.getInt(1) >= 0)
            }
        }
    }
}
