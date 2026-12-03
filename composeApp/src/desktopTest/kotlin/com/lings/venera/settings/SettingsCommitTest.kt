package com.lings.venera.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SettingsCommitTest {
    @Test
    fun failedUpdatesNeverPublishOrPersistAndCanBeRetried() =
        runBlocking {
            withStore { store, fs, root ->
                val original = store.settings.value
                fs.beforeCommit = { assertEquals(original, store.settings.value) }
                fs.failCommit = true
                assertFailsWith<IOException> { store.update { it.copy(language = "zh_TW", themeMode = "dark") } }
                assertEquals(original, store.settings.value)
                assertEquals(original, SettingsStore(FileSystem.SYSTEM, root).also { it.load() }.settings.value)
                fs.failCommit = false
                store.update { it.copy(language = "zh_TW", themeMode = "dark") }
                assertEquals("zh_TW", store.settings.value.language)
                assertEquals(
                    "dark",
                    SettingsStore(FileSystem.SYSTEM, root)
                        .also { it.load() }
                        .settings.value.themeMode,
                )
            }
        }

    @Test
    fun failedSearchHistoryMutationsKeepTheLastSavedHistory() =
        runBlocking {
            withStore { store, fs, root ->
                store.addSearchHistory("saved")
                fs.failCommit = true
                assertFailsWith<IOException> { store.addSearchHistory("unsaved") }
                assertFailsWith<IOException> { store.removeSearchHistory("saved") }
                assertFailsWith<IOException> { store.clearSearchHistory() }
                assertEquals(listOf("saved"), store.searchHistory.value)
                val reloadedHistory = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }.searchHistory.value
                assertEquals(listOf("saved"), reloadedHistory)
                fs.failCommit = false
                store.addSearchHistory("retry")
                assertEquals(listOf("retry", "saved"), store.searchHistory.value)
            }
        }

    @Test
    fun failedImportsDoNotLeakImportedSettingsHistoryOrUnknownFields() =
        runBlocking {
            withStore { store, fs, root ->
                store.addSearchHistory("local")
                val original = store.settings.value
                val importedFile = root / "import.json"
                FileSystem.SYSTEM.write(importedFile) {
                    writeUtf8(
                        """
                        {
                          "foreignRoot": true,
                          "settings": {"language": "zh_TW", "foreignSetting": true},
                          "searchHistory": ["remote"]
                        }
                        """.trimIndent(),
                    )
                }
                fs.failCommit = true
                assertFailsWith<IOException> { store.importFrom(importedFile) }
                assertEquals(original, store.settings.value)
                assertEquals(listOf("local"), store.searchHistory.value)
                fs.failCommit = false
                store.update { it.copy(color = "purple") }
                val saved = FileSystem.SYSTEM.read(root / "appdata.json") { readUtf8() }
                assertTrue("foreignRoot" !in saved && "foreignSetting" !in saved)
            }
        }

    @Test
    fun failedImplicitSettingsAndImportsKeepTheSavedSyncPreference() =
        runBlocking {
            withStore { _, fs, root ->
                fs.targetFile = "implicitData.json"
                val implicit = ImplicitDataStore(fs, root).also { it.load() }
                implicit.put("webdavAutoSync", JsonPrimitive(true))
                val original = implicit.data.value
                val importedFile = root / "implicit-import.json"
                FileSystem.SYSTEM.write(importedFile) { writeUtf8("""{"webdavAutoSync":false}""") }
                fs.failCommit = true
                assertFailsWith<IOException> { implicit.put("webdavAutoSync", JsonPrimitive(false)) }
                assertEquals(original, implicit.data.value)
                assertFailsWith<IOException> { implicit.importFrom(importedFile) }
                assertEquals(original, implicit.data.value)
                assertEquals(original, ImplicitDataStore(FileSystem.SYSTEM, root).also { it.load() }.data.value)
                fs.failCommit = false
                implicit.put("webdavAutoSync", JsonPrimitive(false))
                assertEquals(JsonPrimitive(false), implicit.data.value["webdavAutoSync"])
            }
        }

    @Test
    fun failedSyncDoesNotApplyEitherSettingsOrHistory() =
        runBlocking {
            withStore { store, fs, _ ->
                store.addSearchHistory("local")
                val original = store.settings.value
                fs.failCommit = true
                assertFailsWith<IOException> {
                    store.applySyncSnapshot(
                        JsonObject(
                            mapOf(
                                "settings" to JsonObject(mapOf("color" to JsonPrimitive("green"))),
                                "searchHistory" to JsonArray(listOf(JsonPrimitive("remote"))),
                            ),
                        ),
                    )
                }
                assertEquals(original, store.settings.value)
                assertEquals(listOf("local"), store.searchHistory.value)
            }
        }
}

private suspend fun withStore(block: suspend (SettingsStore, CommitFailingFileSystem, Path) -> Unit) {
    val root =
        withContext(Dispatchers.IO) { Files.createTempDirectory("venera-settings-commit-test").toFile().toOkioPath() }
    val fs = CommitFailingFileSystem()
    try {
        block(SettingsStore(fs, root).also { it.load() }, fs, root)
    } finally {
        FileSystem.SYSTEM.deleteRecursively(root)
    }
}

private class CommitFailingFileSystem : ForwardingFileSystem(SYSTEM) {
    var failCommit = false
    var targetFile = "appdata.json"
    var beforeCommit: () -> Unit = {}

    override fun atomicMove(source: Path, target: Path) {
        if (source.name == "$targetFile.tmp") {
            beforeCommit()
            if (failCommit) throw IOException("Simulated settings commit failure")
        }
        super.atomicMove(source, target)
    }
}
