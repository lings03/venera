package com.lings.venera.settings

import com.lings.venera.core.AppJson
import com.lings.venera.source.SourceRepository
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SyncExclusionsStoreTest {
    @Test
    fun previousAppearanceSelectionKeepsTheHomeLayoutLocalUntilCleared() =
        runBlocking {
            val root = Files.createTempDirectory("venera-appearance-legacy").toFile().toOkioPath()
            try {
                val category = SyncExclusionCategory.Appearance
                val legacy = (category.fields - "homeSectionModes").joinToString(",")
                assertTrue(SyncExclusions.isSelected(legacy, category))
                assertFalse("homeSectionModes" in SyncExclusions.excludedFields("theme_mode,color"))
                val store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val layout = mapOf("history" to "text")
                store.update { it.copy(disableSyncFields = legacy, homeSectionModes = layout) }
                assertFalse("homeSectionModes" in store.syncSnapshot().getValue("settings").jsonObject)
                val remote = SettingsCodec.parseDocument("""{"settings":{"homeSectionModes":{}}}""")
                store.applySyncSnapshot(remote)
                assertEquals(layout, store.settings.value.homeSectionModes)
                store.update { it.copy(disableSyncFields = SyncExclusions.setSelected(legacy, category, false)) }
                store.applySyncSnapshot(remote)
                assertTrue(
                    store.settings.value.homeSectionModes
                        .isEmpty(),
                )
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }

    @Test
    fun legacyRepositoryExclusionProtectsNewRepositoryFieldsInBothDirections() =
        runBlocking {
            val root = Files.createTempDirectory("venera-repository-exclusions").toFile().toOkioPath()
            try {
                val store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val local = SourceRepository("local", "Local", "https://local.example/index.json")
                store.update {
                    it.copy(
                        comicSourceListUrl = local.url,
                        comicSourceRepositories = listOf(local),
                        comicSourceRepositoriesMigrated = true,
                        disableSyncFields = "comicSourceListUrl,futureOption",
                    )
                }
                val fields = setOf("comicSourceListUrl", "comicSourceRepositories", "comicSourceRepositoriesMigrated")
                assertTrue(fields.none { it in store.syncSnapshot().getValue("settings").jsonObject })
                val remote =
                    AppSettings(
                        comicSourceListUrl = "https://remote.example/index.json",
                        comicSourceRepositories = emptyList(),
                        comicSourceRepositoriesMigrated = false,
                        color = "purple",
                    )
                store.applySyncSnapshot(
                    JsonObject(mapOf("settings" to AppJson.encodeToJsonElement(AppSettings.serializer(), remote))),
                )
                val reloaded = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }.settings.value
                assertEquals(listOf(local), reloaded.comicSourceRepositories)
                assertEquals(local.url, reloaded.comicSourceListUrl)
                assertTrue(reloaded.comicSourceRepositoriesMigrated)
                assertEquals("purple", reloaded.color)
                assertEquals("comicSourceListUrl,futureOption", reloaded.disableSyncFields)
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }

    @Test
    fun excludedFieldsAndSearchHistoryAreProtectedInBothDirectionsAfterReload() =
        runBlocking {
            val root = Files.createTempDirectory("venera-sync-exclusions").toFile().toOkioPath()
            try {
                var store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val exclusions =
                    SyncExclusions.setSelected("futureField,searchHistory", SyncExclusionCategory.Appearance, true)
                store.update { it.copy(color = "purple", disableSyncFields = exclusions) }
                store.addSearchHistory("local-only")
                store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val upload = store.syncSnapshot()
                assertFalse("searchHistory" in upload)
                assertFalse("color" in upload.getValue("settings").jsonObject)
                store.applySyncSnapshot(
                    JsonObject(
                        mapOf(
                            "settings" to
                                JsonObject(
                                    mapOf(
                                        "color" to JsonPrimitive("green"),
                                        "disableSyncFields" to JsonPrimitive(""),
                                        "downloadThreads" to JsonPrimitive(3),
                                        "webdav" to JsonArray(listOf(JsonPrimitive("remote-secret"))),
                                    ),
                                ),
                            "searchHistory" to JsonArray(listOf(JsonPrimitive("remote-query"))),
                        ),
                    ),
                )
                assertEquals("purple", store.settings.value.color)
                assertEquals(exclusions, store.settings.value.disableSyncFields)
                assertEquals(listOf("local-only"), store.searchHistory.value)
                assertEquals(3, store.settings.value.downloadThreads)
                assertEquals(emptyList(), store.settings.value.webdav)
                val reloaded = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                assertEquals(exclusions, reloaded.settings.value.disableSyncFields)
                assertEquals(listOf("local-only"), reloaded.searchHistory.value)
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }

    @Test
    fun legacyFollowUpdatesExclusionProtectsMigratedSettingsInBothDirections() =
        runBlocking {
            val root = Files.createTempDirectory("venera-sync-legacy-follow-ups").toFile().toOkioPath()
            try {
                val store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val exclusions = "followUpdatesFolder,futureOption"
                store.update {
                    it.copy(
                        disableSyncFields = exclusions,
                        followUpdatesFolder = "local-folder",
                        followUpdatesFolders = listOf("local-folder", "another-local-folder"),
                        followUpdatesAllFolders = true,
                        followUpdatesIntervalHours = 6,
                    )
                }
                val local = store.settings.value
                val outgoing = store.syncSnapshot().getValue("settings").jsonObject
                val followUpdatesFields =
                    setOf(
                        "followUpdatesFolder",
                        "followUpdatesFolders",
                        "followUpdatesAllFolders",
                        "followUpdatesIntervalHours",
                    )
                assertTrue(followUpdatesFields.none { it in outgoing })
                store.applySyncSnapshot(
                    JsonObject(
                        mapOf(
                            "settings" to
                                JsonObject(
                                    mapOf(
                                        "followUpdatesFolder" to JsonPrimitive("remote-folder"),
                                        "followUpdatesFolders" to JsonArray(listOf(JsonPrimitive("remote-folder"))),
                                        "followUpdatesAllFolders" to JsonPrimitive(false),
                                        "followUpdatesIntervalHours" to JsonPrimitive(72),
                                        "disableSyncFields" to JsonPrimitive(""),
                                        "color" to JsonPrimitive("green"),
                                    ),
                                ),
                        ),
                    ),
                )
                val reloaded = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }.settings.value
                assertEquals(local.followUpdatesFolder, reloaded.followUpdatesFolder)
                assertEquals(local.followUpdatesFolders, reloaded.followUpdatesFolders)
                assertEquals(local.followUpdatesAllFolders, reloaded.followUpdatesAllFolders)
                assertEquals(local.followUpdatesIntervalHours, reloaded.followUpdatesIntervalHours)
                assertEquals(exclusions, reloaded.disableSyncFields)
                assertEquals("green", reloaded.color)
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }

    @Test
    fun peerOmissionPreservesLocalHistoryAndExplicitEmptyStillClears() =
        runBlocking {
            val root = Files.createTempDirectory("venera-sync-history").toFile().toOkioPath()
            try {
                val store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                store.addSearchHistory("local")
                store.applySyncSnapshot(JsonObject(mapOf("settings" to JsonObject(emptyMap()))))
                assertEquals(listOf("local"), store.searchHistory.value)
                store.applySyncSnapshot(JsonObject(mapOf("searchHistory" to JsonArray(emptyList()))))
                assertEquals(emptyList(), store.searchHistory.value)
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }
}
