@file:Suppress("ktlint:standard:max-line-length")

package com.lings.venera.source

import app.cash.sqldelight.db.SqlDriver
import com.lings.venera.core.AppResult
import com.lings.venera.data.AppDatabase
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.SourceIndexEntry
import com.lings.venera.network.NetworkClient
import com.lings.venera.settings.SettingsStore
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class SourceMutationTest {
    @Test
    fun updateCommitsFileRuntimeMetadataAndDataThenSurvivesRestart() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.loadIndex()
                fixture.database.sources.putData(KEY, "account", "[\"saved-user\",\"saved-password\"]")
                fixture.database.sources.putData(KEY, "settings", "{\"choice\":\"saved\"}")
                fixture.service.setEnabled(KEY, false)
                fixture.body.set(
                    script("2.0.0", fixture.baseUrl, "this.saveData('probe', this.loadSetting('choice'));"),
                )
                val installed = assertIs<AppResult.Success<ComicSourceInfo>>(fixture.service.update(KEY)).value
                assertEquals("2.0.0", installed.version)
                assertFalse(installed.enabled)
                assertEquals("source.js", installed.fileName)
                assertEquals("no-cache", fixture.cacheControl.get())
                assertEquals("\"saved\"", fixture.database.sources.getData(KEY, "probe"))
                assertEquals("[\"saved-user\",\"saved-password\"]", fixture.database.sources.getData(KEY, "account"))
                assertEquals(
                    "2.0.0",
                    fixture.database.sources
                        .all()
                        .single()
                        .version,
                )
                assertEquals("2.0.0", fixture.runtimeVersion())
                assertEquals(fixture.body.get(), fixture.readFile())
                assertTrue(
                    fixture.service.availableUpdates.value
                        .isEmpty(),
                )
                fixture.restart()
                assertEquals(
                    "2.0.0",
                    fixture.service.sources.value
                        .single()
                        .version,
                )
                assertFalse(
                    fixture.service.sources.value
                        .single()
                        .enabled,
                )
                fixture.service.setEnabled(KEY, true)
                assertIs<AppResult.Success<*>>(fixture.service.search(KEY, "", emptyList(), 1, null))
                assertEquals("2.0.0", fixture.runtimeVersion())
                fixture.assertNoTemporaryFiles()
            }
        }

    @Test
    fun lazyStartupCanRollBackAnUnloadedSourceThenUpdateWithoutEagerReload() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.restart()
                fixture.body.set(
                    script(
                        "2.0.0",
                        fixture.baseUrl,
                        "this.saveData('probe', 'pending'); throw new Error('lazy init failure');",
                    ),
                )
                assertIs<AppResult.Failure>(fixture.service.update(KEY))
                assertEquals(fixture.original, fixture.readFile())
                assertEquals(
                    "1.0.0",
                    fixture.service.sources.value
                        .single()
                        .version,
                )
                assertEquals(null, fixture.database.sources.getData(KEY, "probe"))
                assertIs<AppResult.Success<*>>(fixture.service.search(KEY, "", emptyList(), 1, null))
                assertEquals("1.0.0", fixture.runtimeVersion())
                fixture.restart()
                fixture.body.set(script("2.0.0", fixture.baseUrl))
                assertIs<AppResult.Success<ComicSourceInfo>>(fixture.service.update(KEY))
                assertEquals("2.0.0", fixture.runtimeVersion())
                fixture.assertNoTemporaryFiles()
            }
        }

    @Test
    fun failedNewSourceInitDoesNotCreateAPhantomRegistryOrDatabaseEntry() =
        runBlocking {
            withMutationFixture { fixture ->
                val candidate =
                    script(
                        "1.0.0",
                        fixture.baseUrl,
                        "this.saveData('probe', true); throw new Error('new init failure');",
                    ).replace("key = \"$KEY\"", "key = \"new_source\"")
                assertIs<AppResult.Failure>(fixture.service.installCode("new.js", candidate))
                fixture.assertOriginal()
                assertEquals(
                    listOf(KEY),
                    fixture.database.sources
                        .all()
                        .map { it.key },
                )
                assertEquals(null, fixture.database.sources.getData("new_source", "probe"))
            }
        }

    @Test
    fun oldServerPayloadFailsWithoutClearingUpdateOrChangingAnyState() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.loadIndex()
                fixture.body.set(fixture.original)
                val error = assertIs<AppResult.Failure>(fixture.service.update(KEY))
                assertTrue(error.message.contains("1.0.0") && error.message.contains("2.0.0"), error.message)
                fixture.assertOriginal()
                assertEquals(
                    "2.0.0",
                    fixture.service.availableUpdates.value[KEY]
                        ?.version,
                )
            }
        }

    @Test
    fun failedDownloadsAndInvalidScriptsPreserveOldSourceAndExposeTheCause() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.loadIndex()
                val cases =
                    listOf(
                        Triple(503, "Unavailable", "HTTP 503"),
                        Triple(200, "", "empty"),
                        Triple(200, "<html>Not a source</html>", "Invalid source script"),
                        Triple(
                            200,
                            script("2.0.0", fixture.baseUrl).replace("key = \"$KEY\"", "key = \"wrong_key\""),
                            "expected key",
                        ),
                        Triple(200, script("2.0.0", fixture.baseUrl).replace("name =", "name = ;"), "SyntaxError"),
                        Triple(
                            200,
                            script(
                                "2.0.0",
                                fixture.baseUrl,
                                "this.saveData('probe', 'partial'); this.deleteData('account'); throw new Error('fixture init failed');",
                            ),
                            "fixture init failed",
                        ),
                    )
                fixture.database.sources.putData(KEY, "account", "\"keep-login\"")
                cases.forEach { (status, body, message) ->
                    fixture.status.set(status)
                    fixture.body.set(body)
                    val failure = assertIs<AppResult.Failure>(fixture.service.update(KEY))
                    assertTrue(failure.message.contains(message), failure.message)
                    fixture.assertOriginal()
                    assertEquals("\"keep-login\"", fixture.database.sources.getData(KEY, "account"))
                    assertEquals(null, fixture.database.sources.getData(KEY, "probe"))
                    assertEquals(
                        listOf(KEY),
                        fixture.database.sources
                            .all()
                            .map { it.key },
                    )
                    assertTrue(KEY in fixture.service.availableUpdates.value)
                }
            }
        }

    @Test
    fun rejectedCandidateDoesNotLeakDelayedWritesIntoLaterRuntimeCalls() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.body.set(
                    script(
                        "2.0.0",
                        fixture.baseUrl,
                        "setTimeout(() => this.saveData('late', 'uncommitted'), 50); throw new Error('delayed init failure');",
                    ),
                )
                assertIs<AppResult.Failure>(fixture.service.update(KEY))
                delay(150.milliseconds)
                fixture.assertOriginal()
                assertEquals(null, fixture.database.sources.getData(KEY, "late"))
            }
        }

    @Test
    fun keyedEditorSaveAllowsSameVersionButRejectsKeyChangesAndPreservesExistingFilename() =
        runBlocking {
            withMutationFixture { fixture ->
                val changedKey = fixture.original.replace("key = \"$KEY\"", "key = \"replacement\"")
                assertIs<AppResult.Failure>(fixture.service.saveSourceCode(KEY, changedKey))
                fixture.assertOriginal()
                val saved = script("1.0.0", fixture.baseUrl, "this.saveData('edited', true);")
                val result = assertIs<AppResult.Success<ComicSourceInfo>>(fixture.service.saveSourceCode(KEY, saved))
                assertEquals("source.js", result.value.fileName)
                assertEquals(saved, fixture.readFile())
                assertEquals("true", fixture.database.sources.getData(KEY, "edited"))
                assertEquals(
                    listOf(KEY),
                    fixture.service.sources.value
                        .map { it.key },
                )
            }
        }

    @Test
    fun legacyDataIsVisibleToInitAndIsClearedOnlyAfterSuccessfulCommit() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.writeLegacyData("{\"legacyToken\":\"keep-token\"}")
                val failed =
                    script(
                        "1.0.0",
                        fixture.baseUrl,
                        "this.saveData('observed', this.loadData('legacyToken')); throw new Error('legacy fixture failure');",
                    )
                assertIs<AppResult.Failure>(fixture.service.saveSourceCode(KEY, failed))
                assertEquals("{\"legacyToken\":\"keep-token\"}", fixture.readLegacyData())
                assertEquals(null, fixture.database.sources.getData(KEY, "legacyToken"))
                val saved = script("1.0.0", fixture.baseUrl, "this.saveData('observed', this.loadData('legacyToken'));")
                assertIs<AppResult.Success<ComicSourceInfo>>(fixture.service.saveSourceCode(KEY, saved))
                assertEquals("\"keep-token\"", fixture.database.sources.getData(KEY, "observed"))
                assertEquals("{}", fixture.readLegacyData())
            }
        }

    @Test
    fun importingAnotherKeyCannotOverwriteAnExistingSourcesFile() =
        runBlocking {
            withMutationFixture { fixture ->
                val other = fixture.original.replace("key = \"$KEY\"", "key = \"other_source\"")
                val failure = assertIs<AppResult.Failure>(fixture.service.installCode("source.js", other))
                assertTrue(failure.message.contains("belongs to another source"))
                fixture.assertOriginal()
            }
        }

    @Test
    fun sourceOwnedUpdateUrlWorksWithoutLoadedCatalogAndRejectsDowngrades() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.body.set(script("2.0.0", fixture.baseUrl))
                assertEquals(
                    "2.0.0",
                    assertIs<AppResult.Success<ComicSourceInfo>>(fixture.service.update(KEY)).value.version,
                )
                fixture.body.set(fixture.original)
                val failure = assertIs<AppResult.Failure>(fixture.service.update(KEY))
                assertTrue(failure.message.contains("not newer"))
                assertEquals(
                    "2.0.0",
                    fixture.service.sources.value
                        .single()
                        .version,
                )
                assertEquals("2.0.0", fixture.runtimeVersion())
            }
        }

    @Test
    fun failedFinalRenameRestoresOldFileRuntimeAndStagedData() =
        runBlocking {
            val failMove = AtomicBoolean(false)
            val fs =
                object : ForwardingFileSystem(FileSystem.SYSTEM) {
                    override fun atomicMove(source: Path, target: Path) {
                        if (source.name.endsWith(".tmp") &&
                            failMove.compareAndSet(true, false)
                        ) {
                            throw IOException("fixture rename failed")
                        }
                        super.atomicMove(source, target)
                    }
                }
            withMutationFixture(fs) { fixture ->
                fixture.body.set(script("2.0.0", fixture.baseUrl, "this.saveData('probe', 'pending');"))
                failMove.set(true)
                val failure = assertIs<AppResult.Failure>(fixture.service.update(KEY))
                assertTrue(failure.message.contains("fixture rename failed"))
                fixture.assertOriginal()
                assertEquals(null, fixture.database.sources.getData(KEY, "probe"))
                assertIs<AppResult.Success<ComicSourceInfo>>(fixture.service.update(KEY))
            }
        }

    @Test
    fun failedDatabaseCommitRollsBackFilesAndRuntime() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.driver.execute(
                    null,
                    "CREATE TRIGGER reject_source_update BEFORE UPDATE ON comic_source BEGIN SELECT RAISE(ABORT, 'fixture metadata failure'); END",
                    0,
                )
                fixture.body.set(script("2.0.0", fixture.baseUrl))
                val failure = assertIs<AppResult.Failure>(fixture.service.update(KEY))
                assertTrue(failure.message.contains("fixture metadata failure"), failure.message)
                fixture.assertOriginal()
                fixture.driver.execute(null, "DROP TRIGGER reject_source_update", 0)
                assertIs<AppResult.Success<ComicSourceInfo>>(fixture.service.update(KEY))
            }
        }

    @Test
    fun cancellingDownloadRejectsReentryAndLeavesSourceUsableForRetry() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.holdDownload.set(true)
                val pending = async { fixture.service.update(KEY) }
                assertTrue(withContext(Dispatchers.IO) { fixture.downloadEntered.await(10, TimeUnit.SECONDS) })
                val repeated = assertIs<AppResult.Failure>(fixture.service.update(KEY))
                assertTrue(repeated.message.contains("in progress"))
                assertIs<AppResult.Failure>(fixture.service.remove(KEY))
                withTimeout(15.seconds) { pending.cancelAndJoin() }
                fixture.downloadRelease.countDown()
                fixture.assertOriginal()
                fixture.holdDownload.set(false)
                assertIs<AppResult.Success<ComicSourceInfo>>(fixture.service.update(KEY))
            }
        }

    @Test
    fun settingWriteCannotRaceAProvisionalSourceInitialization() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.body.set(
                    script(
                        "2.0.0",
                        fixture.baseUrl,
                        "this.saveData('settings', {choice: 'from-init'}); await Network.get('${fixture.baseUrl}/blocked-init', {});",
                    ),
                )
                val pending = async { fixture.service.update(KEY) }
                assertTrue(withContext(Dispatchers.IO) { fixture.initEntered.await(10, TimeUnit.SECONDS) })
                val setting =
                    assertIs<AppResult.Failure>(
                        fixture.service.updateSourceSetting(KEY, "choice", JsonPrimitive("from-user")),
                    )
                assertTrue(setting.message.contains("in progress"))
                fixture.initRelease.countDown()
                assertIs<AppResult.Success<ComicSourceInfo>>(pending.await())
                assertTrue(
                    fixture.database.sources
                        .getData(KEY, "settings")
                        .orEmpty()
                        .contains("from-init"),
                )
            }
        }

    @Test
    fun downloadCannotOverwriteANewerSourceReloadedWhileItWasInFlight() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.holdDownload.set(true)
                val pending = async { fixture.service.update(KEY) }
                assertTrue(withContext(Dispatchers.IO) { fixture.downloadEntered.await(10, TimeUnit.SECONDS) })
                fixture.writeFile(script("3.0.0", fixture.baseUrl))
                fixture.service.reload()
                fixture.downloadRelease.countDown()
                val failure = assertIs<AppResult.Failure>(pending.await())
                assertTrue(failure.message.contains("3.0.0"), failure.message)
                assertEquals(
                    "3.0.0",
                    fixture.service.sources.value
                        .single()
                        .version,
                )
                assertEquals("3.0.0", fixture.runtimeVersion())
            }
        }

    @Test
    fun cancellingCandidateInitRestoresTheExactLiveObjectAndDoesNotPersistWrites() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.body.set(
                    script(
                        "2.0.0",
                        fixture.baseUrl,
                        "this.saveData('probe', 'pending'); await Network.get('${fixture.baseUrl}/blocked-init', {});",
                    ),
                )
                val pending = async { fixture.service.update(KEY) }
                assertTrue(withContext(Dispatchers.IO) { fixture.initEntered.await(10, TimeUnit.SECONDS) })
                withTimeout(15.seconds) { pending.cancelAndJoin() }
                fixture.initRelease.countDown()
                fixture.assertOriginal()
                assertEquals(null, fixture.database.sources.getData(KEY, "probe"))
                fixture.body.set(script("2.0.0", fixture.baseUrl))
                assertIs<AppResult.Success<ComicSourceInfo>>(fixture.service.update(KEY))
            }
        }

    @Test
    fun cancelledCandidateFinallyWritesStayProvisionalUntilRollbackFinishes() =
        runBlocking {
            withMutationFixture { fixture ->
                fixture.body.set(
                    script(
                        "2.0.0",
                        fixture.baseUrl,
                        """
                        try {
                          await Network.get('${fixture.baseUrl}/blocked-init', {});
                        } finally {
                          this.saveData('cancelledFinally', 'uncommitted');
                        }
                        """.trimIndent(),
                    ),
                )
                val pending = async { fixture.service.update(KEY) }
                assertTrue(withContext(Dispatchers.IO) { fixture.initEntered.await(10, TimeUnit.SECONDS) })
                withTimeout(15.seconds) { pending.cancelAndJoin() }
                fixture.initRelease.countDown()
                fixture.assertOriginal()
                assertEquals(null, fixture.database.sources.getData(KEY, "cancelledFinally"))
                fixture.body.set(script("2.0.0", fixture.baseUrl))
                assertIs<AppResult.Success<ComicSourceInfo>>(fixture.service.update(KEY))
            }
        }
}

