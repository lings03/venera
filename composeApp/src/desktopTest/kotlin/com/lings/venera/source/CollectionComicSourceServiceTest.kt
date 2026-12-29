package com.lings.venera.source

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.lings.venera.AppContainer
import com.lings.venera.core.AppResult
import com.lings.venera.data.AppDatabase
import com.lings.venera.data.ArchiveService
import com.lings.venera.data.CollectionDownloadCoordinator
import com.lings.venera.data.ComicCollectionRepository
import com.lings.venera.data.CustomImageProcessor
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.data.DownloadManager
import com.lings.venera.data.ImageRepository
import com.lings.venera.data.LocalLibrary
import com.lings.venera.data.sanitizePathSegment
import com.lings.venera.model.COLLECTION_SOURCE_KEY
import com.lings.venera.model.CollectionMember
import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters
import com.lings.venera.model.ComicCollection
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.ImageLoadingConfig
import com.lings.venera.model.LocalComic
import com.lings.venera.model.collectionChapterId
import com.lings.venera.model.collectionSnapshot
import com.lings.venera.model.newCollectionMember
import com.lings.venera.network.NetworkClient
import com.lings.venera.settings.SettingsStore
import com.lings.venera.ui.LocalAppContainer
import com.lings.venera.ui.components.AppImage
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.lang.reflect.Proxy
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class CollectionComicSourceServiceTest {
    @Test
    fun sourceValueReflectsMutationsImmediatelyWithoutWaitingForDerivedCollectors() =
        runBlocking {
            withFixture { f ->
                assertFalse(
                    f.adapter.sources.value
                        .any { it.key == COLLECTION_SOURCE_KEY },
                )
                val collection = f.create()
                assertTrue(
                    f.adapter.sources.value
                        .any { it.key == COLLECTION_SOURCE_KEY && it.isBuiltIn },
                )
                assertIs<AppResult.Success<ComicSourceInfo>>(f.adapter.installCode("c.js", "test-fixture"))
                assertTrue(
                    f.adapter.sources.value
                        .any { it.key == "c" },
                )
                assertIs<AppResult.Success<Unit>>(f.adapter.remove("c"))
                assertFalse(
                    f.adapter.sources.value
                        .any { it.key == "c" },
                )
                assertIs<AppResult.Success<Unit>>(f.repository.delete(collection.id, collection.revision))
                assertFalse(
                    f.adapter.sources.value
                        .any { it.key == COLLECTION_SOURCE_KEY },
                )
            }
        }

    @Test
    fun forwardsPagesToOriginalIdentityAndKeepsCachedChaptersWhenOneMemberFails() =
        runBlocking {
            withFixture { f ->
                val collection = f.create()
                val first =
                    assertIs<AppResult.Success<ComicDetails>>(
                        f.adapter.loadDetails(COLLECTION_SOURCE_KEY, collection.id),
                    ).value
                assertEquals(2, first.chapters!!.all.size)
                f.raw.responses["b"] = AppResult.Failure("HTTP 404 member missing")
                val partial =
                    assertIs<AppResult.Success<ComicDetails>>(
                        f.adapter.loadDetails(COLLECTION_SOURCE_KEY, collection.id),
                    ).value
                assertEquals(first.chapters, partial.chapters)
                assertEquals(1, partial.collectionMemberStates.count { it.error != null })
                val a =
                    f.repository
                        .find(collection.id)!!
                        .members
                        .first()
                assertIs<AppResult.Success<List<String>>>(
                    f.adapter.loadPages(COLLECTION_SOURCE_KEY, collection.id, collectionChapterId(a, "one")),
                )
                assertEquals(listOf("a", "book-a", "one"), f.raw.pageRequests.single())
                val cover = collectionCoverReference(collection.id, a)
                f.repository.update(
                    collection.id,
                    "Renamed",
                    f.repository
                        .find(collection.id)!!
                        .members
                        .reversed(),
                    0,
                )
                val resolved =
                    assertIs<AppResult.Success<ResolvedComicImage>>(
                        f.adapter.resolveImageRequest(COLLECTION_SOURCE_KEY, cover),
                    ).value
                assertEquals("a", resolved.sourceKey)
                assertEquals("cover-a", resolved.imageKey)
                assertEquals("book-a", resolved.comicId)
                assertIs<AppResult.Failure>(
                    f.adapter.resolveImageRequest(
                        COLLECTION_SOURCE_KEY,
                        "venera-collection-cover:${collection.id}:forged",
                    ),
                )
            }
        }

    @Test
    fun readsDownloadedAndLegacyImportedChaptersWithoutSourceAndRejectsRemovedMembership() =
        runBlocking {
            withFixture { f ->
                val collection = f.create()
                f.adapter.loadDetails(COLLECTION_SOURCE_KEY, collection.id)
                val a =
                    f.repository
                        .find(collection.id)!!
                        .members
                        .first()
                val path = f.downloaded(a, "one", legacy = true)
                f.raw.sources.value = emptyList()
                val token = collectionChapterId(a, "one")
                assertEquals(
                    listOf(path.toString()),
                    assertIs<AppResult.Success<List<String>>>(
                        f.adapter.loadPages(COLLECTION_SOURCE_KEY, collection.id, token),
                    ).value,
                )
                assertEquals(
                    path.toString(),
                    assertIs<AppResult.Success<String>>(
                        f.images.loadReaderImage(COLLECTION_SOURCE_KEY, path.toString(), collection.id, token, 0),
                    ).value,
                )
                assertTrue(f.raw.configRequests.isEmpty())
                assertIs<AppResult.Failure>(
                    f.adapter.resolveImageRequest(COLLECTION_SOURCE_KEY, "file://$path", collection.id, token),
                )
                assertIs<AppResult.Failure>(
                    f.adapter.resolveImageRequest(COLLECTION_SOURCE_KEY, "../1.png", collection.id, token),
                )
                val latest = f.repository.find(collection.id)!!
                f.repository.update(collection.id, latest.name, latest.members.drop(1), latest.revision)
                assertIs<AppResult.Failure>(
                    f.images.loadReaderImage(COLLECTION_SOURCE_KEY, path.toString(), collection.id, token, 0),
                )
                assertTrue(FileSystem.SYSTEM.exists(path))
            }
        }

    @Test
    fun retainedSourceDeletedChapterCanOnlyReadItsOriginalDownloadAndChapterlessUsesRoot() =
        runBlocking {
            withFixture { f ->
                val collection = f.create()
                f.adapter.loadDetails(COLLECTION_SOURCE_KEY, collection.id)
                val a =
                    f.repository
                        .find(collection.id)!!
                        .members
                        .first()
                val path = f.downloaded(a, "one")
                f.raw.responses["a"] = AppResult.Success(details("a", "two"))
                f.adapter.loadDetails(COLLECTION_SOURCE_KEY, collection.id)
                val oldToken = collectionChapterId(a, "one")
                assertEquals(
                    listOf(path.toString()),
                    assertIs<AppResult.Success<List<String>>>(
                        f.adapter.loadPages(COLLECTION_SOURCE_KEY, collection.id, oldToken),
                    ).value,
                )
                assertIs<AppResult.Failure>(
                    f.adapter.resolveImageRequest(
                        COLLECTION_SOURCE_KEY,
                        "https://unrelated.invalid/image",
                        collection.id,
                        oldToken,
                    ),
                )
                FileSystem.SYSTEM.delete(path)
                assertIs<AppResult.Failure>(f.adapter.loadPages(COLLECTION_SOURCE_KEY, collection.id, oldToken))

                val local = newCollectionMember(ComicReference(ComicKey("chapterless", "local"), "Single", ""))
                val single =
                    assertIs<AppResult.Success<ComicCollection>>(
                        f.repository.create("Single", listOf(local)),
                    ).value
                val rootPage = f.downloaded(local, "")
                val loaded =
                    assertIs<AppResult.Success<ComicDetails>>(
                        f.adapter.loadDetails(COLLECTION_SOURCE_KEY, single.id),
                    ).value
                val singleToken =
                    loaded.chapters!!
                        .all
                        .single()
                        .id
                assertEquals(
                    listOf(rootPage.toString()),
                    assertIs<AppResult.Success<List<String>>>(
                        f.adapter.loadPages(COLLECTION_SOURCE_KEY, single.id, singleToken),
                    ).value,
                )
            }
        }

    @Test
    fun localOnlyMemberWithMissingFilesIsUnavailableWithoutDisablingHealthyMembers() =
        runBlocking {
            withFixture { f ->
                val collection = f.create()
                val local = newCollectionMember(ComicReference(ComicKey("missing-files", "local"), "Missing files", ""))
                val page = f.downloaded(local, "one")
                FileSystem.SYSTEM.delete(page)
                f.repository.update(collection.id, collection.name, collection.members + local, collection.revision)
                val details =
                    assertIs<AppResult.Success<ComicDetails>>(
                        f.adapter.loadDetails(COLLECTION_SOURCE_KEY, collection.id),
                    ).value
                val missing = details.collectionMemberStates.single { it.memberId == local.id }
                assertFalse(missing.available)
                assertFalse(missing.locallyAvailable)
                assertEquals("Local chapter files are unavailable", missing.error)
                assertTrue(details.collectionMemberStates.filterNot { it.memberId == local.id }.all { it.available })
                assertIs<AppResult.Failure>(
                    f.adapter.loadPages(COLLECTION_SOURCE_KEY, collection.id, collectionChapterId(local, "one")),
                )
            }
        }

    @Test
    fun callbacksAuthCustomProcessingAndCachesUseOriginalSourceAndVersion() =
        runBlocking {
            withFixture { f ->
                val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
                val authorizations = Collections.synchronizedList(mutableListOf<String>())
                server.createContext("/fail") { exchange ->
                    exchange.sendResponseHeaders(500, -1)
                    exchange.close()
                }
                server.createContext("/image") { exchange ->
                    authorizations += exchange.requestHeaders.getFirst("Authorization")
                    exchange.sendResponseHeaders(200, IMAGE.size.toLong())
                    exchange.responseBody.use { it.write(IMAGE) }
                }
                server.start()
                try {
                    f.raw.url = "http://127.0.0.1:${server.address.port}/image"
                    f.raw.retryUrl = "http://127.0.0.1:${server.address.port}/fail"
                    f.settings.update {
                        it.copy(
                            enableCustomImageProcessing = true,
                            customImageProcessing = "record-context",
                        )
                    }
                    val collection = f.create()
                    f.adapter.loadDetails(COLLECTION_SOURCE_KEY, collection.id)
                    val members = f.repository.find(collection.id)!!.members
                    val paths =
                        members.map { member ->
                            assertIs<AppResult.Success<String>>(
                                f.images.loadReaderImage(
                                    COLLECTION_SOURCE_KEY,
                                    "shared-image-key",
                                    collection.id,
                                    collectionChapterId(member, "one"),
                                    3,
                                ),
                            ).value
                        }
                    assertNotEquals(paths[0], paths[1])
                    assertEquals(listOf("a", "b"), f.raw.responseOwners)
                    assertEquals(listOf("a", "b"), f.raw.recoveryOwners)
                    assertEquals(listOf("a", "b"), f.raw.releaseOwners)
                    assertEquals(listOf("Source a", "Source b"), authorizations)
                    assertEquals(
                        listOf(listOf("a", "book-a", "one", "3"), listOf("b", "book-b", "one", "3")),
                        f.processor.contexts,
                    )
                    assertEquals(
                        paths[0],
                        assertIs<AppResult.Success<String>>(
                            f.images.loadReaderImage("a", "shared-image-key", "book-a", "one", 3),
                        ).value,
                    )
                    assertEquals(2, f.raw.configRequests.size)
                    f.raw.sources.value =
                        f.raw.sources.value
                            .map { if (it.key == "a") it.copy(version = "2") else it }
                    val changed =
                        assertIs<AppResult.Success<String>>(
                            f.images.loadReaderImage(
                                COLLECTION_SOURCE_KEY,
                                "shared-image-key",
                                collection.id,
                                collectionChapterId(members[0], "one"),
                                3,
                            ),
                        ).value
                    assertNotEquals(paths[0], changed)
                    assertEquals(3, f.raw.configRequests.size)
                } finally {
                    server.stop(0)
                }
            }
        }

    @Test
    fun inFlightVirtualImageCannotReturnSuccessAfterMemberRemovalButOriginalBytesStayReusable() =
        runBlocking {
            withFixture { f ->
                val entered = CountDownLatch(1)
                val release = CountDownLatch(1)
                val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
                server.createContext("/image") { exchange ->
                    entered.countDown()
                    release.await(10, TimeUnit.SECONDS)
                    exchange.sendResponseHeaders(200, IMAGE.size.toLong())
                    exchange.responseBody.use { it.write(IMAGE) }
                }
                server.start()
                try {
                    f.raw.url = "http://127.0.0.1:${server.address.port}/image"
                    val collection = f.create()
                    f.adapter.loadDetails(COLLECTION_SOURCE_KEY, collection.id)
                    val member =
                        f.repository
                            .find(collection.id)!!
                            .members
                            .first()
                    val request =
                        async {
                            f.images.loadReaderImage(
                                COLLECTION_SOURCE_KEY,
                                "image",
                                collection.id,
                                collectionChapterId(member, "one"),
                                0,
                            )
                        }
                    withContext(Dispatchers.IO) { assertTrue(entered.await(10, TimeUnit.SECONDS)) }
                    val latest = f.repository.find(collection.id)!!
                    f.repository.update(collection.id, latest.name, latest.members.drop(1), latest.revision)
                    release.countDown()
                    assertIs<AppResult.Failure>(request.await())
                    assertIs<AppResult.Success<String>>(f.images.loadReaderImage("a", "image", "book-a", "one", 0))
                    assertEquals(1, f.raw.configRequests.size)
                } finally {
                    release.countDown()
                    server.stop(0)
                }
            }
        }

    @Test
    fun realAppImageRevalidatesBeforePublishingWhenItsUiDefinitionHasNotRecomposed() =
        runBlocking {
            withFixture { f ->
                val entered = CountDownLatch(1)
                val release = CountDownLatch(1)
                val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
                server.createContext("/image") { exchange ->
                    entered.countDown()
                    release.await(10, TimeUnit.SECONDS)
                    exchange.sendResponseHeaders(200, IMAGE.size.toLong())
                    exchange.responseBody.use { it.write(IMAGE) }
                }
                server.start()
                val container = AppContainer(f.platform)
                try {
                    f.raw.url = "http://127.0.0.1:${server.address.port}/image"
                    val collection = f.create()
                    f.adapter.loadDetails(COLLECTION_SOURCE_KEY, collection.id)
                    val member =
                        f.repository
                            .find(collection.id)!!
                            .members
                            .first()
                    // A stale UI snapshot proves correctness does not depend on cancellation or recomposition.
                    container.settingsStore.load()
                    AppContainer::class.java
                        .getDeclaredField(
                            "sourceService",
                        ).apply { isAccessible = true }
                        .set(container, f.adapter)
                    AppContainer::class.java
                        .getDeclaredField(
                            "imageRepository",
                        ).apply { isAccessible = true }
                        .set(container, f.images)
                    val error = AtomicReference<Throwable?>()
                    val shown = AtomicInteger()
                    withContext(Dispatchers.Swing) {
                        val job = SupervisorJob()
                        val scene =
                            ImageComposeScene(64, 64, Density(1f), coroutineContext = Dispatchers.Swing + job) {
                                CompositionLocalProvider(LocalAppContainer provides container) {
                                    MiuixTheme(controller = ThemeController(colorSchemeMode = ColorSchemeMode.Light)) {
                                        AppImage(
                                            "app-image-inflight",
                                            null,
                                            sourceKey = COLLECTION_SOURCE_KEY,
                                            comicId = collection.id,
                                            chapterId = collectionChapterId(member, "one"),
                                            onError = { error.set(it) },
                                            onIntrinsicSizeAvailable = {
                                                _,
                                                _,
                                                ->
                                                shown.incrementAndGet()
                                            },
                                        )
                                    }
                                }
                            }
                        var frame = 0L

                        suspend fun renderUntil(condition: () -> Boolean) =
                            withTimeout(10_000) {
                                while (!condition()) {
                                    frame += 16_666_667
                                    scene.render(frame).close()
                                    delay(5)
                                }
                            }
                        try {
                            renderUntil { entered.count == 0L }
                            val latest = f.repository.find(collection.id)!!
                            f.repository.update(collection.id, latest.name, latest.members.drop(1), latest.revision)
                            release.countDown()
                            renderUntil { error.get() != null }
                            assertEquals(0, shown.get())
                            assertTrue(
                                error
                                    .get()!!
                                    .message
                                    .orEmpty()
                                    .contains("no longer in the collection"),
                            )
                            assertEquals(1, f.raw.configRequests.size)
                        } finally {
                            scene.close()
                            job.cancelAndJoin()
                        }
                    }
                    assertIs<AppResult.Success<String>>(
                        f.images.loadReaderImage("a", "app-image-inflight", "book-a", "one", 0),
                    )
                    assertEquals(1, f.raw.configRequests.size)
                } finally {
                    release.countDown()
                    server.stop(0)
                    container.close()
                }
            }
        }

    @Test
    fun resolvingImagesDoesNotEnumerateChapterDirectories() =
        runBlocking {
            withFixture { f ->
                val collection = f.create()
                f.adapter.loadDetails(COLLECTION_SOURCE_KEY, collection.id)
                val member =
                    f.repository
                        .find(collection.id)!!
                        .members
                        .first()
                val path = f.downloaded(member, "one")
                val before = f.files.listCount.get()
                repeat(20) {
                    assertIs<AppResult.Success<ResolvedComicImage>>(
                        f.adapter.resolveImageRequest(
                            COLLECTION_SOURCE_KEY,
                            "https://example.invalid/image",
                            collection.id,
                            collectionChapterId(member, "one"),
                        ),
                    )
                    assertIs<AppResult.Success<ResolvedComicImage>>(
                        f.adapter.resolveImageRequest(
                            COLLECTION_SOURCE_KEY,
                            path.toString(),
                            collection.id,
                            collectionChapterId(member, "one"),
                        ),
                    )
                }
                assertEquals(before, f.files.listCount.get())
            }
        }

    @Test
    fun downloadSelectionFansOutSkipsLocalAndKeepsSuccessfulOriginalTasksWhenAnotherFails() =
        runBlocking {
            withFixture { f ->
                val collection = f.create()
                f.adapter.loadDetails(COLLECTION_SOURCE_KEY, collection.id)
                val members = f.repository.find(collection.id)!!.members
                val manager =
                    DownloadManager(
                        FileSystem.SYSTEM,
                        f.database.downloads,
                        f.database.localComics,
                        f.adapter,
                        f.images,
                        f.settings,
                        f.localLibrary,
                        f.platform,
                        f.network,
                        unsupported(),
                    )
                try {
                    val coordinator =
                        CollectionDownloadCoordinator(
                            f.repository,
                            f.adapter,
                            f.database.localComics,
                            f.localLibrary,
                            manager,
                        )
                    f.raw.responses["b"] = AppResult.Failure("Original member failed")
                    val report =
                        assertIs<AppResult.Success<com.lings.venera.data.CollectionDownloadReport>>(
                            coordinator
                                .enqueue(
                                    collection.id,
                                    members.map {
                                        collectionChapterId(it, "one")
                                    },
                                ),
                        ).value
                    assertEquals(listOf("a"), report.queued.map { it.reference.key.sourceKey })
                    assertEquals(listOf("b"), report.failures.map { it.reference!!.key.sourceKey })
                    assertTrue(
                        f.database.downloads.allNow().all {
                            it.sourceKey == "a" && it.comicId == "book-a" &&
                                it.chapters == listOf("one")
                        },
                    )
                    f.downloaded(members[1], "one")
                    val skipped =
                        assertIs<AppResult.Success<com.lings.venera.data.CollectionDownloadReport>>(
                            coordinator.enqueue(collection.id, listOf(collectionChapterId(members[1], "one"))),
                        ).value
                    assertEquals(listOf("one"), skipped.skipped.single().chapterIds)
                    assertTrue(skipped.failures.isEmpty())
                    val latest = f.repository.find(collection.id)!!
                    f.repository.update(collection.id, latest.name, emptyList(), latest.revision)
                    assertEquals(
                        1,
                        f.database.downloads
                            .allNow()
                            .size,
                    )
                    kotlin.test.assertFailsWith<IllegalArgumentException> {
                        manager.enqueue(details("a").copy(sourceKey = COLLECTION_SOURCE_KEY), listOf("one"))
                    }
                    kotlin.test.assertFailsWith<IllegalArgumentException> {
                        manager.enqueueArchive(
                            details("a").copy(sourceKey = COLLECTION_SOURCE_KEY),
                            "https://example.invalid/a.zip",
                        )
                    }
                } finally {
                    manager.closeAndJoin()
                }
            }
        }

    @Test
    fun closingAdapterClosesDelegateOnceWithoutCancellingParentScope() =
        runBlocking {
            withFixture { f ->
                f.adapter.close()
                f.adapter.close()
                assertEquals(1, f.raw.closeCount)
                assertTrue(f.scope.coroutineContext[kotlinx.coroutines.Job]!!.isActive)
                assertIs<AppResult.Failure>(f.adapter.sourceSettings(COLLECTION_SOURCE_KEY))
            }
        }

    private suspend fun withFixture(block: suspend (Fixture) -> Unit) =
        withTimeout(30_000) {
            val f = Fixture()
            try {
                f.settings.load()
                block(f)
            } finally {
                f.adapter.close()
                f.scope.cancel()
                f.network.close()
                f.cookies.close()
                f.database.close()
                FileSystem.SYSTEM.deleteRecursively(f.root)
            }
        }

    private class Fixture {
        val root = Files.createTempDirectory("venera-collection-adapter-").toFile().toOkioPath()
        val platform = TestPlatformServices(root)
        val files = CountingFileSystem()
        val database = AppDatabase(platform.createDatabaseDriver())
        val settings = SettingsStore(FileSystem.SYSTEM, root)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repository = ComicCollectionRepository(settings, scope)
        val localLibrary = LocalLibrary(files, platform.paths)
        val raw = ControlledSource()
        val adapter =
            CollectionComicSourceService(raw, repository, settings, database.localComics, localLibrary, files, scope)
        val cookies = DatabaseCookieStorage(database.database)
        val network = NetworkClient(cookies, settings.settings.value)
        val processor = RecordingProcessor()
        val images =
            ImageRepository(FileSystem.SYSTEM, platform.paths, database.cache, network, adapter, settings, processor)

        suspend fun create(): ComicCollection =
            assertIs<AppResult.Success<ComicCollection>>(
                repository.create(
                    "Collection",
                    listOf("a", "b").map { source ->
                        newCollectionMember(
                            ComicReference(ComicKey("book-$source", source), "Book $source", "cover-$source"),
                        )
                    },
                ),
            ).value

        fun downloaded(
            member: CollectionMember,
            chapterId: String,
            legacy: Boolean = false,
        ): Path {
            val directory = localLibrary.rootDirectory / member.id
            val chapterDirectory = if (chapterId.isEmpty()) directory else directory / sanitizePathSegment(chapterId)
            FileSystem.SYSTEM.createDirectories(chapterDirectory)
            val page = chapterDirectory / "1.png"
            FileSystem.SYSTEM.write(page) { write(IMAGE) }
            database.localComics.put(
                LocalComic(
                    member.reference.key.id,
                    member.reference.title,
                    "",
                    emptyList(),
                    directory.toString(),
                    JsonObject(if (chapterId.isEmpty()) emptyMap() else mapOf(chapterId to JsonPrimitive("One"))),
                    "cover.png",
                    0,
                    if (legacy ||
                        chapterId.isEmpty()
                    ) {
                        emptyList()
                    } else {
                        listOf(chapterId)
                    },
                    1,
                    member.reference.key.sourceKey,
                ),
            )
            return page
        }
    }

    private class ControlledSource : ComicSourceService by unsupported() {
        override val sources = MutableStateFlow(listOf("a", "b").map { ComicSourceInfo(it, it, "1", "$it.js") })
        val responses =
            ConcurrentHashMap<String, AppResult<ComicDetails>>(
                mapOf(
                    "a" to AppResult.Success(details("a")),
                    "b" to AppResult.Success(details("b")),
                ),
            )
        val pageRequests = Collections.synchronizedList(mutableListOf<List<String>>())
        val configRequests = Collections.synchronizedList(mutableListOf<List<String>>())
        val responseOwners = Collections.synchronizedList(mutableListOf<String>())
        val recoveryOwners = Collections.synchronizedList(mutableListOf<String>())
        val releaseOwners = Collections.synchronizedList(mutableListOf<String>())
        var url = "https://example.invalid/image"
        var retryUrl: String? = null
        var closeCount = 0

        override suspend fun installCode(
            fileName: String,
            code: String,
        ): AppResult<ComicSourceInfo> {
            val source = ComicSourceInfo("c", "C", "1", fileName)
            sources.value = sources.value + source
            return AppResult.Success(source)
        }

        override suspend fun remove(sourceKey: String): AppResult<Unit> {
            sources.value = sources.value.filterNot { it.key == sourceKey }
            return AppResult.Success(Unit)
        }

        override suspend fun loadDetails(
            sourceKey: String,
            comicId: String,
        ): AppResult<ComicDetails> = responses[sourceKey] ?: AppResult.Failure("missing")

        override suspend fun loadPages(
            sourceKey: String,
            comicId: String,
            chapterId: String,
        ): AppResult<List<String>> {
            pageRequests += listOf(sourceKey, comicId, chapterId)
            return AppResult.Success(listOf(url))
        }

        override suspend fun imageLoadingConfig(
            sourceKey: String,
            imageKey: String,
            comicId: String,
            chapterId: String,
        ): AppResult<ImageLoadingConfig> {
            configRequests += listOf(sourceKey, imageKey, comicId, chapterId)
            return AppResult.Success(
                ImageLoadingConfig(
                    retryUrl ?: url,
                    headers =
                        mapOf("Authorization" to "Source $sourceKey"),
                    responseCallbackId = "shared-response",
                    loadFailedCallbackId = "shared-retry",
                ),
            )
        }

        override suspend fun processImageResponse(
            sourceKey: String,
            callbackId: String,
            response: ByteArray,
        ): AppResult<ByteArray> {
            assertEquals("shared-response", callbackId)
            responseOwners += sourceKey
            return AppResult.Success(response)
        }

        override suspend fun recoverImageLoadingConfig(
            sourceKey: String,
            callbackId: String,
            fallbackUrl: String,
        ): AppResult<ImageLoadingConfig?> {
            assertEquals("shared-retry", callbackId)
            recoveryOwners += sourceKey
            return AppResult.Success(
                ImageLoadingConfig(
                    url,
                    headers = mapOf("Authorization" to "Source $sourceKey"),
                    responseCallbackId = "shared-response",
                ),
            )
        }

        override suspend fun releaseImageCallbacks(
            sourceKey: String,
            callbackIds: Collection<String>,
        ) {
            assertTrue("shared-response" in callbackIds)
            releaseOwners += sourceKey
        }

        override fun close() {
            closeCount++
        }
    }

    private class RecordingProcessor : CustomImageProcessor {
        val contexts = Collections.synchronizedList(mutableListOf<List<String>>())

        override suspend fun process(
            image: ByteArray,
            script: String,
            comicId: String,
            chapterId: String,
            page: Int,
            sourceKey: String,
        ): ByteArray {
            contexts += listOf(sourceKey, comicId, chapterId, page.toString())
            return image
        }

        override suspend fun processSourceImage(
            image: ByteArray,
            script: String,
        ): ByteArray = image

        override fun close() = Unit
    }

    private class CountingFileSystem : ForwardingFileSystem(FileSystem.SYSTEM) {
        val listCount = AtomicInteger()

        override fun list(dir: Path): List<Path> {
            listCount.incrementAndGet()
            return super.list(dir)
        }
    }

    companion object {
        private val IMAGE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1)

        private fun details(
            source: String,
            chapterId: String = "one",
        ) = ComicDetails(
            "book-$source",
            source,
            "Book $source",
            "cover-$source",
            chapters =
                ComicChapters(
                    listOf(ComicChapters.ChapterGroup("Volume", listOf(ComicChapter(chapterId, chapterId, "Volume")))),
                ),
        )

        private inline fun <reified T> unsupported(): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
                error("Unexpected ${T::class.simpleName} operation: ${method.name}")
            } as T
    }
}
