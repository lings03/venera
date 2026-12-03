package com.lings.venera.data

import com.lings.venera.core.AppResult
import com.lings.venera.model.CachedMemberChapter
import com.lings.venera.model.CollectionMemberSnapshot
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.collectionChapterId
import com.lings.venera.model.newCollectionMember
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ComicCollectionRepositoryTest {
    @Test
    fun editsRetainConcurrentCachesAndRemovedMembersCannotBeResurrected() =
        runBlocking<Unit> {
            val root = Files.createTempDirectory("venera-collection-").toFile().toOkioPath()
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val settings = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val repository = ComicCollectionRepository(settings, scope)
                val member = newCollectionMember(ComicReference(ComicKey("book", "source"), "Book", "cover"))
                val created =
                    assertIs<AppResult.Success<*>>(repository.create("Collection", listOf(member)))
                        .value as com.lings.venera.model.ComicCollection
                val snapshot =
                    CollectionMemberSnapshot(
                        "Refreshed",
                        "new-cover",
                        chapters =
                            listOf(
                                CachedMemberChapter("one", "One"),
                                CachedMemberChapter("two", "Two"),
                            ),
                    )
                assertIs<AppResult.Success<Unit>>(
                    repository.mergeMemberSnapshot(created.id, member.id, member.reference.key, snapshot),
                )
                assertIs<AppResult.Success<*>>(
                    repository.update(created.id, "Renamed", listOf(member.copy(label = "Volume 1")), 0),
                )
                val edited = repository.find(created.id)!!
                assertEquals(snapshot, edited.members.single().snapshot)
                assertEquals(
                    "Refreshed",
                    edited.members
                        .single()
                        .reference.title,
                )
                assertEquals("Volume 1", edited.members.single().label)
                val token = collectionChapterId(member, "one")
                assertIs<AppResult.Success<*>>(repository.resolveChapter(created.id, token))
                assertIs<AppResult.Success<*>>(repository.update(created.id, "Renamed", emptyList(), edited.revision))
                assertIs<AppResult.Success<Unit>>(
                    repository.mergeMemberSnapshot(created.id, member.id, member.reference.key, snapshot),
                )
                assertTrue(repository.find(created.id)!!.members.isEmpty())
                assertIs<AppResult.Failure>(repository.resolveChapter(created.id, token))
                assertIs<AppResult.Failure>(repository.update(created.id, "Renamed", listOf(member), 2))
                assertIs<AppResult.Success<Unit>>(repository.delete(created.id, 2))
                assertTrue(
                    SettingsStore(FileSystem.SYSTEM, root)
                        .also { it.load() }
                        .settings.value.comicCollections
                        .isEmpty(),
                )
            } finally {
                scope.cancel()
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }

    @Test
    fun sourceDeletedChaptersRetainOriginalMappingAcrossRestartWithoutIndexFallback() =
        runBlocking<Unit> {
            val root = Files.createTempDirectory("venera-collection-history-").toFile().toOkioPath()
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val settings = SettingsStore(FileSystem.SYSTEM, root).also { it.load() }
                val repository = ComicCollectionRepository(settings, scope)
                val member = newCollectionMember(ComicReference(ComicKey("book", "source"), "Book", "cover"))
                val created = (repository.create("Collection", listOf(member)) as AppResult.Success).value
                val first =
                    CollectionMemberSnapshot(
                        "Book",
                        "cover",
                        chapters =
                            listOf(
                                CachedMemberChapter("one", "One"),
                                CachedMemberChapter("two", "Two"),
                            ),
                    )
                repository.mergeMemberSnapshot(created.id, member.id, member.reference.key, first)
                repository.mergeMemberSnapshot(
                    created.id,
                    member.id,
                    member.reference.key,
                    first.copy(chapters = first.chapters.drop(1)),
                )
                val restored =
                    ComicCollectionRepository(SettingsStore(FileSystem.SYSTEM, root).also { it.load() }, scope)
                val origin =
                    (
                        restored.resolveChapter(
                            created.id,
                            collectionChapterId(member, "one"),
                        ) as AppResult.Success
                    ).value
                assertTrue(origin.retained)
                assertEquals("one", origin.chapterId)
                assertEquals(member.reference.key, origin.key)
                assertIs<AppResult.Failure>(restored.resolveChapter(created.id, "cc1_" + "0".repeat(64)))
            } finally {
                scope.cancel()
                FileSystem.SYSTEM.deleteRecursively(root)
            }
        }
}
