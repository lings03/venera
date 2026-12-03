package com.lings.venera.settings

import com.lings.venera.data.followUpdateScope
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FollowScopeSyncCompatibilityTest {
    @Test
    fun legacyScalarReplacesMultiFolderAllFolderAndDisabledScopesAfterReload() =
        runBlocking {
            for (allFolders in listOf(false, true)) {
                for (selection in listOf(emptyList(), listOf("A", "B"))) {
                    withStore { store, reload ->
                        store.update {
                            it.copy(
                                followUpdatesFolders = selection,
                                followUpdatesAllFolders = allFolders,
                                followUpdatesIntervalHours = 6,
                            )
                        }
                        store.applySyncSnapshot(snapshot("followUpdatesFolder" to JsonPrimitive("C")))
                        val settings = reload().settings.value
                        assertEquals(setOf("C"), settings.followUpdateScope().folderNames)
                        assertFalse(settings.followUpdateScope().allFolders)
                        assertEquals(6, settings.followUpdatesIntervalHours)
                    }
                }
            }
        }

    @Test
    fun missingLegacyScopeDoesNotDisableButExplicitNullDoes() =
        runBlocking {
            withStore { store, reload ->
                store.update { it.copy(followUpdatesFolders = listOf("A", "B"), followUpdatesAllFolders = true) }
                store.applySyncSnapshot(snapshot("color" to JsonPrimitive("purple")))
                assertTrue(
                    reload()
                        .settings.value
                        .followUpdateScope()
                        .allFolders,
                )
                store.applySyncSnapshot(snapshot("followUpdatesFolder" to JsonNull))
                assertFalse(
                    reload()
                        .settings.value
                        .followUpdateScope()
                        .isEnabled,
                )
            }
        }

    @Test
    fun modernScopeWinsOverCompatibilityScalarAndRemainsExplicitlyDisabled() =
        runBlocking {
            withStore { store, reload ->
                store.update { it.copy(followUpdatesFolders = listOf("A", "B"), followUpdatesAllFolders = true) }
                store.applySyncSnapshot(
                    snapshot(
                        "followUpdatesFolder" to JsonPrimitive("C"),
                        "followUpdatesFolders" to JsonArray(emptyList()),
                        "followUpdatesAllFolders" to JsonPrimitive(false),
                    ),
                )
                assertFalse(
                    reload()
                        .settings.value
                        .followUpdateScope()
                        .isEnabled,
                )
            }
        }

    @Test
    fun legacyExcludedScopeCannotBeReenabledByLegacySnapshot() =
        runBlocking {
            withStore { store, reload ->
                store.update {
                    it.copy(followUpdatesFolders = emptyList(), disableSyncFields = "followUpdatesFolder")
                }
                store.applySyncSnapshot(snapshot("followUpdatesFolder" to JsonPrimitive("C")))
                assertFalse(
                    reload()
                        .settings.value
                        .followUpdateScope()
                        .isEnabled,
                )
            }
        }

    private fun snapshot(vararg fields: Pair<String, JsonElement>): JsonObject =
        JsonObject(mapOf("settings" to JsonObject(fields.toMap())))

    private suspend fun withStore(block: suspend (SettingsStore, suspend () -> SettingsStore) -> Unit) {
        val directory = Files.createTempDirectory("venera-follow-scope-sync").toFile().toOkioPath()
        try {
            val store = SettingsStore(FileSystem.SYSTEM, directory).also { it.load() }
            block(store) { SettingsStore(FileSystem.SYSTEM, directory).also { it.load() } }
        } finally {
            FileSystem.SYSTEM.deleteRecursively(directory)
        }
    }
}
