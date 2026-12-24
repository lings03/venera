package com.lings.venera.source

import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.LogLevel
import com.lings.venera.data.AppDatabase
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.data.FollowUpdatesReport
import com.lings.venera.data.FollowUpdatesService
import com.lings.venera.data.followUpdateDecision
import com.lings.venera.model.CategoryDefinition
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.FavoriteItem
import com.lings.venera.model.ImageLoadingConfig
import com.lings.venera.model.SourceIndexEntry
import com.lings.venera.model.comicUpdateTimeMarker
import com.lings.venera.model.displayComicUpdateTime
import com.lings.venera.model.normalizedComicUpdateDate
import com.lings.venera.network.NetworkClient
import com.lings.venera.settings.ImplicitDataStore
import com.lings.venera.settings.SettingsStore
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Host-side tolerance for venera sources written against upstream forks. */
class SourceCompatibilityTest {
    @Test
    fun stalledFirstFollowCheckReleasesCategoriesAndChecksTheNextComic() =
        withSources(
            mapOf(
                "pending.js" to
                    """
                    class Pending extends ComicSource {
                        name = "Pending";
                        key = "pending";
                        version = "1.0.0";
                        category = {title: "Browse", parts: [{type: "dynamic", loader: () => ["All"]}]};
                        categoryComics = {};
                        comic = {
                            loadInfo: async id => {
                                if (id === "first") {
                                    this.saveData("entered", true);
                                    await new Promise(() => {});
                                }
                                return new ComicDetails({title: "Loaded", cover: "cover"});
                            }
                        };
                    }
                    """.trimIndent(),
            ),
        ) { fixture ->
            val favorites = fixture.database.favorites
            fixture.settings.update { it.copy(followUpdatesFolder = "test") }
            favorites.add(FavoriteItem("test", "first", "pending", "First", "cover", createdAt = 1, displayOrder = 1))
            favorites.add(FavoriteItem("test", "next", "pending", "Next", "cover", createdAt = 2, displayOrder = 2))
            val follow =
                FollowUpdatesService(
                    favorites,
                    fixture.service,
                    fixture.settings,
                    ImplicitDataStore(FileSystem.SYSTEM, fixture.root).also { it.load() },
                    itemTimeout = 500.milliseconds,
                )
            val progress = mutableListOf<Int>()
            withTimeout(5.seconds) {
                val check = async { follow.checkNow { progress += it.current } }
                while (fixture.database.sources.getData("pending", "entered") == null) delay(10)
                val category = assertIs<AppResult.Success<CategoryDefinition>>(fixture.service.category("pending"))
                assertEquals("Browse", category.value.title)
                val report = assertIs<AppResult.Success<FollowUpdatesReport>>(check.await()).value
                assertEquals(1, report.failed)
                assertEquals(listOf(0, 1, 1, 2), progress)
                assertEquals("Loaded", favorites.allNow("test").single { it.comicId == "next" }.title)
            }
        }

    @Test
    fun thumbnailLoadReceivesComicIdAndAwaitsAsyncConfigAndResponse() =
        withSources(mapOf("compat.js" to COMPAT_SOURCE)) { fixture ->
            val service = fixture.service
            val config =
                assertIs<AppResult.Success<ImageLoadingConfig>>(
                    service.thumbnailLoadingConfig("compat", "cover-key", "comic-9"),
                ).value
            assertEquals("https://example.com/thumb/cover-key?comic=comic-9", config.url)
            val callbackId = assertNotNull(config.responseCallbackId)
            val processed =
                assertIs<AppResult.Success<ByteArray>>(
                    service.processImageResponse("compat", callbackId, byteArrayOf(1, 2, 3)),
                ).value
            assertContentEquals(byteArrayOf(42, 1, 2, 3), processed)

            val withoutComic =
                assertIs<AppResult.Success<ImageLoadingConfig>>(
                    service.thumbnailLoadingConfig("compat", "cover-key"),
                ).value
            assertEquals("https://example.com/thumb/cover-key?comic=null", withoutComic.url)
        }

