package com.lings.venera.settings

import com.lings.venera.core.AppJson
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.SameWorkLink
import com.lings.venera.model.normalizeSameWorkLinks
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SameWorkSyncTest {
    @Test
    fun linksRemainLibraryDataWhenPreferenceCategoriesAreExcluded() =
        withStore { store, _ ->
            var exclusions = ""
            SyncExclusionCategory.entries.forEach { category ->
                exclusions = SyncExclusions.setSelected(exclusions, category, true)
            }
            store.update { it.copy(sameWorkLinks = listOf(link()), disableSyncFields = exclusions) }
            val outgoing = store.syncSnapshot().getValue("settings").jsonObject
            assertTrue("sameWorkLinks" in outgoing)
            assertFalse("chapterOrders" in outgoing)
            val remote = AppSettings(sameWorkLinks = listOf(link("remote")))
            store.applySyncSnapshot(snapshot(remote))
            assertEquals(normalizeSameWorkLinks(remote.sameWorkLinks), store.settings.value.sameWorkLinks)
        }

    @Test
    fun linksRoundTripAndReloadWithoutMovingReaderSettings() =
        withStore { store, root ->
            val expected = normalizeSameWorkLinks(listOf(link()))
            store.update { it.copy(sameWorkLinks = expected, readerMode = "galleryRightToLeft") }
            val outgoing = store.syncSnapshot()
            store.update { it.copy(sameWorkLinks = emptyList()) }
            store.applySyncSnapshot(outgoing)
            val reloaded = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }.settings.value
            assertEquals(expected, reloaded.sameWorkLinks)
            assertEquals("galleryRightToLeft", reloaded.readerMode)
        }

    @Test
    fun olderPeerOmissionPreservesLinksAndExplicitEmptyClearsThem() =
        withStore { store, root ->
            val expected = normalizeSameWorkLinks(listOf(link()))
            store.update { it.copy(sameWorkLinks = expected) }
            val oldFields = JsonObject(mapOf("color" to JsonPrimitive("purple")))
            store.applySyncSnapshot(JsonObject(mapOf("settings" to oldFields)))
            val retained =
                SettingsStore(FileSystem.SYSTEM, root)
                    .also { it.load() }
                    .settings.value.sameWorkLinks
            assertEquals(expected, retained)
            val emptyLinks = JsonObject(mapOf("sameWorkLinks" to JsonArray(emptyList())))
            store.applySyncSnapshot(JsonObject(mapOf("settings" to emptyLinks)))
            val cleared =
                SettingsStore(FileSystem.SYSTEM, root)
                    .also { it.load() }
                    .settings.value.sameWorkLinks
            assertEquals(emptyList(), cleared)
        }

    @Test
    fun explicitFieldExclusionProtectsLinksInBothDirections() =
        withStore { store, root ->
            val expected = normalizeSameWorkLinks(listOf(link()))
            store.update { it.copy(sameWorkLinks = expected, disableSyncFields = "sameWorkLinks,futureField") }
            assertFalse("sameWorkLinks" in store.syncSnapshot().getValue("settings").jsonObject)
            store.applySyncSnapshot(snapshot(AppSettings(sameWorkLinks = listOf(link("remote")), color = "purple")))
            val reloaded = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }.settings.value
            assertEquals(expected, reloaded.sameWorkLinks)
            assertEquals("purple", reloaded.color)
            assertEquals("sameWorkLinks,futureField", reloaded.disableSyncFields)
        }

    private fun snapshot(settings: AppSettings): JsonObject =
        JsonObject(mapOf("settings" to AppJson.encodeToJsonElement(AppSettings.serializer(), settings)))

    private fun link(suffix: String = "local") =
        SameWorkLink(
            first = ComicReference(ComicKey("comic-$suffix", "source-a"), "First work", ""),
            second = ComicReference(ComicKey("peer-$suffix", "source-b"), "Second work", ""),
            createdAt = 42L,
        )

    private fun withStore(block: suspend (SettingsStore, Path) -> Unit) =
        runBlocking<Unit> {
            val root = Files.createTempDirectory("venera-same-work-sync").toFile().toOkioPath()
            try {
                block(SettingsStore(FileSystem.SYSTEM, root).also { it.load() }, root)
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }
}
