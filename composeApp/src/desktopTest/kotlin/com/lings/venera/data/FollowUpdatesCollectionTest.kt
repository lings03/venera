package com.lings.venera.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppResult
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.COLLECTION_SOURCE_KEY
import com.lings.venera.model.CollectionMember
import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters
import com.lings.venera.model.ComicCollection
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.collectionFollowSignature
import com.lings.venera.model.collectionSnapshot
import com.lings.venera.model.newCollectionMember
import com.lings.venera.platform.AppPaths
import com.lings.venera.settings.ImplicitDataStore
import com.lings.venera.settings.SettingsStore
import com.lings.venera.source.CollectionComicSourceService
import com.lings.venera.source.ComicSourceService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toOkioPath
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class FollowUpdatesCollectionTest {
    @Test
    fun earlierDatedMemberChapterChangeIsDetectedWithoutChangingDisplayDate() =
        runBlocking {
            withFixture { fixture ->
                val collection = fixture.create()
                assertEquals(FollowUpdatesReport(1, 0, 0), fixture.check())
                val baseline = fixture.current().lastFollowSignature
                assertNotNull(baseline)
                fixture.source.responses[B] = AppResult.Success(details(B, 2))

                // Opening details can discover chapters but must never acknowledge their update.
                assertIs<AppResult.Success<ComicDetails>>(
                    fixture.collectionsSource.loadDetails(COLLECTION_SOURCE_KEY, collection.id),
                )
                assertEquals(baseline, fixture.current().lastFollowSignature)
                assertNotEquals(baseline, collectionFollowSignature(fixture.current()))
                fixture.source.requested.clear()

                assertEquals(FollowUpdatesReport(1, 1, 0), fixture.check())
                assertEquals(setOf(A, B), fixture.source.requested.toSet())
                assertEquals(2, fixture.source.requested.size)
                assertTrue(fixture.copies().all { it.hasNewUpdate })
                assertTrue(fixture.copies().all { it.lastUpdateTime == LATEST_DATE })
                assertEquals(collectionFollowSignature(fixture.current()), fixture.current().lastFollowSignature)
                assertEquals(FollowUpdatesReport(1, 0, 0), fixture.check())
                assertTrue(fixture.copies().all { it.hasNewUpdate })
            }
        }

    @Test
    fun labelsNamesAndMemberOrderDoNotReportUpdates() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                fixture.check()
                val original = fixture.current()
                assertIs<AppResult.Success<ComicCollection>>(
                    fixture.collections.update(
                        original.id,
                        "Renamed collection",
                        original.members.reversed().map { it.copy(label = "Renamed ${it.id}") },
                        original.revision,
                    ),
                )

                assertEquals(FollowUpdatesReport(1, 0, 0), fixture.check())
                assertEquals(original.lastFollowSignature, fixture.current().lastFollowSignature)
                assertTrue(fixture.copies().none { it.hasNewUpdate })
            }
        }

    @Test
    fun cachedFailedMemberDoesNotHideAnotherMembersUpdateInAnyFolder() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                fixture.addCopy(SECOND_FOLDER)
                fixture.addCopy(UNFOLLOWED_FOLDER)
                fixture.settings.update { it.copy(followUpdatesFolders = listOf(FOLDER, SECOND_FOLDER)) }
                fixture.check()
                val before =
                    fixture
                        .current()
                        .members
                        .first { it.reference.key.id == A }
                        .snapshot
                fixture.source.responses[A] = AppResult.Failure("HTTP 404 Not Found")
                fixture.source.responses[B] = AppResult.Success(details(B, 2))
                fixture.source.requested.clear()
                val progress = mutableListOf<FollowUpdateProgress>()

                assertEquals(FollowUpdatesReport(1, 1, 1), fixture.check { progress += it })
                assertEquals(
                    before,
                    fixture
                        .current()
                        .members
                        .first { it.reference.key.id == A }
                        .snapshot,
                )
                assertEquals(setOf(A, B), fixture.source.requested.toSet())
                assertEquals(2, fixture.source.requested.size)
                assertEquals(3, fixture.copies().size)
                assertTrue(fixture.copies().all { it.hasNewUpdate && !it.isUnavailableForFollowUpdates })
                assertTrue(fixture.copies().all { it.lastUpdateTime == LATEST_DATE })
                assertEquals(
                    1,
                    fixture
                        .copies()
                        .map { it.lastCheckTime }
                        .distinct()
                        .size,
                )
                assertTrue(progress.last().updated)
                assertNotNull(progress.last().error)
                assertEquals(listOf(0, 1), progress.map { it.current })
            }
        }

    @Test
    fun unknownMemberDoesNotPermanentlyBlockKnownMembersUpdates() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                fixture.source.responses[A] = AppResult.Failure("HTTP 404 Not Found")
                assertEquals(FollowUpdatesReport(1, 0, 1), fixture.check())
                assertNull(
                    fixture
                        .current()
                        .members
                        .first { it.reference.key.id == A }
                        .snapshot,
                )
                val firstBaseline = fixture.current().lastFollowSignature
                assertNotNull(firstBaseline)
                fixture.source.responses[B] = AppResult.Success(details(B, 2))

                assertEquals(FollowUpdatesReport(1, 1, 1), fixture.check())
                assertNotEquals(firstBaseline, fixture.current().lastFollowSignature)
                assertTrue(fixture.copies().single().hasNewUpdate)
                assertFalse(fixture.copies().single().isUnavailableForFollowUpdates)
            }
        }

    @Test
    fun allCachedMembersFailingNeitherCreatesAnUpdateNorDisablesCollection() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                fixture.check()
                val before = fixture.current()
                fixture.source.responses[A] = AppResult.Failure("HTTP 404 Not Found")
                fixture.source.responses[B] = AppResult.Failure("HTTP 410 Gone")

                assertEquals(FollowUpdatesReport(1, 0, 1), fixture.check())
                assertEquals(before, fixture.current())
                assertTrue(fixture.copies().none { it.hasNewUpdate || it.isUnavailableForFollowUpdates })
                assertEquals(FollowUpdatesReport(1, 0, 1), fixture.check())
            }
        }

    @Test
    fun firstUsableSnapshotCreatesDurableBaselineOnlyOnce() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                fixture.source.responses[A] = AppResult.Failure("HTTP 404 Not Found")
                fixture.source.responses[B] = AppResult.Failure("HTTP 410 Gone")
                assertEquals(FollowUpdatesReport(1, 0, 1), fixture.check())
                assertNull(fixture.current().lastFollowSignature)
                assertTrue(fixture.copies().none { it.hasNewUpdate || it.isUnavailableForFollowUpdates })

                fixture.source.responses[A] = AppResult.Success(details(A))
                fixture.source.responses[B] = AppResult.Success(details(B))
                assertEquals(FollowUpdatesReport(1, 0, 0), fixture.check())
                val baseline = fixture.current().lastFollowSignature
                assertNotNull(baseline)
                val restored = SettingsStore(FileSystem.SYSTEM, fixture.root).also { it.load() }
                assertEquals(
                    baseline,
                    restored.settings.value.comicCollections
                        .single()
                        .lastFollowSignature,
                )
                assertTrue(fixture.copies().none { it.hasNewUpdate })

                fixture.source.responses[B] = AppResult.Success(details(B, 2))
                assertEquals(FollowUpdatesReport(1, 1, 0), fixture.check())
            }
        }

    @Test
    fun failedBaselinePersistenceReportsFailureWithoutLosingDiscoveredUpdates() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                fixture.addCopy(SECOND_FOLDER)
                fixture.check()
                val baseline = fixture.current().lastFollowSignature
                fixture.source.responses[B] = AppResult.Success(details(B, 2))
                fixture.afterDetails = {
                    fixture.files.beforeSettingsCommit = { throw IOException("Baseline disk full") }
                }
                val progress = mutableListOf<FollowUpdateProgress>()

                assertEquals(FollowUpdatesReport(1, 1, 1), fixture.check { progress += it })
                assertTrue(fixture.copies().all { it.hasNewUpdate })
                assertEquals(baseline, fixture.current().lastFollowSignature)
                val restored = SettingsStore(FileSystem.SYSTEM, fixture.root).also { it.load() }
                assertEquals(
                    baseline,
                    restored.settings.value.comicCollections
                        .single()
                        .lastFollowSignature,
                )
                assertTrue(progress.last().updated)
                assertTrue(
                    progress
                        .last()
                        .error
                        .orEmpty()
                        .contains("Baseline disk full"),
                )

                fixture.files.beforeSettingsCommit = {}
                fixture.afterDetails = {}
                assertEquals(FollowUpdatesReport(1, 0, 0), fixture.check())
                assertTrue(fixture.copies().all { it.hasNewUpdate })
                assertEquals(collectionFollowSignature(fixture.current()), fixture.current().lastFollowSignature)
            }
        }

    @Test
    fun baselineCancellationPropagatesAfterFavoriteCopiesAreSafelyMarked() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                fixture.addCopy(SECOND_FOLDER)
                fixture.check()
                val baseline = fixture.current().lastFollowSignature
                val previousCheck = fixture.implicit.data.value[LAST_CHECK_KEY]
                fixture.source.responses[B] = AppResult.Success(details(B, 2))
                fixture.afterDetails = {
                    fixture.files.beforeSettingsCommit = { throw CancellationException("Cancelled baseline commit") }
                }
                val progress = mutableListOf<FollowUpdateProgress>()

                assertFailsWith<CancellationException> { fixture.check { progress += it } }
                assertTrue(fixture.copies().all { it.hasNewUpdate })
                assertEquals(baseline, fixture.current().lastFollowSignature)
                assertEquals(previousCheck, fixture.implicit.data.value[LAST_CHECK_KEY])
                assertEquals(listOf(0), progress.map { it.current })
                assertFalse(fixture.service.checking.value)

                fixture.files.beforeSettingsCommit = {}
                fixture.afterDetails = {}
                assertEquals(FollowUpdatesReport(1, 0, 0), fixture.check())
            }
        }

    @Test
    fun favoriteTransactionFailureDoesNotConsumeBaselineOrPartiallyMarkCopies() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                fixture.addCopy(SECOND_FOLDER)
                fixture.check()
                val baseline = fixture.current().lastFollowSignature
                fixture.source.responses[B] = AppResult.Success(details(B, 2))
                var writes = 0
                fixture.driver.beforeFavoriteWrite = {
                    if (++writes == 2) throw IllegalStateException("Favorite storage failure")
                }

                assertFailsWith<IllegalStateException> { fixture.check() }
                assertEquals(2, writes)
                assertEquals(baseline, fixture.current().lastFollowSignature)
                assertTrue(fixture.copies().none { it.hasNewUpdate })
                assertFalse(fixture.service.checking.value)

                fixture.driver.beforeFavoriteWrite = {}
                assertEquals(FollowUpdatesReport(1, 1, 0), fixture.check())
                assertTrue(fixture.copies().all { it.hasNewUpdate })
            }
        }

    @Test
    fun concurrentSnapshotChangeCannotBeConsumedByOlderCheck() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                fixture.check()
                val baseline = fixture.current().lastFollowSignature
                fixture.source.responses[B] = AppResult.Success(details(B, 2))
                fixture.driver.beforeFavoriteWrite = {
                    fixture.driver.beforeFavoriteWrite = {}
                    val member = fixture.current().members.first { it.reference.key.id == B }
                    runBlocking {
                        assertIs<AppResult.Success<Unit>>(
                            fixture.collections.mergeMemberSnapshot(
                                fixture.current().id,
                                member.id,
                                member.reference.key,
                                details(B, 3).collectionSnapshot(),
                            ),
                        )
                    }
                }
                val progress = mutableListOf<FollowUpdateProgress>()

                assertEquals(FollowUpdatesReport(1, 1, 1), fixture.check { progress += it })
                assertTrue(fixture.copies().single().hasNewUpdate)
                assertEquals(baseline, fixture.current().lastFollowSignature)
                assertTrue(
                    progress
                        .last()
                        .error
                        .orEmpty()
                        .contains("changed"),
                )

                fixture.source.responses[B] = AppResult.Success(details(B, 3))
                fixture.database.favorites.markRead(fixture.current().id, COLLECTION_SOURCE_KEY)
                assertEquals(FollowUpdatesReport(1, 1, 0), fixture.check())
                assertEquals(collectionFollowSignature(fixture.current()), fixture.current().lastFollowSignature)
            }
        }

    @Test
    fun removedFavoriteCopiesDoNotConsumeBaseline() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                fixture.check()
                val baseline = fixture.current().lastFollowSignature
                fixture.source.responses[B] = AppResult.Success(details(B, 2))
                fixture.afterDetails = { fixture.database.favorites.deleteFolder(FOLDER) }

                assertEquals(FollowUpdatesReport(1, 0, 0), fixture.check())
                assertTrue(fixture.copies().isEmpty())
                assertEquals(baseline, fixture.current().lastFollowSignature)
            }
        }

    @Test
    fun wrappedMember404CannotPermanentlyDisableAnExistingCollection() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                fixture.check()
                val baseline = fixture.current().lastFollowSignature
                fixture.overrideCollectionResponse = AppResult.Failure("HTTP 404 Not Found")

                assertEquals(FollowUpdatesReport(1, 0, 1), fixture.check())
                assertFalse(fixture.copies().single().isUnavailableForFollowUpdates)
                assertEquals(baseline, fixture.current().lastFollowSignature)

                fixture.overrideCollectionResponse = null
                fixture.source.responses[B] = AppResult.Success(details(B, 2))
                assertEquals(FollowUpdatesReport(1, 1, 0), fixture.check())
            }
        }

    @Test
    fun collectionMemberCancellationIsNeverSavedAsA404() =
        runBlocking {
            withFixture { fixture ->
                fixture.create()
                val before = fixture.copies()
                fixture.source.responses[A] = AppResult.Failure("HTTP 404 Not Found", CancellationException("cancel"))

                assertFailsWith<CancellationException> { fixture.check() }
                assertEquals(before, fixture.copies())
                assertNull(fixture.current().lastFollowSignature)
                assertNull(fixture.implicit.data.value[LAST_CHECK_KEY])
                assertFalse(fixture.service.checking.value)
            }
        }

    private suspend fun withFixture(block: suspend (Fixture) -> Unit) =
        withTimeout(10_000.milliseconds) {
            val fixture = Fixture()
            try {
                fixture.settings.load()
                fixture.settings.update { it.copy(followUpdatesFolders = listOf(FOLDER)) }
                fixture.implicit.load()
                block(fixture)
            } finally {
                fixture.scope.cancel()
                fixture.database.close()
                FileSystem.SYSTEM.deleteRecursively(fixture.root)
            }
        }

    private class Fixture {
        val root = Files.createTempDirectory("venera-follow-collection-").toFile().toOkioPath()
        val files = ControlledSettingsFileSystem()
        val driver = ControlledFavoriteDriver()
        val database = AppDatabase(driver.proxy)
        val settings = SettingsStore(files, root)
        val implicit = ImplicitDataStore(FileSystem.SYSTEM, root)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val collections = ComicCollectionRepository(settings, scope)
        val source = ControlledSource()
        val collectionsSource =
            CollectionComicSourceService(
                source,
                collections,
                settings,
                database.localComics,
                LocalLibrary(FileSystem.SYSTEM, AppPaths(root, root / "cache")),
                FileSystem.SYSTEM,
                scope,
            )
        var afterDetails: () -> Unit = {}
        var overrideCollectionResponse: AppResult<ComicDetails>? = null
        private val trackedSource =
            object : ComicSourceService by collectionsSource {
                override suspend fun loadDetails(sourceKey: String, comicId: String): AppResult<ComicDetails> =
                    (overrideCollectionResponse ?: collectionsSource.loadDetails(sourceKey, comicId))
                        .also { afterDetails() }
            }
        val service = FollowUpdatesService(database.favorites, trackedSource, settings, implicit, collections)

        suspend fun create(): ComicCollection {
            val members = listOf(member(A), member(B))
            val created = assertIs<AppResult.Success<ComicCollection>>(collections.create("Collection", members)).value
            addCopy(FOLDER)
            return created
        }

        fun current(): ComicCollection =
            settings.settings.value.comicCollections
                .single()

        fun addCopy(folder: String) {
            database.favorites.createFolder(folder)
            database.favorites.add(
                FavoriteItem(
                    folderName = folder,
                    comicId = current().id,
                    sourceKey = COLLECTION_SOURCE_KEY,
                    title = current().name,
                    cover = "collection-cover",
                    createdAt = 1,
                    displayOrder = 1,
                ),
            )
        }

        fun copies(): List<FavoriteItem> = database.favorites.allItemsNow()

        suspend fun check(onProgress: (FollowUpdateProgress) -> Unit = {}): FollowUpdatesReport =
            assertIs<AppResult.Success<FollowUpdatesReport>>(service.checkNow(onProgress = onProgress)).value
    }

    private class ControlledSource : ComicSourceService by unsupportedSource() {
        override val sources = MutableStateFlow(listOf(ComicSourceInfo(SOURCE, "Original source", "1", "test.js")))
        val responses =
            ConcurrentHashMap<String, AppResult<ComicDetails>>(
                mapOf(A to AppResult.Success(details(A)), B to AppResult.Success(details(B))),
            )
        val requested: MutableList<String> = Collections.synchronizedList(mutableListOf())

        override suspend fun loadDetails(sourceKey: String, comicId: String): AppResult<ComicDetails> {
            assertEquals(SOURCE, sourceKey)
            requested += comicId
            return responses.getValue(comicId)
        }
    }

    private class ControlledSettingsFileSystem : ForwardingFileSystem(FileSystem.SYSTEM) {
        var beforeSettingsCommit: () -> Unit = {}

        override fun atomicMove(source: Path, target: Path) {
            if (source.name == "appdata.json.tmp") beforeSettingsCommit()
            super.atomicMove(source, target)
        }
    }

    private class ControlledFavoriteDriver {
        private val delegate = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)
        var beforeFavoriteWrite: () -> Unit = {}
        val proxy =
            Proxy.newProxyInstance(
                SqlDriver::class.java.classLoader,
                arrayOf(SqlDriver::class.java),
            ) { _, method, arguments ->
                if (
                    method.name.startsWith("execute") &&
                    arguments.orEmpty().filterIsInstance<String>().any {
                        it.startsWith("INSERT OR REPLACE INTO favorite_item")
                    }
                ) {
                    beforeFavoriteWrite()
                }
                try {
                    method.invoke(delegate, *arguments.orEmpty())
                } catch (failure: InvocationTargetException) {
                    throw failure.targetException
                }
            } as SqlDriver
    }

    companion object {
        private const val FOLDER = "Followed"
        private const val SECOND_FOLDER = "Second followed"
        private const val UNFOLLOWED_FOLDER = "Not followed"
        private const val SOURCE = "test"
        private const val A = "book-a"
        private const val B = "book-b"
        private const val LATEST_DATE = "2026-10-05"
        private const val LAST_CHECK_KEY = "follow_updates_last_check"

        private fun member(id: String): CollectionMember =
            newCollectionMember(ComicReference(ComicKey(id, SOURCE), id, "cover"))

        private fun details(id: String, chapterCount: Int = 1): ComicDetails =
            ComicDetails(
                comicId = id,
                sourceKey = SOURCE,
                title = id,
                cover = "cover",
                updateTime = if (id == A) LATEST_DATE else "2026-09-01",
                chapters =
                    ComicChapters(
                        listOf(
                            ComicChapters.ChapterGroup(
                                "",
                                (1..chapterCount).map { ComicChapter("$id-$it", "Chapter $it") },
                            ),
                        ),
                    ),
            )

        private fun unsupportedSource(): ComicSourceService =
            Proxy.newProxyInstance(
                ComicSourceService::class.java.classLoader,
                arrayOf(ComicSourceService::class.java),
            ) { _, method, _ -> error("Unexpected source operation: ${method.name}") } as ComicSourceService
    }
}
