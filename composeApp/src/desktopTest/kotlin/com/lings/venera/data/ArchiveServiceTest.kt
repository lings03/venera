package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppResult
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.LocalComic
import com.lings.venera.model.ReadLaterItem
import com.lings.venera.platform.AppPaths
import com.lings.venera.platform.PickedFile
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import java.sql.DriverManager
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ArchiveServiceTest {
    @Test
    fun importsPrimeChapterIndexWithoutModifyingLinkedDirectories() =
        withArchiveLibrary { root, library, service ->
            val fs = FileSystem.SYSTEM
            val source = root / "external"
            for (name in listOf("z", "a", "extra", "invalid", "empty")) {
                fs.createDirectories(source / name)
                if (name != "empty") fs.write(source / name / "001.jpg") { writeUtf8(name) }
            }
            val index =
                """
                {"chapters":{"absent":"Missing","../other":"Ignored","empty":"Empty",
                  "z":"序章 ： 雨 / 雪","invalid":3,"a":" 番外篇 ","extra":" "}}
                """.trimIndent()
            fs.write(source / "venera_chapters.json") { writeUtf8(index) }
            val comic =
                assertIs<AppResult.Success<List<LocalComic>>>(
                    service.importDirectories(source, multiple = false, copyToLibrary = false),
                ).value.single()
            assertEquals(listOf("z", "a", "extra", "invalid"), comic.downloadedChapters)
            assertEquals(comic.downloadedChapters, comic.chapters.keys.toList())
            assertEquals(
                Json.parseToJsonElement("""{"z":"序章 ： 雨 / 雪","a":"番外篇","extra":"extra","invalid":"invalid"}"""),
                comic.chapters,
            )
            assertEquals(source / "z" / "001.jpg", library.cover(comic))
            assertEquals(source / "a" / "001.jpg", library.pages(comic, "a").single())
            val bytes = assertIs<AppResult.Success<ByteArray>>(service.exportComicMigration(listOf(comic))).value
            ZipInputStream(bytes.inputStream()).use { zip ->
                val indexes =
                    buildList {
                        while (true) {
                            val name = zip.nextEntry?.name ?: break
                            if (name.endsWith("/venera_chapters.json")) add(zip.readBytes().decodeToString())
                        }
                    }
                assertEquals(listOf(index), indexes)
            }
            assertEquals(index, fs.read(source / "venera_chapters.json") { readUtf8() })
            assertFalse(fs.exists(source / "cover.jpg"))
        }

    @Test
    fun scansOnlyRealChaptersWhenTheIndexIsDamagedOrOversized() =
        withArchiveLibrary { _, library, service ->
            val fs = FileSystem.SYSTEM
            val index = """{"chapters":{"z":"序章"}}"""
            for ((name, content) in listOf("OK" to index, "Broken" to "{", "Huge" to index + " ".repeat(2_097_152))) {
                val source = library.rootDirectory / name
                for (chapter in listOf("a", "z")) {
                    fs.createDirectories(source / chapter)
                    fs.write(source / chapter / "001.jpg") { writeUtf8(chapter) }
                }
                fs.write(source / "venera_chapters.json") { writeUtf8(content) }
            }
            val comics =
                assertIs<AppResult.Success<List<LocalComic>>>(service.scanLocalLibrary()).value.associateBy { it.title }
            assertEquals(listOf("z", "a"), comics.getValue("OK").downloadedChapters)
            assertEquals("z", fs.read(library.cover(comics.getValue("OK"))) { readUtf8() })
            for (name in listOf("Broken", "Huge")) {
                assertEquals(listOf("a", "z"), comics.getValue(name).downloadedChapters)
                assertEquals(Json.parseToJsonElement("""{"a":"a","z":"z"}"""), comics.getValue(name).chapters)
            }
        }

    @Test
    fun archiveIndexUsesOriginalFoldersBeforeRenumberingAndRespectsExplicitChapterRanges() =
        withArchiveLibrary { root, library, service ->
            val fs = FileSystem.SYSTEM

            suspend fun importBook(name: String, metadata: String? = null): LocalComic {
                val archive = root / name
                fs.write(archive) {
                    ZipOutputStream(outputStream()).use { zip ->
                        fun entry(path: String, text: String) {
                            zip.putNextEntry(ZipEntry(path))
                            zip.write(text.encodeToByteArray())
                            zip.closeEntry()
                        }
                        entry(".DS_Store", "")
                        entry("__MACOSX/Book/._001.png", "")
                        entry("Book/LICENSE", "Book description")
                        entry("Book/a/._001.png", "Finder metadata")
                        entry("Book/a/001.png", "a")
                        entry("Book/z/001.png", "z")
                        entry("Book/m/001.png", "m")
                        entry("Book/venera_chapters.json", """{"chapters":{"z":"番外","ghost":"缺失","a":"终章"}}""")
                        if (metadata != null) entry("Book/metadata.json", metadata)
                    }
                }
                return assertIs<AppResult.Success<List<LocalComic>>>(
                    service.importComics(listOf(PickedFile(name, archive))),
                ).value.single()
            }
            val comic = importBook("Indexed.cbz")
            assertEquals(listOf("0", "1", "2"), comic.downloadedChapters)
            assertEquals(Json.parseToJsonElement("""{"0":"番外","1":"终章","2":"m"}"""), comic.chapters)
            assertEquals("z", fs.read(library.cover(comic)) { readUtf8() })
            val pages = comic.downloadedChapters.map { id -> fs.read(library.pages(comic, id).single()) { readUtf8() } }
            assertEquals(listOf("z", "a", "m"), pages)
            val custom =
                importBook(
                    "Custom.zip",
                    """{"title":"Book","chapters":[{"title":"Custom","start":1,"end":3}]}""",
                )
            assertEquals(Json.parseToJsonElement("""{"0":"Custom"}"""), custom.chapters)
            assertEquals(3, library.pages(custom, "0").size)
        }

    private fun withArchiveLibrary(block: suspend (Path, LocalLibrary, ArchiveService) -> Unit) =
        runBlocking {
            val root = Files.createTempDirectory("venera-index-test").toFile().toOkioPath()
            val fs = FileSystem.SYSTEM
            val library = LocalLibrary(fs, AppPaths(dataDirectory = root / "app", cacheDirectory = root / "cache"))
            val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema))
            try {
                block(root, library, createArchiveService(fs, library, database.localComics))
            } finally {
                database.close()
                fs.deleteRecursively(root)
            }
        }

    @Test
    fun importsComicDirectoriesAndEhViewerDownloads() =
        runBlocking {
            val root = Files.createTempDirectory("venera-directory-import-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root / "app", cacheDirectory = root / "cache")
            val localLibrary = LocalLibrary(fileSystem, paths)
            val external = root / "external" / "Directory Comic"
            fileSystem.createDirectories(external)
            fileSystem.write(external / "001.jpg") { write(byteArrayOf(1, 2, 3)) }
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        JdbcSqliteDriver.IN_MEMORY,
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                val service = createArchiveService(fileSystem, localLibrary, database.localComics)
                val directoryComic =
                    assertIs<AppResult.Success<List<LocalComic>>>(
                        service.importDirectories(external, multiple = false, copyToLibrary = true),
                    ).value.single()
                assertEquals("Directory Comic", directoryComic.title)
                assertTrue(
                    localLibrary
                        .comicDirectory(
                            directoryComic,
                        ).toString()
                        .startsWith(localLibrary.rootDirectory.toString()),
                )
                assertTrue(fileSystem.exists(external / "001.jpg"))

                val downloads = root / "ehviewer"
                val ehComic = downloads / "gallery-1"
                fileSystem.createDirectories(ehComic)
                fileSystem.write(ehComic / "001.png") { write(byteArrayOf(4, 5, 6)) }
                val ehDatabase = root / "ehviewer.db"
                DriverManager.getConnection("jdbc:sqlite:$ehDatabase").use { connection ->
                    connection.createStatement().use { statement ->
                        statement.execute("CREATE TABLE DOWNLOAD_DIRNAME (GID INTEGER, DIRNAME TEXT)")
                        statement.execute(
                            "CREATE TABLE DOWNLOADS (GID INTEGER, TITLE TEXT, TITLE_JPN TEXT, " +
                                "CATEGORY INTEGER, LABEL TEXT, TIME INTEGER, STATE INTEGER)",
                        )
                        statement.execute("INSERT INTO DOWNLOAD_DIRNAME VALUES (1, 'gallery-1')")
                        statement.execute(
                            "INSERT INTO DOWNLOADS VALUES " +
                                "(1, 'English title', 'Japanese title', 4, 'Favorites', 1234, 3)",
                        )
                    }
                }
                val imported =
                    assertIs<AppResult.Success<List<EhViewerImportedComic>>>(
                        service.importEhViewer(
                            PickedFile("ehviewer.db", ehDatabase),
                            downloads,
                            copyToLibrary = false,
                        ),
                    ).value.single()
                assertEquals("Favorites", imported.label)
                assertEquals("Japanese title", imported.comic.title)
                assertEquals(listOf("MANGA"), imported.comic.tags)
                assertEquals(1234, imported.comic.createdAt)
                assertEquals(ehComic, localLibrary.comicDirectory(imported.comic))
                assertEquals("001.png", imported.comic.cover)
                assertFalse(fileSystem.exists(ehComic / "cover.png"))
                assertEquals(listOf(ehComic / "001.png"), localLibrary.pages(imported.comic))
            } finally {
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun movesLocalLibraryAndUpdatesStoredCoverPaths() =
        runBlocking {
            val root = Files.createTempDirectory("venera-library-move-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val localLibrary = LocalLibrary(fileSystem, paths)
            val oldDirectory = localLibrary.rootDirectory / "Comic"
            val linkedDirectory = root / "linked" / "External Comic"
            fileSystem.createDirectories(oldDirectory)
            fileSystem.createDirectories(linkedDirectory)
            fileSystem.write(oldDirectory / "cover.jpg") { write(byteArrayOf(1)) }
            fileSystem.write(oldDirectory / "00001.jpg") { write(byteArrayOf(2)) }
            fileSystem.write(linkedDirectory / "001.jpg") { write(byteArrayOf(3)) }
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        JdbcSqliteDriver.IN_MEMORY,
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                val comic =
                    LocalComic(
                        comicId = "move-id",
                        sourceKey = "move-source",
                        title = "Comic",
                        subtitle = "",
                        tags = emptyList(),
                        directory = "Comic",
                        chapters = kotlinx.serialization.json.JsonObject(emptyMap()),
                        cover = "cover.jpg",
                        comicType = 1,
                        downloadedChapters = emptyList(),
                        createdAt = 1,
                    )
                database.localComics.put(comic)
                database.localComics.put(
                    comic.copy(
                        comicId = "linked-id",
                        sourceKey = "local",
                        title = "External Comic",
                        directory = linkedDirectory.toString(),
                        cover = "001.jpg",
                    ),
                )
                database.history.put(HistoryItem("move-id", "move-source", "Comic", "old", updatedAt = 1))
                database.favorites.add(
                    FavoriteItem("Folder", "move-id", "move-source", "Comic", "old", createdAt = 1, displayOrder = 0),
                )
                database.readLater.put(ReadLaterItem("move-id", "move-source", "Comic", "old", addedAt = 1))
                val newRoot = root / "new-library"
                val moved =
                    assertIs<AppResult.Success<LocalLibraryMoveResult>>(
                        moveLocalLibrary(
                            fileSystem,
                            paths,
                            localLibrary,
                            database.localComics,
                            database.history,
                            database.favorites,
                            database.readLater,
                            database.downloads,
                            newRoot,
                        ),
                    ).value

                assertEquals(1, moved.moved)
                assertFalse(fileSystem.exists(oldDirectory))
                val stored = database.localComics.get("move-id", "move-source")!!
                assertEquals("Comic", stored.directory)
                assertEquals(newRoot / "Comic", localLibrary.comicDirectory(stored))
                assertEquals(
                    (newRoot / "Comic" / "cover.jpg").toString(),
                    database.history.get("move-id", "move-source")!!.cover,
                )
                assertEquals(
                    (newRoot / "Comic" / "cover.jpg").toString(),
                    database.favorites
                        .allNow("Folder")
                        .single()
                        .cover,
                )
                assertEquals(
                    (newRoot / "Comic" / "cover.jpg").toString(),
                    database.readLater
                        .allNow()
                        .single()
                        .cover,
                )
                assertEquals(1, localLibrary.pages(stored).size)
                val linked = database.localComics.get("linked-id", "local")!!
                assertEquals(linkedDirectory.toString(), linked.directory)
                assertTrue(fileSystem.exists(linkedDirectory / "001.jpg"))
                assertFalse(fileSystem.exists(newRoot / "External Comic"))
                fileSystem.write(root / "local_path") { writeUtf8("invalid") }
                assertEquals(newRoot, LocalLibrary(fileSystem, paths).rootDirectory)
                assertEquals(newRoot.toString(), fileSystem.read(root / "local_path") { readUtf8() })
            } finally {
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun failedLocalLibraryMoveLeavesOriginalDataUntouched() =
        runBlocking {
            val root = Files.createTempDirectory("venera-library-move-rollback-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val localLibrary = LocalLibrary(fileSystem, paths)
            val oldDirectory = localLibrary.rootDirectory / "Shared"
            fileSystem.createDirectories(oldDirectory)
            fileSystem.write(oldDirectory / "001.jpg") { write(byteArrayOf(1)) }
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        JdbcSqliteDriver.IN_MEMORY,
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                val comic =
                    LocalComic(
                        comicId = "first",
                        sourceKey = "local",
                        title = "First",
                        subtitle = "",
                        tags = emptyList(),
                        directory = "Shared",
                        chapters = kotlinx.serialization.json.JsonObject(emptyMap()),
                        cover = "001.jpg",
                        comicType = 0,
                        downloadedChapters = emptyList(),
                        createdAt = 1,
                    )
                database.localComics.put(comic)
                database.localComics.put(comic.copy(comicId = "second", title = "Second"))
                val newRoot = root / "new-library"

                assertIs<AppResult.Failure>(
                    moveLocalLibrary(
                        fileSystem,
                        paths,
                        localLibrary,
                        database.localComics,
                        database.history,
                        database.favorites,
                        database.readLater,
                        database.downloads,
                        newRoot,
                    ),
                )

                assertTrue(fileSystem.exists(oldDirectory / "001.jpg"))
                assertTrue(fileSystem.list(newRoot).isEmpty())
                assertFalse(fileSystem.exists(root / "local_path"))
                assertEquals("Shared", database.localComics.get("first", "local")?.directory)
                assertEquals("Shared", database.localComics.get("second", "local")?.directory)
            } finally {
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun importsDownloadedArchiveWithRemoteIdentity() =
        runBlocking {
            val root = Files.createTempDirectory("venera-downloaded-archive-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val localLibrary = LocalLibrary(fileSystem, paths)
            val archive = root / "remote.zip"
            val image = Base64.getDecoder().decode(ONE_PIXEL_PNG)
            fileSystem.write(archive) {
                ZipOutputStream(outputStream()).use { zip ->
                    zip.putNextEntry(ZipEntry("Remote Comic/cover.png"))
                    zip.write(image)
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("Remote Comic/pages/001.png"))
                    zip.write(image)
                    zip.closeEntry()
                }
            }
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        JdbcSqliteDriver.IN_MEMORY,
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                val details =
                    ComicDetails(
                        comicId = "remote-id",
                        sourceKey = "remote-source",
                        title = "Remote Comic",
                        cover = "remote-cover",
                        subtitle = "Artist",
                        tags = mapOf("tag" to listOf("value")),
                    )
                val service = createArchiveService(fileSystem, localLibrary, database.localComics)
                val comic =
                    assertIs<AppResult.Success<LocalComic>>(
                        service.importDownloadedComic(PickedFile("remote.zip", archive), details),
                    ).value

                assertEquals(details.comicId, comic.comicId)
                assertEquals(details.sourceKey, comic.sourceKey)
                assertEquals(details.plainTags, comic.tags)
                assertEquals(comic, database.localComics.get(details.comicId, details.sourceKey))
                assertTrue(fileSystem.exists(localLibrary.cover(comic)))
                assertEquals(1, localLibrary.pages(comic).size)
            } finally {
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun restoresLocalDirectoryAndExportsCbz() =
        runBlocking {
            val root = Files.createTempDirectory("venera-archive-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val localLibrary = LocalLibrary(fileSystem, paths)
            val chapter = localLibrary.rootDirectory / "Restored Comic_abc123" / "Chapter 1"
            fileSystem.createDirectories(chapter)
            fileSystem.write(chapter / "001.jpg") { write(byteArrayOf(1, 2, 3)) }
            fileSystem.write(chapter / "002.png") { write(byteArrayOf(4, 5, 6)) }
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        JdbcSqliteDriver.IN_MEMORY,
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                val service = createArchiveService(fileSystem, localLibrary, database.localComics)
                val restored = assertIs<AppResult.Success<*>>(service.scanLocalLibrary())
                val comic = (restored.value as List<*>).single() as LocalComic
                assertEquals("Restored Comic", comic.title)
                assertEquals(listOf("Chapter 1"), comic.downloadedChapters)
                assertTrue(fileSystem.exists(localLibrary.cover(comic)))

                val exported = assertIs<AppResult.Success<ByteArray>>(service.exportCbz(comic)).value
                val entries =
                    ZipInputStream(exported.inputStream()).use { zip ->
                        buildList {
                            while (true) add(zip.nextEntry?.name ?: break)
                        }
                    }
                assertTrue("metadata.json" in entries)
                assertTrue("ComicInfo.xml" in entries)
                assertTrue(entries.count { name -> name.endsWith(".jpg") || name.endsWith(".png") } >= 2)
                assertEquals(2, entries.count { name -> name.matches(Regex("\\d{4}\\.[A-Za-z0-9]+")) })
            } finally {
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun exportsReadablePdfWithoutDuplicatingCover() =
        runBlocking {
            val root = Files.createTempDirectory("venera-pdf-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val localLibrary = LocalLibrary(fileSystem, paths)
            val comicDirectory = localLibrary.rootDirectory / "PDF Comic"
            fileSystem.createDirectories(comicDirectory)
            val image = Base64.getDecoder().decode(ONE_PIXEL_PNG)
            fileSystem.write(comicDirectory / "cover.png") { write(image) }
            fileSystem.write(comicDirectory / "00001.png") { write(image) }
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        JdbcSqliteDriver.IN_MEMORY,
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                val comic =
                    LocalComic(
                        comicId = "pdf",
                        title = "PDF Comic",
                        subtitle = "",
                        tags = emptyList(),
                        directory = comicDirectory.toString(),
                        chapters = kotlinx.serialization.json.JsonObject(emptyMap()),
                        cover = "cover.png",
                        comicType = 0,
                        downloadedChapters = emptyList(),
                        createdAt = 0,
                    )
                val service = createArchiveService(fileSystem, localLibrary, database.localComics)
                val pdf = assertIs<AppResult.Success<ByteArray>>(service.exportPdf(comic)).value
                assertTrue(pdf.decodeToString(0, 8).startsWith("%PDF-1.4"))
                assertTrue(pdf.size > image.size)
            } finally {
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun roundTripsComicMigrationWithSourceMetadata() =
        runBlocking {
            val root = Files.createTempDirectory("venera-comic-migration-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val localLibrary = LocalLibrary(fileSystem, paths)
            val comicDirectory = localLibrary.rootDirectory / "Migrated Comic"
            for (chapter in listOf("chapter-1", "special_2", "incomplete")) {
                fileSystem.createDirectories(comicDirectory / chapter)
                fileSystem.write(comicDirectory / chapter / "00001.jpg") { write(byteArrayOf(4, 5, 6)) }
            }
            fileSystem.write(comicDirectory / "cover.jpg") { write(byteArrayOf(1, 2, 3)) }
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        JdbcSqliteDriver.IN_MEMORY,
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                val comic =
                    LocalComic(
                        comicId = "remote-comic",
                        sourceKey = "test-source",
                        title = "Migrated Comic",
                        subtitle = "Artist",
                        tags = listOf("tag"),
                        directory = comicDirectory.toString(),
                        chapters =
                            Json.parseToJsonElement(
                                """{"卷一":{"special/2":"番外","chapter-1":"Chapter 1","incomplete":"草稿","gone":"缺失"}}""",
                            ) as JsonObject,
                        cover = "cover.jpg",
                        comicType = 42,
                        downloadedChapters = listOf("chapter-1", "special/2", "gone"),
                        createdAt = 123,
                    )
                database.localComics.put(comic)
                val service = createArchiveService(fileSystem, localLibrary, database.localComics)
                val bytes = assertIs<AppResult.Success<ByteArray>>(service.exportComicMigration(listOf(comic))).value
                assertFalse(fileSystem.exists(comicDirectory / "venera_chapters.json"))
                val migrationFile = root / "migration.venera-comics"
                fileSystem.write(migrationFile) { write(bytes) }
                database.localComics.remove(comic.comicId, comic.sourceKey)
                localLibrary.delete(comic)

                val imported =
                    assertIs<AppResult.Success<ComicMigrationResult>>(
                        service.importComicMigration(PickedFile("migration.venera-comics", migrationFile)),
                    ).value
                assertEquals(1, imported.imported)
                assertEquals(0, imported.skipped)
                assertTrue(imported.errors.isEmpty())
                val restored = database.localComics.get("remote-comic", "test-source")!!
                assertEquals("Artist", restored.subtitle)
                assertEquals(42, restored.comicType)
                assertEquals(comic.chapters, restored.chapters)
                assertEquals(comic.downloadedChapters, restored.downloadedChapters)
                assertTrue(fileSystem.exists(localLibrary.cover(restored)))
                assertEquals(1, localLibrary.pages(restored, "chapter-1").size)
                val index = localLibrary.comicDirectory(restored) / "venera_chapters.json"
                assertEquals(
                    """{"chapters":{"special_2":"番外","chapter-1":"Chapter 1"}}""",
                    fileSystem.read(index) { readUtf8() },
                )
            } finally {
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun restoresLegacyMigrationSourceFromDartHash() =
        runBlocking {
            val root = Files.createTempDirectory("venera-legacy-comic-migration-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
            val localLibrary = LocalLibrary(fileSystem, paths)
            val sourceKey = "custom-source"
            val archive = root / "legacy.venera-comics"
            fileSystem.write(archive) {
                ZipOutputStream(outputStream()).use { zip ->
                    val metadata =
                        """
                        {"version":1,"comics":[{
                          "id":"legacy-comic","title":"Legacy Comic","subtitle":"Artist",
                          "tags":[],"directory":"Legacy Comic","chapters":{},"cover":"001.jpg",
                          "comicType":${dartStringHash(sourceKey)},"downloadedChapters":[],
                          "createdAt":123,"sourceDirectory":"legacy-comic"
                        }]}
                        """.trimIndent()
                    zip.putNextEntry(ZipEntry("metadata.json"))
                    zip.write(metadata.encodeToByteArray())
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("legacy-comic/001.jpg"))
                    zip.write(byteArrayOf(1, 2, 3))
                    zip.closeEntry()
                }
            }
            val database =
                AppDatabase(
                    JdbcSqliteDriver(
                        JdbcSqliteDriver.IN_MEMORY,
                        schema = VeneraDatabase.Schema,
                    ),
                )
            try {
                val service =
                    createArchiveService(
                        fileSystem,
                        localLibrary,
                        database.localComics,
                    ) { listOf(sourceKey) }
                val result =
                    assertIs<AppResult.Success<ComicMigrationResult>>(
                        service.importComicMigration(PickedFile("legacy.venera-comics", archive)),
                    ).value
                assertEquals(1, result.imported)
                val restored = database.localComics.get("legacy-comic", sourceKey)
                assertNotNull(restored)
                assertEquals(dartStringHash(sourceKey), restored.comicType)
                assertEquals(listOf(localLibrary.cover(restored)), localLibrary.pages(restored))
            } finally {
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    private companion object {
        const val ONE_PIXEL_PNG =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
    }
}
