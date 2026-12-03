package com.lings.venera.settings

import com.lings.venera.core.AppJson
import com.lings.venera.model.CachedMemberChapter
import com.lings.venera.model.CollectionMember
import com.lings.venera.model.CollectionMemberSnapshot
import com.lings.venera.model.ComicCollection
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.collectionChapterId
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

class ComicCollectionSyncTest {
    @Test
    fun definitionsAreLibraryDataAndKeepStableIdentityAcrossSyncAndReload() =
        withStore { store, root ->
            var exclusions = ""
            SyncExclusionCategory.entries.forEach { exclusions = SyncExclusions.setSelected(exclusions, it, true) }
            val definition = definition()
            store.update { it.copy(comicCollections = listOf(definition), disableSyncFields = exclusions) }
            val outgoing = store.syncSnapshot()
            val fields = outgoing.getValue("settings").jsonObject
            assertTrue("comicCollections" in fields)
            assertFalse("chapterOrders" in fields)
            assertFalse(fields.getValue("comicCollections").toString().contains(root.toString()))
            store.update { it.copy(comicCollections = emptyList()) }
            store.applySyncSnapshot(outgoing)
            val restored =
                SettingsStore(
                    FileSystem.SYSTEM,
                    root,
                ).also { it.load() }.settings.value.comicCollections.single()
            assertEquals(definition, restored)
            val token = collectionChapterId(definition.members.single(), "chapter-a")
            assertEquals(68, token.length)
            assertEquals(token, collectionChapterId(restored.members.single(), "chapter-a"))
            assertEquals(definition.retiredMemberIds, restored.retiredMemberIds)
            assertEquals("baseline", restored.lastFollowSignature)
        }

    @Test
    fun omittedDefinitionsStayLocalWhileExplicitDeletionPropagates() =
        withStore { store, root ->
            val definition = definition()
            store.update { it.copy(comicCollections = listOf(definition)) }
            val oldFields = JsonObject(mapOf("color" to JsonPrimitive("purple")))
            store.applySyncSnapshot(JsonObject(mapOf("settings" to oldFields)))
            assertEquals(listOf(definition), store.settings.value.comicCollections)
            val empty = JsonObject(mapOf("comicCollections" to JsonArray(emptyList())))
            store.applySyncSnapshot(JsonObject(mapOf("settings" to empty)))
            val restored = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }.settings.value
            assertTrue(restored.comicCollections.isEmpty())
        }

    @Test
    fun explicitDefinitionExclusionProtectsBothDirections() =
        withStore { store, root ->
            val definition = definition()
            store.update { it.copy(comicCollections = listOf(definition), disableSyncFields = "comicCollections") }
            assertFalse("comicCollections" in store.syncSnapshot().getValue("settings").jsonObject)
            val remote = AppSettings(comicCollections = emptyList(), color = "purple")
            val fields = AppJson.encodeToJsonElement(AppSettings.serializer(), remote)
            store.applySyncSnapshot(JsonObject(mapOf("settings" to fields)))
            val restored = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }.settings.value
            assertEquals(listOf(definition), restored.comicCollections)
            assertEquals("purple", restored.color)
            assertEquals("comicCollections", restored.disableSyncFields)
        }

    private fun definition(): ComicCollection {
        val snapshot =
            CollectionMemberSnapshot(
                title = "Original book",
                cover = "https://example.invalid/cover.jpg",
                chapters = listOf(CachedMemberChapter("chapter-a", "Chapter A", "Volume 1")),
                updateTime = "2026-10-06",
                retainedChapters = listOf(CachedMemberChapter("old", "Downloaded older chapter")),
            )
        val reference = ComicReference(ComicKey("original-id", "original-source"), "Original book", snapshot.cover)
        val member = CollectionMember("22222222-2222-4222-8222-222222222222", reference, "Part one", snapshot)
        return ComicCollection(
            id = "11111111-1111-4111-8111-111111111111",
            name = "Collected volumes",
            members = listOf(member),
            createdAt = 1,
            revision = 4,
            lastFollowSignature = "baseline",
            retiredMemberIds = listOf("33333333-3333-4333-8333-333333333333"),
        )
    }

    private fun withStore(block: suspend (SettingsStore, Path) -> Unit) =
        runBlocking<Unit> {
            val root = Files.createTempDirectory("venera-collection-sync").toFile().toOkioPath()
            try {
                block(SettingsStore(FileSystem.SYSTEM, root).also { it.load() }, root)
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }
}
