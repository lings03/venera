package com.lings.venera.data

import com.lings.venera.core.AppResult
import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.DownloadState
import com.lings.venera.model.DownloadTask
import com.lings.venera.model.ImageLoadingConfig
import com.lings.venera.network.NetworkClient
import com.lings.venera.settings.SettingsStore
import com.lings.venera.source.ComicSourceService
import com.lings.venera.source.TestPlatformServices
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.lang.reflect.Proxy
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class DownloadManagerPagesTest {
    @Test
    fun failedPagesAreReportedAsMissingAndRetryOnlyFetchesThem() =
        runBlocking {
            withFixture(pageCount = 6) { f ->
                f.broken += setOf(2, 5)
                val taskId = f.manager.enqueue(f.details, listOf("one"))
                val failed = f.awaitState(taskId, DownloadState.Failed)

                assertEquals(2, failed.missingPageCount)
                assertEquals(4L, failed.completedItems)
                assertEquals(6L, failed.totalItems)
                // Every broken page was tried once plus two retries; the good pages were not stopped.
                assertEquals(3, f.hits(2))
                assertEquals(3, f.hits(5))
                assertEquals(1, f.hits(1))
                assertEquals(1, f.hits(6))
                val chapter = f.chapterDirectory()
                assertEquals(
                    listOf("00001.png", "00003.png", "00004.png", "00006.png"),
                    FileSystem.SYSTEM
                        .list(chapter)
                        .map { it.name }
                        .sorted(),
                )
                // The incomplete chapter is not marked as downloaded.
                assertNull(f.database.localComics.get(f.details.comicId, f.details.sourceKey))

                f.broken.clear()
                f.manager.resume(taskId)
                val completed = f.awaitState(taskId, DownloadState.Completed)

                assertEquals(6L, completed.completedItems)
                assertNull(completed.errorMessage)
                assertEquals(1, f.hits(1))
                assertEquals(4, f.hits(2))
                assertEquals(4, f.hits(5))
                val local = assertNotNull(f.database.localComics.get(f.details.comicId, f.details.sourceKey))
                assertEquals(listOf("one"), local.downloadedChapters)
            }
        }

    @Test
    fun brokenLeftoversAreDownloadedAgain() =
        runBlocking {
            withFixture(pageCount = 3) { f ->
                val chapter = f.chapterDirectory()
                FileSystem.SYSTEM.createDirectories(chapter)
                FileSystem.SYSTEM.write(chapter / "00001.png") { write(PNG) }
                FileSystem.SYSTEM.write(chapter / "00002.jpg.part") { write(PNG) }
                FileSystem.SYSTEM.write(chapter / "00003.jpg") { write("<html>denied</html>".encodeToByteArray()) }

                val taskId = f.manager.enqueue(f.details, listOf("one"))
                f.awaitState(taskId, DownloadState.Completed)

                assertEquals(0, f.hits(1))
                assertEquals(1, f.hits(2))
                assertEquals(1, f.hits(3))
                assertEquals(
                    listOf("00001.png", "00002.png", "00003.png"),
                    FileSystem.SYSTEM
                        .list(chapter)
                        .map { it.name }
                        .sorted(),
                )
            }
        }

    @Test
    fun consecutiveFailuresStopTheTask() =
        runBlocking {
            withFixture(pageCount = 12) { f ->
                f.broken += (1..12)
                val taskId = f.manager.enqueue(f.details, listOf("one"))
                val failed = f.awaitState(taskId, DownloadState.Failed)

                assertNull(failed.missingPageCount)
                assertTrue(failed.errorMessage.orEmpty().contains("pages failed in a row"), failed.errorMessage)
                // The source was given up on before every page was tried.
                assertTrue((1..12).count { page -> f.hits(page) > 0 } < 12)
            }
        }

    private suspend fun withFixture(
        pageCount: Int,
        block: suspend (Fixture) -> Unit,
    ) {
        val fixture = Fixture(pageCount)
        try {
            block(fixture)
        } finally {
            fixture.close()
        }
    }

    private class Fixture(
        pageCount: Int,
    ) {
        val root = Files.createTempDirectory("venera-download-pages-").toFile().toOkioPath()
        val platform = TestPlatformServices(root)
        val database = AppDatabase(platform.createDatabaseDriver())
        val settings = SettingsStore(FileSystem.SYSTEM, root)
        val localLibrary = LocalLibrary(FileSystem.SYSTEM, platform.paths)
        val cookies = DatabaseCookieStorage(database.database)
        val network = NetworkClient(cookies, settings.settings.value)
        val broken: MutableSet<Int> = ConcurrentHashMap.newKeySet()
        private val requests = ConcurrentHashMap<Int, AtomicInteger>()
        private val executor = Executors.newFixedThreadPool(8)
        private val server =
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/page/") { exchange ->
                    val page =
                        exchange.requestURI.path
                            .substringAfterLast('/')
                            .toInt()
                    requests.getOrPut(page) { AtomicInteger() }.incrementAndGet()
                    val body = if (page in broken) "<html>busy</html>".encodeToByteArray() else PNG
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                this.executor = this@Fixture.executor
                start()
            }
        private val baseUrl = "http://127.0.0.1:${server.address.port}/page"
        val source =
            object : ComicSourceService by unsupported() {
                override val sources = MutableStateFlow(listOf(ComicSourceInfo("test", "test", "1", "test.js")))

                override suspend fun loadDetails(
                    sourceKey: String,
                    comicId: String,
                ): AppResult<ComicDetails> = AppResult.Success(details)

                override suspend fun loadPages(
                    sourceKey: String,
                    comicId: String,
                    chapterId: String,
                ): AppResult<List<String>> = AppResult.Success((1..pageCount).map { page -> "$baseUrl/$page" })

                override suspend fun imageLoadingConfig(
                    sourceKey: String,
                    imageKey: String,
                    comicId: String,
                    chapterId: String,
                ): AppResult<ImageLoadingConfig> = AppResult.Success(ImageLoadingConfig(url = imageKey))

                override suspend fun releaseImageCallbacks(
                    sourceKey: String,
                    callbackIds: Collection<String>,
                ) = Unit
            }
        val images =
            ImageRepository(
                FileSystem.SYSTEM,
                platform.paths,
                database.cache,
                network,
                source,
                settings,
                unsupported<CustomImageProcessor>(),
            )
        val manager =
            DownloadManager(
                FileSystem.SYSTEM,
                database.downloads,
                database.localComics,
                source,
                images,
                settings,
                localLibrary,
                platform,
                network,
                unsupported<ArchiveService>(),
                pageRetryDelaysMillis = listOf(1L, 1L),
            )
        val details =
            ComicDetails(
                comicId = "book",
                sourceKey = "test",
                title = "Book",
                cover = "",
                chapters =
                    ComicChapters(
                        listOf(ComicChapters.ChapterGroup("Volume", listOf(ComicChapter("one", "One", "Volume")))),
                    ),
            )

        fun hits(page: Int): Int = requests[page]?.get() ?: 0

        fun chapterDirectory() =
            localLibrary.rootDirectory / sanitizePathSegment("${details.title}_${details.comicId.take(12)}") / "one"

        suspend fun awaitState(
            taskId: String,
            state: DownloadState,
        ): DownloadTask =
            withTimeout(20.seconds) {
                var task = database.downloads.get(taskId)
                while (task?.state != state) {
                    delay(20)
                    task = database.downloads.get(taskId)
                }
                checkNotNull(task)
            }

        suspend fun close() {
            manager.closeAndJoin()
            server.stop(0)
            executor.shutdownNow()
            network.close()
            cookies.close()
            database.close()
            FileSystem.SYSTEM.deleteRecursively(root)
        }
    }

    private companion object {
        val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)

        inline fun <reified T> unsupported(): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
                error("Unexpected ${T::class.simpleName} operation: ${method.name}")
            } as T
    }
}