    @Test
    fun failingAndSlowAsyncInitDoNotStopSourcesFromLoading() =
        withSources(
            mapOf(
                "a_rejects.js" to
                    initSource("rejects", "await Promise.resolve(); throw new Error('async init rejected');"),
                "b_throws.js" to initSource("throws", "throw new Error('sync init threw');", async = false),
                "c_slow.js" to
                    initSource(
                        "slow",
                        "await new Promise(resolve => setTimeout(resolve, 60000)); this.saveData('late', true);",
                    ),
                "d_works.js" to initSource("works", "await Promise.resolve(); this.saveData('ready', true);"),
            ),
            initTimeout = 500.milliseconds,
        ) { fixture ->
            withTimeout(30.seconds) { fixture.service.reload() }
            assertEquals(
                listOf("rejects", "slow", "throws", "works"),
                fixture.service.sources.value
                    .map(ComicSourceInfo::key)
                    .sorted(),
            )
            assertEquals("true", fixture.database.sources.getData("works", "ready"))
            assertNull(fixture.database.sources.getData("slow", "late"))
            assertTrue(
                AppLogger.entries.value.any { entry ->
                    entry.level == LogLevel.Warning && "Source slow initialization failed" in entry.message &&
                        "did not finish" in entry.message
                },
            )
            assertTrue(AppLogger.entries.value.any { "async init rejected" in it.message })
            // The engine stays usable once the slow init() has been abandoned.
            listOf("rejects", "throws", "slow", "works").forEach { key ->
                assertIs<AppResult.Success<*>>(fixture.service.search(key, "", emptyList(), 1, null), key)
            }
        }

    @Test
    fun installRejectsAnInitThatNeverFinishes() =
        withSources(emptyMap(), initTimeout = 300.milliseconds) { fixture ->
            val failure =
                assertIs<AppResult.Failure>(
                    withTimeout(30.seconds) {
                        fixture.service.installCode(
                            "slow.js",
                            initSource("slow", "await new Promise(resolve => setTimeout(resolve, 60000));"),
                        )
                    },
                )
            assertTrue(failure.message.contains("did not finish"), failure.message)
            assertTrue(
                fixture.service.sources.value
                    .isEmpty(),
            )
            assertIs<AppResult.Success<ComicSourceInfo>>(
                fixture.service.installCode("works.js", initSource("works", "this.saveData('ready', true);")),
            )
        }

    @Test
    fun missingSettingReturnsNullWithAWarning() =
        withSources(mapOf("compat.js" to COMPAT_SOURCE)) { fixture ->
            val value =
                assertIs<AppResult.Success<String>>(
                    fixture.service.evaluateJavaScript(
                        "JSON.stringify(['declared', 'noDefault', 'undeclaredCompatSetting']" +
                            ".map(key => ComicSource.sources.compat.loadSetting(key)))",
                    ),
                ).value
            assertEquals("[\"fallback\",null,null]", value)
            assertTrue(
                AppLogger.entries.value.any { entry ->
                    entry.level == LogLevel.Warning && "undeclaredCompatSetting" in entry.message
                },
            )
        }

    @Test
    fun compositeUpdateTimeIsKeptVerbatimAndStillDetectsSuffixChanges() =
        withSources(mapOf("compat.js" to COMPAT_SOURCE)) { fixture ->
            val details =
                assertIs<AppResult.Success<ComicDetails>>(fixture.service.loadDetails("compat", "comic-1")).value
            val marker = "2026-08-26T10:15:00+00:00|chapter-12|en"
            assertEquals(marker, details.updateTime)
            assertEquals(marker, details.findUpdateTime())
            assertEquals("2026-08-26", marker.normalizedComicUpdateDate())
            assertEquals("2026-08-26", marker.displayComicUpdateTime())

            val newerChapter = "2026-08-26T10:15:00+00:00|chapter-13|en"
            assertTrue(followUpdateDecision(null, null, newerChapter, marker.comicUpdateTimeMarker()).sourceChanged)
            assertFalse(followUpdateDecision(null, null, marker, marker.comicUpdateTimeMarker()).sourceChanged)
            // Plain dates keep their normalization and legacy stored values still compare equal.
            assertFalse(
                followUpdateDecision(null, null, "2026-01-02", "2026-1-2".comicUpdateTimeMarker()).sourceChanged,
            )
            assertNull("not a time|chapter-12|en".comicUpdateTimeMarker())
            assertNull(details.copy(updateTime = "not a time|chapter-12").findUpdateTime())
            assertEquals("2026-01-02", details.copy(updateTime = "2026-01-02T03:04:05Z").findUpdateTime())
        }

