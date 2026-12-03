package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppResult
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.DownloadState
import com.lings.venera.model.DownloadTask
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.LocalComic
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class SameWorkIsolationTest {
    @Test
    fun confirmedLinkAndUnlinkNeverModifyOriginalLibraryRecordsOrFiles() =
        runBlocking {
            val root = Files.createTempDirectory("venera-same-work-isolation-").toFile().toOkioPath()
            val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)
            val database = AppDatabase(driver)
            try {
                val store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val repository = SameWorkRepository(store)
                val a = ComicReference(ComicKey("same:id", "a"), "A", "")
                val b = ComicReference(ComicKey("same:id", "b"), "B", "")
                database.favorites.createFolder("Saved")
                listOf(a, b).forEachIndexed { index, comic ->
                    val chapterId = "chapter-$index"
                    database.history.put(
                        HistoryItem(
                            comic.key.id,
                            comic.key.sourceKey,
                            comic.title,
                            "",
                            updatedAt = index.toLong(),
                            chapterId = "chapter-${comic.key.sourceKey}",
                            chapterIndex = index + 5,
                            pageIndex = index + 19,
                            readChapterIds = setOf("previous-${comic.key.sourceKey}"),
                        ),
                    )
                    database.favorites.add(
                        FavoriteItem(
                            "Saved",
                            comic.key.id,
                            comic.key.sourceKey,
                            comic.title,
                            "",
                            createdAt = 1,
                            displayOrder = index.toLong(),
                        ),
                    )
                    database.downloads.put(
                        DownloadTask(
                            "task-$index",
                            comic.key.id,
                            comic.key.sourceKey,
                            comic.title,
                            "",
                            listOf(chapterId),
                            DownloadState.Paused,
                            createdAt = 1,
                            updatedAt = 2,
                        ),
                    )
                    val chapters = JsonObject(mapOf(chapterId to JsonPrimitive("Chapter $index")))
                    database.localComics.put(
                        LocalComic(
                            comic.key.id,
                            comic.title,
                            "",
                            emptyList(),
                            root.toString(),
                            chapters,
                            "",
                            0,
                            listOf(chapterId),
                            1,
                            comic.key.sourceKey,
                        ),
                    )
                }
                val image = root / "original-download.bin"
                FileSystem.SYSTEM.write(image) { writeUtf8("original downloaded image bytes") }

                fun snapshot(): List<String> {
                    val histories = database.history.allNow()
                    val favorites = database.favorites.allItemsNow()
                    val downloads = database.downloads.allNow()
                    val locals = database.localComics.allNow()
                    return listOf(
                        AppJson.encodeToString(ListSerializer(HistoryItem.serializer()), histories),
                        AppJson.encodeToString(ListSerializer(FavoriteItem.serializer()), favorites),
                        AppJson.encodeToString(ListSerializer(DownloadTask.serializer()), downloads),
                        AppJson.encodeToString(ListSerializer(LocalComic.serializer()), locals),
                        FileSystem.SYSTEM.read(image) { readUtf8() },
                    )
                }
                val before = snapshot()
                assertIs<AppResult.Success<Unit>>(repository.addConfirmed(a, b))
                assertEquals(before, snapshot())
                val linkId = repository.linksFor(a.key).single().id
                assertIs<AppResult.Success<Unit>>(repository.removeConfirmed(linkId))
                assertEquals(before, snapshot())
            } finally {
                database.close()
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }
}
