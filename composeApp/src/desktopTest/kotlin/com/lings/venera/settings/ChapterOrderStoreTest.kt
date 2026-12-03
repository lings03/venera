package com.lings.venera.settings

import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters.ChapterGroup
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ChapterOrderStoreTest {
    @Test
    fun customOrderReloadsSyncsAndExplicitEmptyMapDoesNotResurrectAfterReset() =
        runBlocking {
            val root = Files.createTempDirectory("chapter-order").toFile().toOkioPath()
            val peerRoot = Files.createTempDirectory("chapter-order-peer").toFile().toOkioPath()
            try {
                val groups = listOf(ChapterGroup("", listOf(ComicChapter("a", "1"), ComicChapter("b", "2"))))
                val preference = null.withGroupOrder(groups, 0, ChapterOrderMode.Manual, listOf("b", "a"))
                var store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                store.update { it.withChapterOrder("comic", "source", preference) }
                store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                assertEquals(preference, store.settings.value.chapterOrderFor("comic", "source"))
                val peer = SettingsStore(FileSystem.SYSTEM, peerRoot).also { it.load() }
                peer.applySyncSnapshot(store.syncSnapshot())
                assertEquals(preference, peer.settings.value.chapterOrderFor("comic", "source"))
                store.update { it.withChapterOrder("comic", "source", ChapterOrderPreference()) }
                store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                assertEquals(emptyMap(), store.settings.value.chapterOrders)
                peer.applySyncSnapshot(store.syncSnapshot())
                assertEquals(emptyMap(), peer.settings.value.chapterOrders)
                store.update {
                    it.copy(
                        disableSyncFields = SyncExclusions.setSelected("", SyncExclusionCategory.Reading, true),
                    )
                }
                assertFalse("chapterOrders" in store.syncSnapshot().getValue("settings").jsonObject)
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
                FileSystem.SYSTEM.deleteRecursively(peerRoot)
            }
        }
}