private const val KEY = "mutation_source"

private fun script(version: String, url: String, init: String = ""): String =
    """
    class MutationSource extends ComicSource {
        name = "Mutation Source";
        key = "$KEY";
        version = "$version";
        url = "$url/source.js";
        settings = {choice: {type: "input", default: "default"}};
        search = {load: async () => ({comics: [], maxPage: 1})};
        async init() { this.session = "cold"; $init }
    }
    """.trimIndent()

private suspend fun withMutationFixture(fileSystem: FileSystem = FileSystem.SYSTEM, block: suspend (MutationFixture) -> Unit) {
    val fixture = MutationFixture(fileSystem)
    try {
        fixture.start()
        block(fixture)
    } finally {
        fixture.close()
    }
}

private class MutationFixture(
    private val fileSystem: FileSystem,
) : AutoCloseable {
    private val root = Files.createTempDirectory("venera-source-mutation-").toFile().toOkioPath()
    private val platform = TestPlatformServices(root)
    val driver: SqlDriver = platform.createDatabaseDriver()
    val database = AppDatabase(driver)
    private val settings = SettingsStore(fileSystem, root)
    private val cookies = DatabaseCookieStorage(database.database)
    private lateinit var network: NetworkClient
    lateinit var service: ComicSourceService
        private set
    private val executor = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val baseUrl = "http://127.0.0.1:${server.address.port}"
    val original = script("1.0.0", baseUrl)
    val body = AtomicReference(script("2.0.0", baseUrl))
    val status = AtomicReference(200)
    val cacheControl = AtomicReference<String?>()
    val holdDownload = AtomicBoolean(false)
    val downloadEntered = CountDownLatch(1)
    val downloadRelease = CountDownLatch(1)
    val initEntered = CountDownLatch(1)
    val initRelease = CountDownLatch(1)
    private val path = root / "comic_source" / "source.js"

    suspend fun start() {
        settings.load()
        network = NetworkClient(cookies, settings.settings.value)
        fileSystem.createDirectories(path.parent!!)
        fileSystem.write(path) { writeUtf8(original) }
        server.executor = executor
        server.createContext("/source.js") { exchange ->
            cacheControl.set(exchange.requestHeaders.getFirst("Cache-Control"))
            if (holdDownload.get()) {
                downloadEntered.countDown()
                downloadRelease.await(20, TimeUnit.SECONDS)
            }
            val bytes = body.get().encodeToByteArray()
            exchange.sendResponseHeaders(status.get(), if (bytes.isEmpty()) -1 else bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/index.json") { exchange ->
            val bytes =
                """[{"name":"Mutation Source","key":"$KEY","version":"2.0.0","fileName":"remote-renamed.js","url":"$baseUrl/source.js"}]"""
                    .encodeToByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/blocked-init") { exchange ->
            initEntered.countDown()
            initRelease.await(20, TimeUnit.SECONDS)
            val bytes = "{}".encodeToByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        service = newService()
        service.initialize()
        assertIs<AppResult.Success<String>>(
            service.evaluateJavaScript("ComicSource.sources.$KEY.session = 'warm'; 'ready'"),
        )
    }

    private fun newService() = createComicSourceService(platform, fileSystem, network, database.sources, settings)

    suspend fun restart() {
        service.close()
        service = newService()
        service.initialize()
    }

    suspend fun loadIndex() {
        assertIs<AppResult.Success<List<SourceIndexEntry>>>(service.loadIndex("$baseUrl/index.json"))
        assertTrue(KEY in service.availableUpdates.value)
    }

    fun writeLegacyData(value: String) {
        fileSystem.write(root / "comic_source" / "$KEY.data") { writeUtf8(value) }
    }

    fun readLegacyData(): String = fileSystem.read(root / "comic_source" / "$KEY.data") { readUtf8() }

    fun writeFile(value: String) {
        fileSystem.write(path) { writeUtf8(value) }
    }

    fun readFile(): String = fileSystem.read(path) { readUtf8() }

    suspend fun runtimeVersion(): String =
        assertIs<AppResult.Success<String>>(
            service.evaluateJavaScript("ComicSource.sources.$KEY.version"),
        ).value

    suspend fun assertOriginal() {
        assertEquals(original, readFile())
        assertEquals(
            "1.0.0",
            service.sources.value
                .single()
                .version,
        )
        assertEquals(
            "1.0.0",
            database.sources
                .all()
                .single()
                .version,
        )
        assertEquals("1.0.0", runtimeVersion())
        assertEquals(
            "warm",
            assertIs<AppResult.Success<String>>(service.evaluateJavaScript("ComicSource.sources.$KEY.session")).value,
        )
        assertNotNull(database.sources.getData(KEY, SOURCE_INFO_CACHE_KEY))
        assertNoTemporaryFiles()
    }

    fun assertNoTemporaryFiles() {
        assertEquals(listOf("source.js"), fileSystem.list(path.parent!!).map { it.name })
    }

    override fun close() {
        downloadRelease.countDown()
        initRelease.countDown()
        server.stop(0)
        executor.shutdownNow()
        if (::service.isInitialized) service.close()
        if (::network.isInitialized) network.close()
        cookies.close()
        database.close()
        fileSystem.deleteRecursively(root)
    }
}