    @Test
    fun flatChaptersMixedWithGroupsAreWrappedInADefaultGroup() =
        withSources(mapOf("compat.js" to COMPAT_SOURCE)) { fixture ->
            val chapters =
                assertNotNull(
                    assertIs<AppResult.Success<ComicDetails>>(fixture.service.loadDetails("compat", "comic-1"))
                        .value.chapters,
                )
            assertTrue(chapters.isGrouped)
            assertEquals(listOf("", "Extra"), chapters.groups.map { it.title })
            assertEquals(listOf("c1", "c2", "c3"), chapters.all.map { it.id })
            assertEquals("Extra", chapters["c3"]?.group)
        }

    @Test
    fun loadEpRequiresAnObjectWithAnImagesArray() =
        withSources(mapOf("compat.js" to COMPAT_SOURCE)) { fixture ->
            assertEquals(
                listOf("https://example.com/1.jpg"),
                assertIs<AppResult.Success<List<String>>>(fixture.service.loadPages("compat", "c", "valid")).value,
            )
            mapOf(
                "missing" to "no 'images' field",
                "string-images" to "'images' must be an array, got string",
                "text" to "expected an object with an 'images' array, got string",
                "nothing" to "expected an object with an 'images' array, got null",
            ).forEach { (chapter, expected) ->
                val failure = assertIs<AppResult.Failure>(fixture.service.loadPages("compat", "c", chapter), chapter)
                assertTrue(
                    failure.message.contains("comic.loadEp") && failure.message.contains(expected),
                    failure.message,
                )
            }
        }

    @Test
    fun catalogFileNameDropsQueryAndFragmentAndIndentedClassesLoad() {
        assertEquals("compat.js", sourceScriptFileName("compat.js?token=abc#v2"))
        assertEquals("compat.js", sourceScriptFileName("https://example.com/dir/compat.js#v2"))
        assertEquals("", sourceScriptFileName("?only-query"))
        assertEquals(
            "https://example.com/dir/compat.js?token=abc",
            resolveSourceDownloadUrl(
                "https://example.com/dir/index.json",
                SourceIndexEntry(
                    name = "Compat",
                    key = "compat",
                    version = "1.0.0",
                    fileName = "compat.js?token=abc#v2",
                ),
            ),
        )
        withSources(emptyMap()) { fixture ->
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val query = AtomicReference<String?>()
            try {
                val baseUrl = "http://127.0.0.1:${server.address.port}"
                server.createContext("/index.json") { exchange ->
                    val body =
                        """[{"name":"Compat","key":"compat","version":"1.0.0","fileName":"compat.js?token=abc#v2"}]"""
                            .encodeToByteArray()
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                server.createContext("/compat.js") { exchange ->
                    query.set(exchange.requestURI.rawQuery)
                    val body = COMPAT_SOURCE.encodeToByteArray()
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                }
                server.start()
                val entry =
                    assertIs<AppResult.Success<List<SourceIndexEntry>>>(
                        fixture.service.loadIndex("$baseUrl/index.json"),
                    ).value
                        .single()
                val installed =
                    assertIs<AppResult.Success<ComicSourceInfo>>(fixture.service.install(entry, "$baseUrl/index.json"))
                        .value
                assertEquals("compat.js", installed.fileName)
                assertEquals("token=abc", query.get())
                assertTrue(FileSystem.SYSTEM.exists(fixture.root / "comic_source" / "compat.js"))

                val manual =
                    assertIs<AppResult.Success<ComicSourceInfo>>(
                        fixture.service.installCode("manual.js?cache=1", initSource("manual", "")),
                    ).value
                assertEquals("manual.js", manual.fileName)
            } finally {
                server.stop(0)
            }
        }
    }

    @Test
    fun isAppVersionAfterIsReplacedWithANumericComparison() =
        withSources(mapOf("compat.js" to COMPAT_SOURCE), appVersion = "2.0.0") { fixture ->
            val results =
                assertIs<AppResult.Success<String>>(
                    fixture.service.evaluateJavaScript(
                        "JSON.stringify(['1.3.0', '2.0.0', '1.10.9', '2.0.1', '10.0.0']" +
                            ".map(target => ComicSource.sources.compat.isAppVersionAfter(target)))",
                    ),
                ).value
            assertEquals("[true,true,true,false,false]", results)
        }

    private class Fixture(
        val root: Path,
        val database: AppDatabase,
        val service: ComicSourceService,
        val settings: SettingsStore,
    )

    private fun withSources(
        files: Map<String, String>,
        initTimeout: Duration = DEFAULT_SOURCE_INIT_TIMEOUT,
        appVersion: String = "1.14.3",
        block: suspend (Fixture) -> Unit,
    ) = runBlocking {
        val root = Files.createTempDirectory("venera-source-compat-test").toFile().toOkioPath()
        val platform = TestPlatformServices(root, versionName = appVersion)
        val fileSystem = FileSystem.SYSTEM
        fileSystem.createDirectories(root / "comic_source")
        files.forEach { (name, code) -> fileSystem.write(root / "comic_source" / name) { writeUtf8(code) } }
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
                sourceInitTimeout = initTimeout,
            )
        try {
            if (files.isNotEmpty()) service.reload()
            block(Fixture(root, database, service, settings))
        } finally {
            service.close()
            network.close()
            cookies.close()
            database.close()
            fileSystem.deleteRecursively(root)
        }
    }
}

