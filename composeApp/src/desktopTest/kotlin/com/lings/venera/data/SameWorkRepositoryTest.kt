package com.lings.venera.data

import com.lings.venera.core.AppResult
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SameWorkRepositoryTest {
    private val a = ComicReference(ComicKey("id", "a"), "A", "cover-a")
    private val b = ComicReference(ComicKey("id", "b"), "B", "cover-b")
    private val c = ComicReference(ComicKey("id", "c"), "C", "cover-c")

    @Test
    fun concurrentReversedAddsAreIdempotentAndUnlinkOnlyRemovesSelectedPairAfterReload() =
        runBlocking {
            val root = Files.createTempDirectory("venera-same-work-").toFile().toOkioPath()
            try {
                val store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val repository = SameWorkRepository(store)
                (0..19)
                    .map { index ->
                        async {
                            if (index % 2 == 0) repository.addConfirmed(a, b) else repository.addConfirmed(b, a)
                        }
                    }.awaitAll()
                    .forEach { assertIs<AppResult.Success<Unit>>(it) }
                assertIs<AppResult.Success<Unit>>(repository.addConfirmed(a, c))
                assertEquals(2, repository.linksFor(a.key).size)
                assertEquals(listOf(a.key), repository.linksFor(b.key).mapNotNull { it.other(b.key)?.key })
                val reloaded = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val restored = SameWorkRepository(reloaded)
                val ab = restored.linksFor(b.key).single()
                assertIs<AppResult.Success<Unit>>(restored.removeConfirmed(ab.id))
                assertEquals(listOf(c), restored.linksFor(a.key).map { it.other(a.key) })
                assertTrue(restored.linksFor(b.key).isEmpty())
                assertIs<AppResult.Success<Unit>>(restored.removeConfirmed(restored.linksFor(c.key).single().id))
                assertTrue(
                    SettingsStore(FileSystem.SYSTEM, root)
                        .also { it.load() }
                        .settings.value.sameWorkLinks
                        .isEmpty(),
                )
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }

    @Test
    fun failedCommitPreservesDurableAndObservableLinksAndRetryWorks() =
        runBlocking {
            val root = Files.createTempDirectory("venera-same-work-failure-").toFile().toOkioPath()
            val fs = SameWorkFailingFileSystem()
            try {
                val store = SettingsStore(fs, root).also { it.load() }
                val repository = SameWorkRepository(store)
                assertIs<AppResult.Success<Unit>>(repository.addConfirmed(a, b))
                val before = store.settings.value.sameWorkLinks
                val bytes = FileSystem.SYSTEM.read(root / "appdata.json") { readByteString() }
                fs.fail = true
                assertIs<AppResult.Failure>(repository.addConfirmed(a, c))
                assertEquals(before, store.settings.value.sameWorkLinks)
                assertEquals(bytes, FileSystem.SYSTEM.read(root / "appdata.json") { readByteString() })
                assertIs<AppResult.Failure>(repository.removeConfirmed(before.single().id))
                assertEquals(
                    before,
                    SettingsStore(FileSystem.SYSTEM, root)
                        .also { it.load() }
                        .settings.value.sameWorkLinks,
                )
                fs.fail = false
                assertIs<AppResult.Success<Unit>>(repository.addConfirmed(a, c))
                assertEquals(2, repository.linksFor(a.key).size)
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }

    @Test
    fun invalidPairsNeverWriteSettings() =
        runBlocking {
            val root = Files.createTempDirectory("venera-same-work-invalid-").toFile().toOkioPath()
            try {
                val store = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val repository = SameWorkRepository(store)
                val bytes = FileSystem.SYSTEM.read(root / "appdata.json") { readByteString() }
                assertIs<AppResult.Failure>(repository.addConfirmed(a, a))
                assertIs<AppResult.Failure>(repository.addConfirmed(a, a.copy(key = a.key.copy(id = "other"))))
                assertEquals(bytes, FileSystem.SYSTEM.read(root / "appdata.json") { readByteString() })
            } finally {
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }
}

private class SameWorkFailingFileSystem : ForwardingFileSystem(FileSystem.SYSTEM) {
    var fail = false

    override fun atomicMove(source: Path, target: Path) {
        if (fail && source.name == "appdata.json.tmp") throw IOException("Injected link commit failure")
        super.atomicMove(source, target)
    }
}
