package com.lings.venera.source

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppResult
import com.lings.venera.data.AppDatabase
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.data.FollowUpdatesReport
import com.lings.venera.data.FollowUpdatesService
import com.lings.venera.data.ImageRepository
import com.lings.venera.data.createCustomImageProcessor
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.data.isUnavailableForFollowUpdates
import com.lings.venera.model.ExplorePageContent
import com.lings.venera.model.FavoriteItem
import com.lings.venera.network.NetworkClient
import com.lings.venera.platform.AppPaths
import com.lings.venera.platform.AppPlatform
import com.lings.venera.platform.AuthenticationResult
import com.lings.venera.platform.FilePickerFilter
import com.lings.venera.platform.PickedFile
import com.lings.venera.platform.PlatformServices
import com.lings.venera.settings.ImplicitDataStore
import com.lings.venera.settings.SettingsStore
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath
import java.net.InetSocketAddress
import java.nio.charset.Charset
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class ComicSourceServiceTest {
    @Test
    fun createsUniqueTimeBasedUuidsForComicSources() {
        val values = List(1_000) { UUID.fromString(createTimeBasedUuid()) }

        assertEquals(values.size, values.distinct().size)
        assertTrue(values.all { value -> value.version() == 1 })
        assertTrue(values.all { value -> value.variant() == 2 })
    }

    @Test
    fun keepsLoadedSourcesVisibleUntilReloadCompletes() =
        runBlocking {
            val root = Files.createTempDirectory("venera-source-reload-test").toFile().toOkioPath()
            val platform = TestPlatformServices(root)
            val fileSystem = FileSystem.SYSTEM
            fileSystem.createDirectories(root / "comic_source")
            fileSystem.write(root / "comic_source" / "test.js") { writeUtf8(TEST_SOURCE) }
            val database = AppDatabase(platform.createDatabaseDriver())
            val settings = SettingsStore(fileSystem, root).also { it.load() }
            val cookies = DatabaseCookieStorage(database.database)
            val network = NetworkClient(cookies, settings.settings.value)
            val service =
                createComicSourceService(
                    platformServices = platform,
                    fileSystem = fileSystem,
                    networkClient = network,
                    sourceStateRepository = database.sources,
                    settingsStore = settings,
                )
            try {
                service.reload()
                val observedSourceKeys = mutableListOf<List<String>>()
                val observer =
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        service.sources.collect { sources ->
                            observedSourceKeys += sources.map { source -> source.key }
                        }
                    }

                service.reload()
                observer.cancelAndJoin()

                assertEquals(listOf(listOf("test_source")), observedSourceKeys.distinct())
            } finally {
                service.close()
                network.close()
                cookies.close()
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun restoresSourceMetadataAndLoadsRuntimeOnFirstUse() =
        runBlocking {
            val root = Files.createTempDirectory("venera-source-lazy-test").toFile().toOkioPath()
            val platform = TestPlatformServices(root)
            val fileSystem = FileSystem.SYSTEM
            fileSystem.createDirectories(root / "comic_source")
            fileSystem.write(root / "comic_source" / "lazy.js") { writeUtf8(LAZY_SOURCE) }
            val database = AppDatabase(platform.createDatabaseDriver())
            val settings = SettingsStore(fileSystem, root).also { it.load() }
            val cookies = DatabaseCookieStorage(database.database)
            val network = NetworkClient(cookies, settings.settings.value)
            var service =
                createComicSourceService(
                    platformServices = platform,
                    fileSystem = fileSystem,
                    networkClient = network,
                    sourceStateRepository = database.sources,
                    settingsStore = settings,
                )
            try {
                service.reload()
                assertEquals("true", database.sources.getData("lazy_source", "initialized"))
                val cache = root / "cache" / "quickjs_bytecode"
                val bytecodes = fileSystem.list(cache / QUICKJS_KT_VERSION)
                assertTrue(bytecodes.isNotEmpty())
                // Earlier builds stored the same filenames directly under the unversioned directory.
                bytecodes.forEach { fileSystem.atomicMove(it, cache / it.name) }
                val cachedMetadata = assertNotNull(database.sources.getData("lazy_source", SOURCE_INFO_CACHE_KEY))
                database.sources.deleteData("lazy_source", "initialized")
                database.sources.deleteData("lazy_source", SOURCE_INFO_CACHE_KEY)
                service.close()

                service =
                    createComicSourceService(
                        platformServices = platform,
                        fileSystem = fileSystem,
                        networkClient = network,
                        sourceStateRepository = database.sources,
                        settingsStore = settings,
                    )
                val fallback = service.sources.value.single()
                assertEquals("lazy_source", fallback.key)
                assertEquals("Lazy Source", fallback.name)
                assertTrue(fallback.explorePages.isEmpty())
                service.close()
                database.sources.putData("lazy_source", SOURCE_INFO_CACHE_KEY, cachedMetadata)

                service =
                    createComicSourceService(
                        platformServices = platform,
                        fileSystem = fileSystem,
                        networkClient = network,
                        sourceStateRepository = database.sources,
                        settingsStore = settings,
                    )
                val restored = service.sources.value.single()
                assertEquals("lazy_source", restored.key)
                assertEquals(listOf("Latest"), restored.explorePages.map { page -> page.title })

                assertIs<AppResult.Success<ExplorePageContent>>(service.explore("lazy_source", pageIndex = 0))
                assertEquals("true", database.sources.getData("lazy_source", "initialized"))
                assertEquals(bytecodes, fileSystem.list(cache / QUICKJS_KT_VERSION))
                service.close()
                database.sources.deleteData("lazy_source", "initialized")

                service =
                    createComicSourceService(
                        platformServices = platform,
                        fileSystem = fileSystem,
                        networkClient = network,
                        sourceStateRepository = database.sources,
                        settingsStore = settings,
                    )
                service.initialize()
                assertNull(database.sources.getData("lazy_source", "initialized"))

                assertIs<AppResult.Success<ExplorePageContent>>(service.explore("lazy_source", pageIndex = 0))
                assertEquals("true", database.sources.getData("lazy_source", "initialized"))
            } finally {
                service.close()
                network.close()
                cookies.close()
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun loadsAndInvokesCompatibleSourceScript() =
        runBlocking {
            val root = Files.createTempDirectory("venera-source-test").toFile().toOkioPath()
            val platform = TestPlatformServices(root, versionName = "2.0.0")
            val fileSystem = FileSystem.SYSTEM
            fileSystem.createDirectories(root / "comic_source")
            fileSystem.write(root / "comic_source" / "test.js") { writeUtf8(TEST_SOURCE) }
            val database = AppDatabase(platform.createDatabaseDriver())
            val settings = SettingsStore(fileSystem, root).also { it.load() }
            val cookies = DatabaseCookieStorage(database.database)
            val network = NetworkClient(cookies, settings.settings.value)
            val sourceUiController = SourceUiController().also(SourceUiController::attach)
            val service =
                createComicSourceService(
                    platformServices = platform,
                    fileSystem = fileSystem,
                    networkClient = network,
                    sourceStateRepository = database.sources,
                    settingsStore = settings,
                    sourceUiController = sourceUiController,
                )
            try {
                service.reload()
                assertEquals(listOf("test_source"), service.sources.value.map { it.key })
                val source = service.sources.value.single()
                assertTrue(source.hasComicLike)
                assertTrue(source.hasComments)
                assertTrue(source.hasSendComment)
                assertTrue(source.hasCommentLike)
                assertTrue(source.hasCommentVote)
                assertTrue(source.hasStarRating)
                assertTrue(source.hasThumbnails)
                assertTrue(source.hasArchiveDownload)
                assertTrue(source.enableTagsSuggestions)
                assertTrue(source.enableTagsTranslate)
                assertEquals("https://example.com/login", source.account?.loginWebsite)

                val explore = assertIs<AppResult.Success<*>>(service.explore("test_source", 0))
                val exploreContent = assertIs<ExplorePageContent>(explore.value)
                assertEquals(
                    "Latest",
                    exploreContent.comics.single().title,
                )
                assertTrue(exploreContent.usesNext)
                assertEquals("page-2", exploreContent.next)

                val search = assertIs<AppResult.Success<*>>(service.search("test_source", "needle"))
                val page = search.value as com.lings.venera.model.ComicPage
                assertEquals("needle", page.comics.single().title)
                assertEquals("test_source", page.comics.single().sourceKey)
                assertTrue(page.usesNext)
                val searchOptions = assertIs<AppResult.Success<*>>(service.searchOptions("test_source"))
                assertEquals(
                    "Language",
                    (searchOptions.value as List<*>)
                        .single()
                        .let {
                            it as com.lings.venera.model.OptionGroup
                        }.label,
                )

                val details = assertIs<AppResult.Success<*>>(service.loadDetails("test_source", "comic-1"))
                val comicDetails = assertIs<com.lings.venera.model.ComicDetails>(details.value)
                assertEquals("Details comic-1", comicDetails.title)
                assertEquals(
                    listOf("Series", "Extra"),
                    comicDetails.chapters?.groups?.map { group -> group.title },
                )
                assertEquals(
                    listOf("chapter-1", "chapter-2"),
                    comicDetails.chapters?.all?.map { chapter -> chapter.id },
                )
                val deleted =
                    assertIs<AppResult.Failure>(service.loadDetails("test_source", "deleted-comic"))
                assertTrue(deleted.message.contains(DELETED_COMIC_MESSAGE))
                assertFalse(deleted.message.contains('\uFFFD'))

                val pages = assertIs<AppResult.Success<*>>(service.loadPages("test_source", "comic-1", "chapter-1"))
                assertEquals(listOf("https://example.com/1.jpg", "https://example.com/2.jpg"), pages.value)
                val imageConfig =
                    assertIs<AppResult.Success<*>>(
                        service.imageLoadingConfig("test_source", "image-key", "comic-1", "chapter-1"),
                    )
                val config = imageConfig.value as com.lings.venera.model.ImageLoadingConfig
                assertEquals(
                    "https://example.com/image-key",
                    config.url,
                )
                assertEquals("POST", config.method)
                assertContentEquals(byteArrayOf(0, 127, 128.toByte(), 255.toByte()), config.bodyBytes)
                assertNotNull(config.responseCallbackId)
                assertNotNull(config.loadFailedCallbackId)
                assertTrue(config.modifyImageScript.orEmpty().contains("modifyImage"))
                assertContentEquals(
                    byteArrayOf(9, 3, 2, 1),
                    assertIs<AppResult.Success<ByteArray>>(
                        service.processImageResponse(
                            "test_source",
                            config.responseCallbackId,
                            byteArrayOf(1, 2, 3),
                        ),
                    ).value,
                )
                assertContentEquals(
                    byteArrayOf(9, 6, 5, 4),
                    assertIs<AppResult.Success<ByteArray>>(
                        service.processImageResponse(
                            "test_source",
                            config.responseCallbackId,
                            byteArrayOf(4, 5, 6),
                        ),
                    ).value,
                )
                val recovered =
                    assertNotNull(
                        assertIs<AppResult.Success<com.lings.venera.model.ImageLoadingConfig?>>(
                            service.recoverImageLoadingConfig(
                                "test_source",
                                config.loadFailedCallbackId,
                                config.url,
                            ),
                        ).value,
                    )
                assertEquals("https://example.com/retry/image-key", recovered.url)
                assertContentEquals(
                    byteArrayOf(7, 4, 5),
                    assertIs<AppResult.Success<ByteArray>>(
                        service.processImageResponse(
                            "test_source",
                            assertNotNull(recovered.responseCallbackId),
                            byteArrayOf(4, 5),
                        ),
                    ).value,
                )
                val thumbnailConfig =
                    assertIs<AppResult.Success<com.lings.venera.model.ImageLoadingConfig>>(
                        service.thumbnailLoadingConfig("test_source", "thumbnail-key"),
                    ).value
                assertNotNull(thumbnailConfig.responseCallbackId)
                assertNull(thumbnailConfig.loadFailedCallbackId)
                assertNull(thumbnailConfig.modifyImageScript)
                service.releaseImageCallbacks(
                    "test_source",
                    listOfNotNull(
                        config.responseCallbackId,
                        config.loadFailedCallbackId,
                        recovered.responseCallbackId,
                        recovered.loadFailedCallbackId,
                        thumbnailConfig.responseCallbackId,
                    ),
                )
                val initialRequests = AtomicInteger()
                val retryRequests = AtomicInteger()
                val initialRequestBody = AtomicReference<ByteArray>()
                val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
                server.createContext("/initial") { exchange ->
                    initialRequests.incrementAndGet()
                    initialRequestBody.set(exchange.requestBody.readBytes())
                    exchange.sendResponseHeaders(503, -1)
                    exchange.close()
                }
                server.createContext("/retry") { exchange ->
                    retryRequests.incrementAndGet()
                    val body = RETRY_IMAGE_BODY
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { output -> output.write(body) }
                }
                server.start()
                val processor = createCustomImageProcessor()
                try {
                    val baseUrl = "http://127.0.0.1:${server.address.port}"
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript(
                            "ComicSource.sources.test_source.imageTestBase = '$baseUrl'",
                        ),
                    )
                    val images =
                        ImageRepository(
                            fileSystem = fileSystem,
                            paths = platform.paths,
                            cache = database.cache,
                            networkClient = network,
                            sourceService = service,
                            settingsStore = settings,
                            customImageProcessor = processor,
                        )
                    val loaded =
                        assertIs<AppResult.Success<String>>(
                            images.loadReaderImage(
                                sourceKey = "test_source",
                                imageKey = "integration-image",
                                comicId = "comic-1",
                                chapterId = "chapter-1",
                                page = 1,
                            ),
                        )
                    // The source's onResponse callback prepends 7. Image data must look like an image now,
                    // so the body is long enough and binary.
                    assertContentEquals(
                        byteArrayOf(7) + RETRY_IMAGE_BODY,
                        fileSystem.read(loaded.value.toPath()) { readByteArray() },
                    )
                    assertEquals(1, initialRequests.get())
                    assertEquals(1, retryRequests.get())
                    assertContentEquals(
                        byteArrayOf(0, 127, 128.toByte(), 255.toByte()),
                        initialRequestBody.get(),
                    )
                    assertIs<AppResult.Success<String>>(
                        images.loadReaderImage(
                            sourceKey = "test_source",
                            imageKey = "integration-image",
                            comicId = "comic-1",
                            chapterId = "chapter-1",
                            page = 1,
                        ),
                    )
                    assertEquals(1, initialRequests.get())
                    assertEquals(1, retryRequests.get())
                    assertIs<AppResult.Success<String>>(
                        images.loadReaderImage(
                            sourceKey = "test_source",
                            imageKey = "integration-image",
                            comicId = "comic-1",
                            chapterId = "chapter-1",
                            page = 2,
                        ),
                    )
                    assertEquals(2, initialRequests.get())
                    assertEquals(2, retryRequests.get())
                    settings.update { current ->
                        current.copy(
                            enableCustomImageProcessing = true,
                            customImageProcessing =
                                """
                                function processImage(image) {
                                    const bytes = new Uint8Array(image);
                                    bytes.reverse();
                                    return bytes.buffer;
                                }
                                """.trimIndent(),
                        )
                    }
                    val customProcessed =
                        assertIs<AppResult.Success<String>>(
                            images.loadReaderImage(
                                sourceKey = "test_source",
                                imageKey = "integration-image",
                                comicId = "comic-1",
                                chapterId = "chapter-1",
                                page = 1,
                            ),
                        )
                    assertContentEquals(
                        (byteArrayOf(7) + RETRY_IMAGE_BODY).reversedArray(),
                        fileSystem.read(customProcessed.value.toPath()) { readByteArray() },
                    )
                    assertEquals(3, initialRequests.get())
                    assertEquals(3, retryRequests.get())
                } finally {
                    processor.close()
                    server.stop(0)
                }
                val thumbnails = assertIs<AppResult.Success<*>>(service.loadThumbnails("test_source", "comic-1"))
                assertEquals(listOf("thumbnail-1"), (thumbnails.value as com.lings.venera.model.ThumbnailPage).images)

                val category = assertIs<AppResult.Success<*>>(service.category("test_source"))
                val categoryDefinition = category.value as com.lings.venera.model.CategoryDefinition
                val categoryItem =
                    categoryDefinition.parts
                        .single()
                        .categories
                        .single()
                assertEquals("\u7c7b\u578b \uD83D\uDE00", categoryDefinition.parts.single().name)
                assertEquals("\u52a8\u4f5c \uD83D\uDE00", categoryItem.label)
                assertEquals(
                    "\u52a8\u4f5c \uD83D\uDE00",
                    categoryItem.target.attributes
                        .getValue("text")
                        .jsonPrimitive.content,
                )
                assertEquals(category.value, service.cachedCategory("test_source"))
                assertEquals(
                    "1",
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript("globalThis.categoryLoadCount ?? 0"),
                    ).value,
                )
                assertIs<AppResult.Success<*>>(service.category("test_source"))
                assertEquals(
                    "1",
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript("globalThis.categoryLoadCount ?? 0"),
                    ).value,
                )
                assertIs<AppResult.Success<*>>(service.category("test_source", refresh = true))
                assertEquals(
                    "2",
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript("globalThis.categoryLoadCount ?? 0"),
                    ).value,
                )
                val categoryOptions = assertIs<AppResult.Success<*>>(service.categoryOptions("test_source", "Action"))
                assertEquals(
                    "Sort",
                    (categoryOptions.value as List<*>).single().let { it as com.lings.venera.model.OptionGroup }.label,
                )

                val rankingOptions = assertIs<AppResult.Success<*>>(service.rankingOptions("test_source"))
                assertEquals(
                    "Daily",
                    (rankingOptions.value as List<*>)
                        .single()
                        .let {
                            it as com.lings.venera.model.SelectOption
                        }.label,
                )
                val ranking = assertIs<AppResult.Success<*>>(service.ranking("test_source", "daily"))
                assertEquals("Ranking daily", (ranking.value as com.lings.venera.model.ComicPage).comics.single().title)

                val comments = assertIs<AppResult.Success<*>>(service.comments("test_source", "comic-1"))
                val commentPage = assertIs<com.lings.venera.model.CommentPage>(comments.value)
                assertEquals(
                    "A compatible comment \uD83D\uDE00",
                    commentPage
                        .comments
                        .first()
                        .content,
                )
                assertEquals(30, commentPage.comments.size)
                assertEquals(2, commentPage.maxPage)
                val sentComment = "hello \uD83D\uDE00"
                assertIs<AppResult.Success<*>>(service.sendComment("test_source", "comic-1", sentComment))
                assertEquals(
                    JsonPrimitive(sentComment).toString(),
                    database.sources.getData("test_source", "lastComment"),
                )
                assertIs<AppResult.Success<*>>(service.likeComic("test_source", "comic-1", true))
                assertEquals(
                    4,
                    assertIs<AppResult.Success<*>>(
                        service.likeComment("test_source", "comic-1", null, "comment-1", true),
                    ).value,
                )
                assertEquals(
                    7,
                    assertIs<AppResult.Success<*>>(
                        service.voteComment("test_source", "comic-1", null, "comment-1", up = true, cancel = false),
                    ).value,
                )
                assertIs<AppResult.Success<*>>(service.rateComic("test_source", "comic-1", 8))
                val tagTarget = assertIs<AppResult.Success<*>>(service.clickTag("test_source", "artist", "Tester"))
                assertEquals(
                    "search",
                    (tagTarget.value as com.lings.venera.model.PageJumpTarget).page,
                )
                assertEquals(
                    "artist:Tester selected",
                    assertIs<AppResult.Success<*>>(
                        service.tagSuggestionSelected("test_source", "artist", "Tester"),
                    ).value,
                )
                assertEquals(
                    "linked-id",
                    assertIs<AppResult.Success<*>>(service.resolveLink("https://example.com/comic/linked-id"))
                        .value
                        .let { it as com.lings.venera.model.ComicKey }
                        .id,
                )
                val archives = assertIs<AppResult.Success<*>>(service.archives("test_source", "comic-1"))
                assertEquals(
                    "archive-1",
                    (archives.value as List<*>).single().let { it as com.lings.venera.model.ArchiveInfo }.id,
                )
                assertEquals(
                    "https://example.com/archive-1.zip",
                    assertIs<AppResult.Success<*>>(
                        service.archiveDownloadUrl("test_source", "comic-1", "archive-1"),
                    ).value,
                )
                assertTrue(
                    assertIs<AppResult.Success<*>>(
                        service.checkWebLogin("test_source", "https://example.com/done", "Done"),
                    ).value as Boolean,
                )
                assertTrue(
                    assertIs<AppResult.Success<*>>(
                        service.validateLoginCookies("test_source", listOf("session=value")),
                    ).value as Boolean,
                )
                val accountItems = assertIs<AppResult.Success<*>>(service.accountInfoItems("test_source"))
                assertEquals(
                    "Premium",
                    (accountItems.value as List<*>)
                        .single()
                        .let { it as com.lings.venera.model.SourceAccountInfoItem }
                        .data,
                )
                assertIs<AppResult.Success<*>>(service.invokeAccountInfoItem("test_source", 0))
                assertEquals(
                    "true",
                    assertIs<AppResult.Success<String>>(service.evaluateJavaScript("globalThis.accountTapped")).value,
                )
                assertEquals("2", assertIs<AppResult.Success<String>>(service.evaluateJavaScript("1 + 1")).value)
                assertEquals(
                    "true",
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript(
                            """
                            (() => {
                              const document = new HtmlDocument(
                                "<a id='favorite' class='action'><img> Add to Favorites</a>" +
                                "<script>var token = 'token';</script>"
                              );
                              const favorite = document.getElementById("favorite");
                              const script = document.querySelectorAll("script")
                                .find(element => element.text.includes("var token"));
                              const valid = favorite.text === " Add to Favorites" &&
                                script?.nodes[0]?.type === "text";
                              const malformedSelector = document.querySelectorAll("[");
                              document.dispose();
                              document.dispose();
                              return valid && malformedSelector.length === 0 &&
                                document.querySelectorAll("*").length === 0 &&
                                favorite.children.length === 0 &&
                                Object.keys(favorite.attributes).length === 0 &&
                                favorite.classNames.length === 0;
                            })()
                            """.trimIndent(),
                        ),
                    ).value,
                )
                assertEquals(
                    "true",
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript(
                            "(() => { const bytes = new Uint8Array(70000); bytes[0] = 0xAB; " +
                                "const hex = Convert.hexEncode(bytes); " +
                                "return hex.length === 140000 && hex.startsWith('ab'); })()",
                        ),
                    ).value,
                )
                assertEquals(
                    "true",
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript(
                            "__veneraNativeSendMessage({" +
                                "__venera_bridge_utf8__: new Uint8Array([255])}) === null && " +
                                "__veneraNativeSendMessage({" +
                                "'__venera_bridge_key__:not-hex': true}) === null",
                        ),
                    ).value,
                )
                assertEquals(
                    "true",
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript(
                            "Convert.decodeUtf8(Convert.encodeUtf8('\u4e2d\u6587 😀')) === '\u4e2d\u6587 😀' && " +
                                "__veneraUtf8Text(new Uint8Array([255])) === String.fromCharCode(0xFFFD)",
                        ),
                    ).value,
                )
                assertEquals(
                    "true",
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript(
                            """
                            (() => {
                              const data = {
                                "\u4e2d\u6587\u952e": "\u503c",
                                "__venera_bridge_utf8__": "ordinary value",
                                "__venera_bridge_key__:custom": "prefix"
                              };
                              Object.defineProperty(data, "__proto__", {
                                value: "prototype value",
                                enumerable: true
                              });
                              const zeroKey = "zero" + String.fromCharCode(0) + "key";
                              const zeroValue = "zero" + String.fromCharCode(0) + "value";
                              data[zeroKey] = zeroValue;
                              sendMessage({
                                method: "save_data",
                                key: "test_source",
                                data_key: "bridge_round_trip",
                                data
                              });
                              const restored = sendMessage({
                                method: "load_data",
                                key: "test_source",
                                data_key: "bridge_round_trip"
                              });
                              return restored["\u4e2d\u6587\u952e"] === "\u503c" &&
                                restored["__venera_bridge_utf8__"] === "ordinary value" &&
                                restored["__venera_bridge_key__:custom"] === "prefix" &&
                                Object.prototype.hasOwnProperty.call(restored, "__proto__") &&
                                restored["__proto__"] === "prototype value" &&
                                restored[zeroKey] === zeroValue;
                            })()
                            """.trimIndent(),
                        ),
                    ).value,
                )
                assertEquals(
                    "true",
                    assertIs<AppResult.Success<String>>(
                        service.evaluateJavaScript(
                            "compute(\"() => ({'\u4e2d\u6587\u952e': '\u503c 😀'})\")" +
                                ".then(value => value['\u4e2d\u6587\u952e'] === '\u503c 😀')",
                        ),
                    ).value,
                )
                val cyclicBridgeValue =
                    assertIs<AppResult.Failure>(
                        service.evaluateJavaScript(
                            "(() => { const value = {}; value.self = value; " +
                                "return sendMessage({method: 'log', content: value}); })()",
                        ),
                    )
                assertTrue(cyclicBridgeValue.message.contains("cyclic bridge value"))
                val deeplyNestedBridgeValue =
                    assertIs<AppResult.Failure>(
                        service.evaluateJavaScript(
                            "(() => { let value = {}; let current = value; " +
                                "for (let i = 0; i < 130; i++) { current.next = {}; current = current.next; } " +
                                "return sendMessage({method: 'log', content: value}); })()",
                        ),
                    )
                assertTrue(deeplyNestedBridgeValue.message.contains("nesting is too deep"))
                assertEquals("3", assertIs<AppResult.Success<String>>(service.evaluateJavaScript("1 + 2")).value)
                assertIs<AppResult.Failure>(
                    service.evaluateJavaScript(
                        "sendMessage({method: 'save_data', key: 'test_source', " +
                            "data_key: 'setting', data: {invalid: true}})",
                    ),
                )
                val loadingEvent =
                    async(start = CoroutineStart.UNDISPATCHED) {
                        sourceUiController.events.filterIsInstance<SourceUiEvent.LoadingStarted>().first()
                    }
                assertIs<AppResult.Success<String>>(
                    service.evaluateJavaScript(
                        "globalThis.loadingCancelled = false; " +
                            "UI.showLoading(() => { globalThis.loadingCancelled = true; })",
                    ),
                )
                sourceUiController.cancelLoadingByUser(loadingEvent.await())
                withTimeout(5_000.milliseconds) {
                    while (
                        assertIs<AppResult.Success<String>>(
                            service.evaluateJavaScript("globalThis.loadingCancelled"),
                        ).value != "true"
                    ) {
                        delay(10.milliseconds)
                    }
                }
                assertEquals("\"ok\"", database.sources.getData("test_source", "account"))
                assertIs<AppResult.Success<*>>(
                    service.completeWebLogin("test_source", mapOf("token" to "web-token")),
                )
                assertEquals("{\"token\":\"web-token\"}", database.sources.getData("test_source", "_localStorage"))

                val folders = assertIs<AppResult.Success<*>>(service.favoriteFolders("test_source", "comic-1"))
                assertTrue(
                    (folders.value as List<*>)
                        .single()
                        .let { it as com.lings.venera.model.NetworkFavoriteFolder }
                        .isSelected,
                )
                val favorites = assertIs<AppResult.Success<*>>(service.networkFavorites("test_source", "folder-1"))
                assertEquals(
                    "Favorite folder-1",
                    (favorites.value as com.lings.venera.model.ComicPage).comics.single().title,
                )
                assertIs<AppResult.Success<*>>(service.addNetworkFavoriteFolder("test_source", "New"))
                assertIs<AppResult.Success<*>>(service.deleteNetworkFavoriteFolder("test_source", "folder-1"))

                database.favorites.createFolder("Follow")
                database.favorites.add(
                    FavoriteItem(
                        folderName = "Follow",
                        comicId = "comic-1",
                        sourceKey = "test_source",
                        title = "Tracked comic",
                        cover = "cover",
                        createdAt = 1,
                        displayOrder = 0,
                        lastUpdateTime = "2026-01-01",
                    ),
                )
                settings.update { it.copy(followUpdatesFolder = "Follow") }
                val implicitData = ImplicitDataStore(fileSystem, root).also { it.load() }
                val followUpdates = FollowUpdatesService(database.favorites, service, settings, implicitData)
                val report = assertIs<AppResult.Success<*>>(followUpdates.checkNow())
                assertEquals(1, (report.value as FollowUpdatesReport).updated)
                assertTrue(
                    database.favorites
                        .allNow("Follow")
                        .single()
                        .hasNewUpdate,
                )
                assertEquals(
                    "Details comic-1",
                    database.favorites
                        .allNow("Follow")
                        .single()
                        .title,
                )
                assertEquals(
                    "Author",
                    database.favorites
                        .allNow("Follow")
                        .single()
                        .author,
                )
                database.favorites.add(
                    database.favorites
                        .allNow("Follow")
                        .single()
                        .copy(lastUpdateTime = "2026-1-2", hasNewUpdate = false),
                )
                val equivalentDateReport = assertIs<AppResult.Success<*>>(followUpdates.checkNow())
                assertEquals(0, (equivalentDateReport.value as FollowUpdatesReport).updated)
                assertFalse(
                    database.favorites
                        .allNow("Follow")
                        .single()
                        .hasNewUpdate,
                )

                assertIs<AppResult.Success<String>>(
                    service.evaluateJavaScript(
                        "globalThis.deletedComicLoadCount = 0; " +
                            "globalThis.notFoundComicLoadCount = 0; " +
                            "globalThis.goneComicLoadCount = 0",
                    ),
                )
                listOf(
                    "deleted-comic" to "Deleted comic",
                    "http-404-comic" to "Not found comic",
                    "http-410-comic" to "Gone comic",
                ).forEachIndexed { index, (comicId, title) ->
                    database.favorites.add(
                        FavoriteItem(
                            folderName = "Follow",
                            comicId = comicId,
                            sourceKey = "test_source",
                            title = title,
                            cover = "cover",
                            createdAt = index + 2L,
                            displayOrder = index + 1L,
                            hasNewUpdate = true,
                        ),
                    )
                }
                val unavailableReport =
                    assertIs<AppResult.Success<*>>(followUpdates.checkNow()).value as FollowUpdatesReport
                assertEquals(4, unavailableReport.checked)
                assertEquals(3, unavailableReport.failed)
                val unavailableItems =
                    database.favorites
                        .allNow("Follow")
                        .filter { item -> item.comicId != "comic-1" }
                assertEquals(
                    setOf("deleted-comic", "http-404-comic", "http-410-comic"),
                    unavailableItems.map(FavoriteItem::comicId).toSet(),
                )
                assertTrue(unavailableItems.all(FavoriteItem::isUnavailableForFollowUpdates))
                assertFalse(unavailableItems.any(FavoriteItem::hasNewUpdate))

                val repeatedReport =
                    assertIs<AppResult.Success<*>>(followUpdates.checkNow()).value as FollowUpdatesReport
                assertEquals(1, repeatedReport.checked)
                assertEquals(0, repeatedReport.failed)
                listOf(
                    "deletedComicLoadCount",
                    "notFoundComicLoadCount",
                    "goneComicLoadCount",
                ).forEach { counter ->
                    assertEquals(
                        "1",
                        assertIs<AppResult.Success<String>>(
                            service.evaluateJavaScript("globalThis.$counter"),
                        ).value,
                    )
                }
            } finally {
                sourceUiController.detach()
                service.close()
                network.close()
                cookies.close()
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun importsLegacySourceDataBeforeInitializationOnlyOnce() =
        runBlocking {
            val root = Files.createTempDirectory("venera-source-data-test").toFile().toOkioPath()
            val platform = TestPlatformServices(root)
            val fileSystem = FileSystem.SYSTEM
            fileSystem.createDirectories(root / "comic_source")
            fileSystem.write(root / "comic_source" / "legacy.js") {
                writeUtf8(
                    """
                    class LegacyDataSource extends ComicSource {
                        name = "Legacy Data";
                        key = "legacy_data";
                        version = "1.0.0";
                        init() {
                            this.saveData("initializedAccount", this.loadData("account"));
                        }
                    }
                    """.trimIndent(),
                )
            }
            val legacyData = root / "comic_source" / "legacy_data.data"
            fileSystem.write(legacyData) { writeUtf8("{\"account\":{\"token\":\"old\"}}") }
            val database = AppDatabase(platform.createDatabaseDriver())
            val settings = SettingsStore(fileSystem, root).also { it.load() }
            val cookies = DatabaseCookieStorage(database.database)
            val network = NetworkClient(cookies, settings.settings.value)
            val service =
                createComicSourceService(
                    platformServices = platform,
                    fileSystem = fileSystem,
                    networkClient = network,
                    sourceStateRepository = database.sources,
                    settingsStore = settings,
                )
            try {
                service.reload()

                assertEquals("{\"token\":\"old\"}", database.sources.getData("legacy_data", "account"))
                assertEquals(
                    "{\"token\":\"old\"}",
                    database.sources.getData("legacy_data", "initializedAccount"),
                )
                assertEquals("{}", fileSystem.read(legacyData) { readUtf8() })

                database.sources.deleteData("legacy_data", "account")
                service.reload()

                assertNull(database.sources.getData("legacy_data", "account"))
                assertEquals("null", database.sources.getData("legacy_data", "initializedAccount"))
            } finally {
                service.close()
                network.close()
                cookies.close()
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun replacesRenamedSourcesAndRemovesEveryDuplicate() =
        runBlocking {
            val root = Files.createTempDirectory("venera-source-replace-test").toFile().toOkioPath()
            val platform = TestPlatformServices(root)
            val fileSystem = FileSystem.SYSTEM
            val sourceDirectory = root / "comic_source"
            fileSystem.createDirectories(sourceDirectory)
            val firstSource = duplicateSourceScript("FirstSource", "1.0.0")
            val secondSource = duplicateSourceScript("SecondSource", "2.0.0")
            val thirdSource = duplicateSourceScript("ThirdSource", "3.0.0")
            fileSystem.write(sourceDirectory / "a.js") { writeUtf8(firstSource) }
            val database = AppDatabase(platform.createDatabaseDriver())
            val settings = SettingsStore(fileSystem, root).also { it.load() }
            val cookies = DatabaseCookieStorage(database.database)
            val network = NetworkClient(cookies, settings.settings.value)
            val service =
                createComicSourceService(
                    platformServices = platform,
                    fileSystem = fileSystem,
                    networkClient = network,
                    sourceStateRepository = database.sources,
                    settingsStore = settings,
                )
            try {
                service.reload()
                assertEquals(listOf("1.0.0"), service.sources.value.map { it.version })

                val installed =
                    assertIs<AppResult.Success<com.lings.venera.model.ComicSourceInfo>>(
                        service.installCode("z.js", secondSource),
                    )
                assertEquals("duplicate_source", installed.value.key)
                assertEquals("2.0.0", installed.value.version)
                assertFalse(fileSystem.exists(sourceDirectory / "a.js"))
                assertTrue(fileSystem.exists(sourceDirectory / "z.js"))
                assertEquals(listOf("z.js"), service.sources.value.map { it.fileName })

                fileSystem.write(sourceDirectory / "b.js") { writeUtf8(thirdSource) }
                service.reload()
                assertEquals(1, service.sources.value.size)
                assertTrue(fileSystem.exists(sourceDirectory / "b.js"))
                assertTrue(fileSystem.exists(sourceDirectory / "z.js"))

                assertIs<AppResult.Success<Unit>>(service.remove("duplicate_source"))
                assertFalse(fileSystem.exists(sourceDirectory / "b.js"))
                assertFalse(fileSystem.exists(sourceDirectory / "z.js"))
                assertTrue(service.sources.value.isEmpty())
            } finally {
                service.close()
                network.close()
                cookies.close()
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }

    @Test
    fun loadsUrlOnlySourceEntriesAndSkipsMalformedEntries() =
        runBlocking {
            val root = Files.createTempDirectory("venera-source-index-test").toFile().toOkioPath()
            val platform = TestPlatformServices(root)
            val fileSystem = FileSystem.SYSTEM
            val database = AppDatabase(platform.createDatabaseDriver())
            val settings = SettingsStore(fileSystem, root).also { it.load() }
            val cookies = DatabaseCookieStorage(database.database)
            val network = NetworkClient(cookies, settings.settings.value)
            val service =
                createComicSourceService(
                    platformServices = platform,
                    fileSystem = fileSystem,
                    networkClient = network,
                    sourceStateRepository = database.sources,
                    settingsStore = settings,
                )
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val accept = AtomicReference<String>()
            val acceptEncoding = AtomicReference<String>()
            val authorization = AtomicReference<String?>()
            val postedContentType = AtomicReference<String>()
            val postedBody = AtomicReference<String>()
            try {
                val baseUrl = "http://127.0.0.1:${server.address.port}"
                server.createContext("/index.json") { exchange ->
                    val body =
                        """
                        [
                          {"name":"Broken","key":1},
                          {
                            "name":"URL Source",
                            "url":"$baseUrl/url-source.js",
                            "key":"url_source",
                            "version":"1.0.0"
                          },
                          {
                            "name":"Duplicated URL Source",
                            "url":"$baseUrl/duplicate-source.js",
                            "key":"url_source",
                            "version":"9.9.9"
                          }
                        ]
                        """.trimIndent().encodeToByteArray()
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { output -> output.write(body) }
                }
                server.createContext("/url-source.js") { exchange ->
                    val body =
                        """
                        class UrlSource extends ComicSource {
                            name = "URL Source";
                            key = "url_source";
                            version = "1.0.0";
                            async init() {
                                const response = await Network.get(
                                    "$baseUrl/payload",
                                    {
                                      "Accept": "application/vnd.example.v1+json",
                                      "Accept-Encoding": "br, zstd, gzip",
                                      "Authorization": ""
                                    }
                                );
                                const parsed = JSON.parse(response.body);
                                const legacy = await Network.get("$baseUrl/gb18030", {});
                                const posted = await Network.post(
                                    "$baseUrl/echo",
                                    {},
                                    {message: "json-body"}
                                );
                                 this.saveData("networkProbe", {
                                     status: response.status,
                                     value: parsed.nested.value,
                                     text: parsed.text,
                                     legacyText: JSON.parse(legacy.body).message,
                                     header: response.headers["x-test"],
                                    posted: JSON.parse(posted.body).message
                                });
                            }
                        }
                        """.trimIndent().encodeToByteArray()
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { output -> output.write(body) }
                }
                server.createContext("/payload") { exchange ->
                    accept.set(exchange.requestHeaders.getFirst("Accept"))
                    acceptEncoding.set(exchange.requestHeaders.getFirst("Accept-Encoding"))
                    authorization.set(exchange.requestHeaders.getFirst("Authorization"))
                    val body =
                        byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
                            "{\"nested\":{\"value\":7},\"text\":\"Response \uD83D\uDE00\"}".encodeToByteArray()
                    exchange.responseHeaders.add("X-Test", "yes")
                    exchange.responseHeaders.add("Content-Type", "application/json; Charset=UTF-8")
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { output -> output.write(body) }
                }
                server.createContext("/echo") { exchange ->
                    postedContentType.set(exchange.requestHeaders.getFirst("Content-Type"))
                    val body = exchange.requestBody.use { input -> input.readBytes() }
                    postedBody.set(body.decodeToString())
                    // Some Chinese APIs incorrectly label GB18030 response bytes as UTF-8.
                    exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { output -> output.write(body) }
                }
                server.createContext("/gb18030") { exchange ->
                    val body =
                        "{\"message\":\"$DELETED_COMIC_MESSAGE\"}"
                            .toByteArray(Charset.forName("GB18030"))
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { output -> output.write(body) }
                }
                server.start()

                val entries =
                    assertIs<AppResult.Success<List<com.lings.venera.model.SourceIndexEntry>>>(
                        service.loadIndex("$baseUrl/index.json"),
                    ).value
                assertEquals(listOf("url_source", "url_source"), entries.map { it.key })
                assertEquals(2, entries.map { it.url }.distinct().size)

                val installed =
                    assertIs<AppResult.Success<com.lings.venera.model.ComicSourceInfo>>(
                        service.install(entries.first(), "$baseUrl/index.json"),
                    ).value
                assertEquals("url_source", installed.key)
                assertEquals("url-source.js", installed.fileName)
                val probe =
                    AppJson
                        .parseToJsonElement(requireNotNull(database.sources.getData("url_source", "networkProbe")))
                        .jsonObject
                assertEquals(200, probe.getValue("status").jsonPrimitive.int)
                assertEquals(7, probe.getValue("value").jsonPrimitive.int)
                assertEquals("Response \uD83D\uDE00", probe.getValue("text").jsonPrimitive.content)
                assertEquals(DELETED_COMIC_MESSAGE, probe.getValue("legacyText").jsonPrimitive.content)
                assertEquals("yes", probe.getValue("header").jsonPrimitive.content)
                assertEquals("json-body", probe.getValue("posted").jsonPrimitive.content)
                assertEquals("application/vnd.example.v1+json", accept.get())
                assertNull(authorization.get())
                assertTrue(acceptEncoding.get().contains("gzip"))
                assertFalse(acceptEncoding.get().contains("br"))
                assertFalse(acceptEncoding.get().contains("zstd"))
                assertTrue(postedContentType.get().startsWith("application/json"))
                assertEquals("{\"message\":\"json-body\"}", postedBody.get())
            } finally {
                server.stop(0)
                service.close()
                network.close()
                cookies.close()
                database.close()
                fileSystem.deleteRecursively(root)
            }
        }
}

private fun duplicateSourceScript(className: String, version: String): String =
    """
    class $className extends ComicSource {
        name = "Duplicate Source";
        key = "duplicate_source";
        version = "$version";
    }
    """.trimIndent()

internal class TestPlatformServices(
    root: Path,
    override val versionName: String = "1.14.3",
) : PlatformServices {
    override val platform = AppPlatform.Windows
    override val paths = AppPaths(dataDirectory = root, cacheDirectory = root / "cache")
    override val databasePath: Path = root / "venera.db"
    override val systemLocale = "en_US"
    override val incomingLinks = emptyFlow<String>()
    override val volumeKeyEvents = emptyFlow<com.lings.venera.platform.VolumeKeyEvent>()

    override fun createDatabaseDriver(): SqlDriver =
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)

    override suspend fun pickFiles(
        filters: List<FilePickerFilter>,
        allowMultiple: Boolean,
    ): List<PickedFile> = emptyList()

    override suspend fun pickDirectory(): Path? = null

    override suspend fun saveFile(
        suggestedName: String,
        bytes: ByteArray,
        filter: FilePickerFilter?,
    ): String? = null

    override suspend fun readClipboardText(): String? = null

    override suspend fun writeClipboardText(text: String) = Unit

    override fun openUrl(url: String) = true

    override fun shareText(text: String) = true

    override fun shareFile(path: Path, mimeType: String?) = true

    override suspend fun authenticate(reason: String) = AuthenticationResult.Unavailable

    override fun setKeepScreenOn(enabled: Boolean) = Unit

    override fun setVolumeKeyHandlingEnabled(enabled: Boolean) = Unit

    override fun close() = Unit
}

private val RETRY_IMAGE_BODY = byteArrayOf(4, 5) + ByteArray(126) { index -> (0x80 + index).toByte() }

private const val DELETED_COMIC_MESSAGE =
    "\u8be5\u6f2b\u753b\u4e0d\u5b58\u5728\u6216\u5df2\u88ab\u5220\u9664"

private val LAZY_SOURCE =
    """
    class LazySource extends ComicSource {
        name = "Lazy Source"
        key = "lazy_source"
        version = "1.0.0"

        init() {
            this.saveData("initialized", true)
        }

        explore = [{
            title: "Latest",
            type: "multiPageComicList",
            load: async () => ({comics: []})
        }]
    }
    """.trimIndent()

private val TEST_SOURCE =
    $$"""
    class TestSource extends ComicSource {
        name = "Test Source"
        key = "test_source"
        version = "1.0.0"

        isAppVersionAfter(target) {
            const current = APP.version.split(".");
            const expected = target.split(".");
            for (let index = 0; index < 3; index++) {
                if (parseInt(current[index]) < parseInt(expected[index])) return false;
            }
            return true;
        }

        account = {
            login: async () => true,
            logout: () => {},
            loginWithWebview: {
                url: "https://example.com/login",
                checkStatus: (url, title) => url.endsWith("/done") && title === "Done",
                onLoginSuccess: () => true
            },
            registerWebsite: "https://example.com/register",
            loginWithCookies: {
                fields: ["session"],
                validate: async (cookies) => cookies.includes("session=value")
            },
            infoItems: [{
                title: "Membership",
                data: () => "Premium",
                onTap: () => { globalThis.accountTapped = true; }
            }]
        }

        explore = [{
            title: "Latest",
            type: "multiPageComicList",
            loadNext: async (next) => ({
                comics: [new Comic({id: "1", title: "Latest", cover: "cover"})],
                next: next == null ? "page-2" : null
            })
        }]

        search = {
            optionList: [{label: "Language", options: ["all-All", "zh-Chinese"], default: "all"}],
            loadNext: async (keyword, options, next) => ({
                comics: [new Comic({id: "1", title: keyword, cover: "cover", tags: options})],
                next: null
            }),
            enableTagsSuggestions: true,
            onTagSuggestionSelected: (namespace, tag) => `${namespace}:${tag} selected`
        }

        category = {
            title: "Categories",
            parts: [{
                name: `\u7c7b\u578b ${String.fromCodePoint(0x1F600)}`,
                type: "dynamic",
                loader: () => {
                    globalThis.categoryLoadCount = (globalThis.categoryLoadCount ?? 0) + 1;
                    const label = `\u52a8\u4f5c ${String.fromCodePoint(0x1F600)}`;
                    return [{label, target: {page: "search", attributes: {text: label}}}];
                }
            }]
        }

        categoryComics = {
            optionList: [{label: "Sort", options: ["new-New", "popular-Popular"]}],
            load: async (category, param, options, page) => ({ comics: [] }),
            ranking: {
                options: {daily: "Daily"},
                load: async (option, page) => ({
                    comics: [new Comic({id: "rank-1", title: `Ranking ${option}`, cover: "cover"})]
                })
            }
        }

        comic = {
            loadInfo: async (id) => {
                if (id === "deleted-comic") {
                    globalThis.deletedComicLoadCount = (globalThis.deletedComicLoadCount ?? 0) + 1;
                    throw new Error("\u8be5\u6f2b\u753b\u4e0d\u5b58\u5728\u6216\u5df2\u88ab\u5220\u9664");
                }
                if (id === "http-404-comic") {
                    globalThis.notFoundComicLoadCount = (globalThis.notFoundComicLoadCount ?? 0) + 1;
                    const error = new Error("Comic request failed");
                    error.code = 404;
                    throw error;
                }
                if (id === "http-410-comic") {
                    globalThis.goneComicLoadCount = (globalThis.goneComicLoadCount ?? 0) + 1;
                    throw new Error("Request failed with HTTP 410 Gone");
                }
                return new ComicDetails({
                    title: `Details ${id}`,
                    cover: "cover",
                    tags: {author: ["Author"]},
                    chapters: this.isAppVersionAfter("1.3.0")
                        ? new Map([
                            ["Series", new Map([["chapter-1", "Chapter 1"]])],
                            ["Extra", new Map([["chapter-2", "Chapter 2"]])]
                        ])
                        : new Map([
                            ["chapter-1", "Chapter 1"],
                            ["chapter-2", "Chapter 2"]
                        ]),
                    updateTime: "2026-01-02"
                });
            },
            loadEp: async (id, ep) => ({
                images: ["https://example.com/1.jpg", "https://example.com/2.jpg"]
            }),
            onImageLoad: async (key) => {
                const marker = 9;
                const imageBase = this.imageTestBase;
                return {
                    url: imageBase ? `${imageBase}/initial` : `https://example.com/${key}`,
                    method: "POST",
                    data: new Uint8Array([0, 127, 128, 255]),
                    headers: {Referer: "test"},
                    modifyImage: `function modifyImage(image) { return image; }`,
                    onResponse: async (buffer) => {
                        const reversed = await compute(
                            "(input) => { const bytes = new Uint8Array(input); bytes.reverse(); return input; }",
                            buffer
                        );
                        const bytes = new Uint8Array(reversed);
                        const output = new Uint8Array(bytes.length + 1);
                        output[0] = marker;
                        output.set(bytes, 1);
                        return output.buffer;
                    },
                    onLoadFailed: () => {
                        const retryMarker = 7;
                        return {
                            url: imageBase ? `${imageBase}/retry` : `https://example.com/retry/${key}`,
                            onResponse: (buffer) => {
                                const bytes = new Uint8Array(buffer);
                                const output = new Uint8Array(bytes.length + 1);
                                output[0] = retryMarker;
                                output.set(bytes, 1);
                                return output;
                            }
                        };
                    }
                };
            },
            onThumbnailLoad: (key) => ({
                url: `https://example.com/thumb/${key}`,
                onResponse: (buffer) => buffer,
                modifyImage: `function modifyImage() { throw new Error("ignored"); }`,
                onLoadFailed: () => ({url: key})
            }),
            loadThumbnails: async () => ({thumbnails: ["thumbnail-1"], next: "next-page"}),
            loadComments: async (id, subId, page, replyTo) => ({
                comments: Array.from({length: 30}, (_, index) => ({
                    id: `comment-${index + 1}`,
                    userName: "Tester",
                    content: index === 0 ? `A compatible comment ${String.fromCodePoint(0x1F600)}` : `Comment ${index + 1}`
                })),
                maxPage: 2
            }),
            sendComment: async (id, subId, content) => {
                this.saveData("lastComment", content);
                return {success: true};
            },
            likeComic: async () => true,
            likeComment: async () => 4,
            voteComment: async () => 7,
            starRating: async () => true,
            onClickTag: (namespace, tag) => ({page: "search", attributes: {text: `${namespace}:${tag}`}}),
            idMatch: "^[a-z-]+$",
            link: {
                domains: ["example.com"],
                linkToId: () => "linked-id"
            },
            archive: {
                getArchives: async () => [{id: "archive-1", title: "Archive", description: "Original"}],
                getDownloadUrl: async (comicId, archiveId) => `https://example.com/${archiveId}.zip`
            },
            enableTagsTranslate: true
        }

        favorites = {
            multiFolder: true,
            loadFolders: async () => ({folders: {"folder-1": "Default"}, favorited: ["folder-1"]}),
            loadComics: async (page, folderId) => ({
                comics: [new Comic({id: "fav-1", title: `Favorite ${folderId}`, cover: "cover"})]
            }),
            addOrDelFavorite: async () => ({success: true}),
            addFolder: async () => true,
            deleteFolder: async () => true
        }
    }
    """.trimIndent()