private fun initSource(key: String, body: String, async: Boolean = true): String =
    """
    class Init_$key extends ComicSource {
        name = "Init $key";
        key = "$key";
        version = "1.0.0";
        search = {load: async () => ({comics: [], maxPage: 1})};
        ${if (async) "async " else ""}init() { $body }
    }
    """.trimIndent()

// The class line is deliberately indented: some published sources start with a banner and indentation.
private val COMPAT_SOURCE =
    $$"""
    /* banner comment */
      	class CompatSource extends ComicSource {
        name = "Compat"
        key = "compat"
        version = "1.0.0"

        settings = {
            declared: {title: "Declared", type: "input", default: "fallback"},
            noDefault: {title: "No default", type: "input"}
        }

        isAppVersionAfter(target) {
            const current = APP.version.split(".");
            const expected = target.split(".");
            for (let index = 0; index < 3; index++) {
                if (parseInt(current[index]) < parseInt(expected[index])) return false;
            }
            return true;
        }

        comic = {
            loadInfo: async (id) => new ComicDetails({
                title: `Details ${id}`,
                cover: "cover",
                chapters: new Map([
                    ["c1", "Chapter 1"],
                    ["c2", "Chapter 2"],
                    ["Extra", new Map([["c3", "Extra 1"]])]
                ]),
                updateTime: "2026-08-26T10:15:00+00:00|chapter-12|en"
            }),
            loadEp: async (comicId, epId) => {
                if (epId === "valid") return {images: ["https://example.com/1.jpg"]};
                if (epId === "missing") return {pages: []};
                if (epId === "string-images") return {images: "https://example.com/1.jpg"};
                if (epId === "text") return "https://example.com/1.jpg";
                return null;
            },
            onThumbnailLoad: async (key, comicId) => {
                await Promise.resolve();
                return {
                    url: `https://example.com/thumb/${key}?comic=${comicId}`,
                    onResponse: async (buffer) => {
                        await Promise.resolve();
                        const bytes = new Uint8Array(buffer);
                        const output = new Uint8Array(bytes.length + 1);
                        output[0] = 42;
                        output.set(bytes, 1);
                        return output.buffer;
                    }
                };
            }
        }
    }
    """.trimIndent()
