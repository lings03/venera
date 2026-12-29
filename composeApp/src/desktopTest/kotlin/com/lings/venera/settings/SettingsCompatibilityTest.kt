package com.lings.venera.settings

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsCompatibilityTest {
    private val fs = FileSystem.SYSTEM

    @Test
    fun anIncompatibleFieldDoesNotLoseTheDocumentOrOverwriteAnotherDevice() =
        withDirectory { root ->
            val file = root / "appdata.json"
            fs.write(file) {
                writeUtf8("\uFEFF")
                writeUtf8(
                    """
                    {
                      "futureRoot": {"id": 7},
                      "settings": {
                        "language": "zh-Hans-SG",
                        "theme_mode": "dark",
                        "initialPage": 2,
                        "enablePageAnimation": 0,
                        "downloadThreads": {"future": 9},
                        "futureField": [1,2,3],
                        "webdav": ["local","user","private"],
                      },
                      "searchHistory": ["query"],
                    }
                    """.trimIndent(),
                )
            }
            val store = SettingsStore(fs, root).also { it.load() }
            val loaded = store.settings.value
            assertEquals("zh_CN", loaded.language)
            assertEquals("dark", loaded.themeMode)
            assertEquals("2", loaded.initialPage)
            assertFalse(loaded.enablePageAnimation)
            assertEquals(AppSettings().downloadThreads, loaded.downloadThreads)
            assertEquals(listOf("local", "user", "private"), loaded.webdav)
            assertEquals(listOf("query"), store.searchHistory.value)
            assertTrue(loaded.deviceId.isNotBlank())

            store.update { it.copy(color = "green") }
            val saved = SettingsCodec.parseDocument(fs.read(file) { readUtf8() })
            val fields = saved.getValue("settings").jsonObject
            assertEquals(JsonPrimitive(7), saved.getValue("futureRoot").jsonObject["id"])
            assertEquals("[1,2,3]", fields.getValue("futureField").toString())
            assertEquals(JsonPrimitive(9), fields.getValue("downloadThreads").jsonObject["future"])
            val outgoing = store.syncSnapshot().getValue("settings").jsonObject
            assertFalse("futureField" in outgoing || "downloadThreads" in outgoing || "webdav" in outgoing)

            store.applySyncSnapshot(
                SettingsCodec.parseDocument("""{"settings":{"downloadThreads":3,"color":"blue"}}"""),
            )
            assertEquals("blue", store.settings.value.color)
            val afterSync = SettingsCodec.parseDocument(fs.read(file) { readUtf8() })
            assertEquals(fields["downloadThreads"], afterSync.getValue("settings").jsonObject["downloadThreads"])

            store.update { it.copy(downloadThreads = 8) }
            val reloaded = SettingsStore(fs, root).also { it.load() }
            assertEquals(8, reloaded.settings.value.downloadThreads)
            assertEquals(JsonPrimitive(8), reloaded.syncSnapshot().getValue("settings").jsonObject["downloadThreads"])
        }

    @Test
    fun clearingNullableSettingsSurvivesReloadAndSyncWithoutClearingDeviceLocalValues() =
        withDirectory { root ->
            val store = SettingsStore(fs, root).also { it.load() }
            store.update {
                it.copy(
                    quickFavorite = "folder",
                    defaultSearchTarget = "source",
                    searchSources = listOf("source"),
                    readerImageSaveDirectory = "/device/old",
                    followUpdatesFolder = "folder",
                )
            }
            store.update {
                it.copy(
                    quickFavorite = null,
                    defaultSearchTarget = null,
                    searchSources = null,
                    readerImageSaveDirectory = null,
                    followUpdatesFolder = null,
                )
            }
            val reloaded = SettingsStore(fs, root).also { it.load() }
            val settings = reloaded.settings.value
            assertNull(settings.quickFavorite)
            assertNull(settings.defaultSearchTarget)
            assertNull(settings.searchSources)
            assertNull(settings.readerImageSaveDirectory)
            assertNull(settings.followUpdatesFolder)
            val outgoing = reloaded.syncSnapshot()
            assertEquals(JsonNull, outgoing.getValue("settings").jsonObject["searchSources"])
            assertFalse("readerImageSaveDirectory" in outgoing.getValue("settings").jsonObject)

            val peer = SettingsStore(fs, root / "peer").also { it.load() }
            peer.update { it.copy(searchSources = listOf("other"), readerImageSaveDirectory = "/peer") }
            peer.applySyncSnapshot(outgoing)
            val peerSettings = SettingsStore(fs, root / "peer").also { it.load() }.settings.value
            assertNull(peerSettings.searchSources)
            assertEquals("/peer", peerSettings.readerImageSaveDirectory)
        }

    @Test
    fun incompatibleRemoteValuesInheritLocalSettingsAndValidValuesStillApply() =
        withDirectory { root ->
            val store = SettingsStore(fs, root).also { it.load() }
            store.update { it.copy(downloadThreads = 13, preloadImageCount = 15, followUpdatesFolders = listOf("A")) }
            store.applySyncSnapshot(
                SettingsCodec.parseDocument(
                    """
                    {"settings":{
                      "color":"purple", "enableTapToTurnPages":"0", "downloadThreads":[],
                      "preloadImageCount":null, "followUpdatesFolder":{"unknown":1}, "futureSetting":true
                    }}
                    """.trimIndent(),
                ),
            )
            val reloaded = SettingsStore(fs, root).also { it.load() }
            assertEquals(13, reloaded.settings.value.downloadThreads)
            assertEquals(15, reloaded.settings.value.preloadImageCount)
            assertEquals(listOf("A"), reloaded.settings.value.followUpdatesFolders)
            assertFalse(reloaded.settings.value.enableTapToTurnPages)
            assertEquals("purple", reloaded.settings.value.color)
            assertFalse("futureSetting" in fs.read(root / "appdata.json") { readUtf8() })
        }

    @Test
    fun preservesDamagedFilesBeforeReinitializingAndRejectsUnrelatedImports() =
        withDirectory { root ->
            fs.write(root / "appdata.json") { writeUtf8("broken primary") }
            fs.write(root / "appdata.json.bak") { writeUtf8("broken backup") }
            val store = SettingsStore(fs, root).also { it.load() }
            store.update { it.copy(color = "red") }
            store.update { it.copy(color = "green") }
            store.update { it.copy(color = "green") }
            store.clearSearchHistory()
            val broken = fs.list(root).filter { ".corrupt-" in it.name }.map { fs.read(it) { readUtf8() } }
            assertEquals(setOf("broken primary", "broken backup"), broken.toSet())
            val previous = SettingsCodec.parseDocument(fs.read(root / "appdata.json.bak") { readUtf8() })
            assertEquals(JsonPrimitive("red"), previous.getValue("settings").jsonObject["color"])
            val foreign = root / "other.json"
            fs.write(foreign) { writeUtf8("""{"unrelated":true}""") }
            assertFalse(store.importFrom(foreign))
            assertTrue(fs.exists(foreign))
            assertEquals("green", store.settings.value.color)
        }

    private fun withDirectory(block: suspend (Path) -> Unit) =
        runBlocking {
            val root = Files.createTempDirectory("venera-settings-compatibility").toFile().toOkioPath()
            try {
                block(root)
            } finally {
                fs.deleteRecursively(root)
            }
        }
}
