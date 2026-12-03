package com.lings.venera.settings

import com.lings.venera.model.ReaderPreloadScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsStoreTest {
    @Test
    fun normalizesLegacyEnumCasingAndUnsafeRanges() =
        runBlocking {
            val root = Files.createTempDirectory("venera-settings-normalize-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            try {
                fileSystem.write(root / "appdata.json") {
                    writeUtf8(
                        """
                        {
                          "settings": {
                            "comicDisplayMode": "BRIEF",
                            "comicListDisplayMode": "Continuous",
                            "readerMode": "CONTINUOUSTOPTobottom",
                            "quickCollectImage": "doubletap",
                            "bottomNavigationStyle": "FLOATING",
                            "themePaletteStyle": "EXPRESSIVE",
                            "themeColorSpec": "2021",
                            "initialPage": 9,
                            "downloadThreads": 200,
                            "comicSpecificSettings": {
                              "comic@source": {
                                "enabled": true,
                                "readerMode": "GALLERYTOPTOBOTTOM"
                              }
                            }
                          }
                        }
                        """.trimIndent(),
                    )
                }

                val store = SettingsStore(fileSystem, root).also { it.load() }
                val settings = store.settings.value
                assertEquals("brief", settings.comicDisplayMode)
                assertEquals("continuous", settings.comicListDisplayMode)
                assertEquals("continuousTopToBottom", settings.readerMode)
                assertEquals("DoubleTap", settings.quickCollectImage)
                assertEquals("floating", settings.bottomNavigationStyle)
                assertEquals("expressive", settings.themePaletteStyle)
                assertEquals("2021", settings.themeColorSpec)
                assertEquals("3", settings.initialPage)
                assertEquals(32, settings.downloadThreads)
                assertEquals(
                    "galleryTopToBottom",
                    settings.effectiveReaderSettings("comic", "source").readerMode,
                )
            } finally {
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun usesTonalSpotAsTheDefaultPalette() {
        val settings = AppSettings().normalized()
        assertEquals("white", settings.color)
        assertEquals(false, settings.dynamicColorEnabled)
        assertEquals("tonalSpot", settings.themePaletteStyle)
        assertEquals("2025", settings.themeColorSpec)
        assertEquals("system", settings.readerBackgroundMode)
        assertEquals(6, settings.preloadImageCount)
        assertEquals(ReaderPreloadScope.PreviousAndNextChapters.storageValue, settings.readerPreloadScope)
        assertFalse(settings.showReaderInfoBackground)
        assertEquals("light", AppSettings(readerBackgroundMode = "LIGHT").normalized().readerBackgroundMode)
        assertEquals(
            ReaderPreloadScope.PreviousAndNextChapters.storageValue,
            AppSettings(readerPreloadScope = "unsupported").normalized().readerPreloadScope,
        )
    }

    @Test
    fun comicPagesKeepTheDefaultCapturedOnFirstEntry() {
        val initialized =
            AppSettings(comicDisplayMode = "brief")
                .initializeExplorePageDisplayMode("source", 0)
                .initializeFavoriteFolderDisplayMode("folder")
                .copy(comicDisplayMode = "detailed")

        assertEquals("brief", initialized.explorePageDisplayMode("source", 0))
        assertEquals("brief", initialized.favoriteFolderDisplayMode("folder"))
        assertEquals("detailed", initialized.explorePageDisplayMode("source", 1))
        assertEquals("detailed", initialized.favoriteFolderDisplayMode("another-folder"))
        assertEquals(
            "detailed",
            initialized.toggleFavoriteFolderDisplayMode("folder").favoriteFolderDisplayMode("folder"),
        )
    }

    @Test
    fun importsPreviousInstallationStoresExplicitly() =
        runBlocking {
            val root = Files.createTempDirectory("venera-settings-import-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            val legacy = root / "legacy"
            val current = root / "current"
            try {
                val legacySettings = SettingsStore(fileSystem, legacy).also { it.load() }
                legacySettings.update { settings -> settings.copy(color = "purple", language = "zh_TW") }
                legacySettings.addSearchHistory("legacy search")
                val legacyImplicit = ImplicitDataStore(fileSystem, legacy).also { it.load() }
                legacyImplicit.put("legacyFlag", JsonPrimitive(true))
                val legacyAuth = AuthStore(fileSystem, legacy)
                legacyAuth.setPin("2468")

                val settings = SettingsStore(fileSystem, current).also { it.load() }
                val implicit = ImplicitDataStore(fileSystem, current).also { it.load() }
                val auth = AuthStore(fileSystem, current).also { it.load() }
                assertTrue(settings.importFrom(legacy / "appdata.json"))
                assertTrue(implicit.importFrom(legacy / "implicitData.json"))
                assertTrue(auth.importFrom(legacy / "auth.json"))

                assertEquals("purple", settings.settings.value.color)
                assertEquals("zh_TW", settings.settings.value.language)
                assertEquals(listOf("legacy search"), settings.searchHistory.value)
                assertEquals(JsonPrimitive(true), implicit.data.value["legacyFlag"])
                assertTrue(auth.verifyPin("2468"))
            } finally {
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun writesReaderSettingsToTheActiveOverrideLayer() {
        val deviceSettings =
            AppSettings(deviceId = "device")
                .withDeviceReaderSettingsEnabled(true)
                .withReaderSetting(
                    key = "readerMode",
                    value = JsonPrimitive("continuousTopToBottom"),
                    comicId = "comic",
                    sourceKey = "source",
                )

        assertEquals("galleryLeftToRight", deviceSettings.readerMode)
        assertEquals(
            "continuousTopToBottom",
            deviceSettings.effectiveReaderSettings("comic", "source").readerMode,
        )

        val comicSettings =
            deviceSettings
                .withComicReaderSettingsEnabled("comic", "source", true)
                .withReaderSetting(
                    key = "readerMode",
                    value = JsonPrimitive("galleryTopToBottom"),
                    comicId = "comic",
                    sourceKey = "source",
                )

        assertEquals("galleryTopToBottom", comicSettings.effectiveReaderSettings("comic", "source").readerMode)
        assertEquals(
            "continuousTopToBottom",
            comicSettings.effectiveReaderSettings("other", "source").readerMode,
        )
        assertFalse(comicSettings.comicSpecificSettings.getValue("comic@source").isEmpty())
    }

    @Test
    fun keepsPreviousSettingsAndAuthFilesForRecovery() =
        runBlocking {
            val root = Files.createTempDirectory("venera-settings-recovery-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            try {
                val settings = SettingsStore(fileSystem, root).also { it.load() }
                settings.update { current -> current.copy(color = "red") }
                settings.update { current -> current.copy(color = "blue") }
                assertTrue(fileSystem.exists(root / "appdata.json.bak"))
                fileSystem.write(root / "appdata.json") { writeUtf8("invalid") }

                val recoveredSettings = SettingsStore(fileSystem, root).also { it.load() }
                assertEquals("red", recoveredSettings.settings.value.color)
                assertTrue(fileSystem.exists(root / "appdata.json.bak"))
                assertEquals(
                    "red",
                    SettingsStore(fileSystem, root)
                        .also { it.load() }
                        .settings.value.color,
                )

                val auth = AuthStore(fileSystem, root)
                auth.setPin("1234")
                auth.setPin("5678")
                assertTrue(fileSystem.exists(root / "auth.json.bak"))
                fileSystem.write(root / "auth.json") { writeUtf8("invalid") }

                val recoveredAuth = AuthStore(fileSystem, root).also { it.load() }
                assertTrue(recoveredAuth.verifyPin("1234"))
                assertTrue(fileSystem.exists(root / "auth.json.bak"))
            } finally {
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun concurrentUpdatesDoNotOverwriteEachOther() =
        runBlocking {
            val root = Files.createTempDirectory("venera-settings-concurrency-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            try {
                val settings = SettingsStore(fileSystem, root).also { it.load() }
                val implicitData = ImplicitDataStore(fileSystem, root).also { it.load() }
                coroutineScope {
                    (0 until 40)
                        .map { index ->
                            async {
                                settings.update { current ->
                                    current.copy(
                                        dnsOverrides = current.dnsOverrides + ("host-$index" to "192.0.2.$index"),
                                    )
                                }
                                implicitData.put("key-$index", JsonPrimitive(index))
                            }
                        }.awaitAll()
                }

                val reloadedSettings = SettingsStore(fileSystem, root).also { it.load() }
                val reloadedImplicitData = ImplicitDataStore(fileSystem, root).also { it.load() }
                assertEquals(40, reloadedSettings.settings.value.dnsOverrides.size)
                assertEquals(
                    40,
                    reloadedImplicitData.data.value.keys
                        .count { key -> key.startsWith("key-") },
                )
            } finally {
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun contentAndFavoritePreferencesSurviveReload() =
        runBlocking {
            val root = Files.createTempDirectory("venera-content-settings-test").toFile().toOkioPath()
            val fileSystem = FileSystem.SYSTEM
            try {
                val store = SettingsStore(fileSystem, root).also { it.load() }
                store.update { current ->
                    current.copy(
                        explorePages = listOf(JsonPrimitive("source:1"), JsonPrimitive("source:0")),
                        categories = listOf(JsonPrimitive("__none__")),
                        favorites = listOf(JsonPrimitive("source")),
                        searchSources = emptyList(),
                        comicDisplayMode = "brief",
                        favoriteFolderDisplayModes = mapOf("folder" to "detailed"),
                        localFavoritesFirst = false,
                        autoCloseFavoritePanel = true,
                        autoFavoriteCover = false,
                        showImageFavoritesChart = false,
                    )
                }

                val reloaded = SettingsStore(fileSystem, root).also { it.load() }.settings.value
                assertEquals(
                    listOf(JsonPrimitive("source:1"), JsonPrimitive("source:0")),
                    reloaded.explorePages,
                )
                assertEquals(listOf(JsonPrimitive("__none__")), reloaded.categories)
                assertEquals(listOf(JsonPrimitive("source")), reloaded.favorites)
                assertEquals(emptyList(), reloaded.searchSources)
                assertEquals("brief", reloaded.comicDisplayMode)
                assertEquals("detailed", reloaded.favoriteFolderDisplayMode("folder"))
                assertFalse(reloaded.localFavoritesFirst)
                assertTrue(reloaded.autoCloseFavoritePanel)
                assertFalse(reloaded.autoFavoriteCover)
                assertFalse(reloaded.showImageFavoritesChart)
            } finally {
                fileSystem.deleteRecursively(root)
            }
        }
}

class SearchHistoryStoreTest {
    @Test
    fun entriesPersistAlongsideTheLegacyKeywordList() =
        runBlocking {
            val root = Files.createTempDirectory("venera-search-history-test").toFile().toOkioPath()
            try {
                val store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                store.addSearchHistory(" q ", "src", listOf("1"))
                store.addSearchHistory("q")
                store.addSearchHistory("q", "src", listOf("1"))
                assertEquals(
                    listOf(
                        SearchHistoryEntry("q", "src", listOf("1")),
                        SearchHistoryEntry("q"),
                    ),
                    store.searchHistoryEntries.value.map { it.copy(time = 0) },
                )
                assertEquals(listOf("q"), store.searchHistory.value)
                val reloaded = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                assertEquals(store.searchHistoryEntries.value, reloaded.searchHistoryEntries.value)
                val text = FileSystem.SYSTEM.read(root / "appdata.json") { readUtf8() }
                assertTrue("\"searchHistory\":" in text.replace(" ", "") && "searchHistoryEntries" in text)
                val snapshot = reloaded.syncSnapshot()
                assertTrue("searchHistory" in snapshot && "searchHistoryEntries" in snapshot)
                reloaded.removeSearchHistoryEntry(SearchHistoryEntry("q"))
                assertEquals(listOf("src"), reloaded.searchHistoryEntries.value.map { it.sourceKey })
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }
}
