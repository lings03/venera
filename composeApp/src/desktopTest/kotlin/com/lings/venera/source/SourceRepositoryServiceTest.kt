@file:Suppress("ktlint:standard:max-line-length")

package com.lings.venera.source

import com.lings.venera.core.AppResult
import com.lings.venera.data.AppDatabase
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.network.NetworkClient
import com.lings.venera.settings.SettingsStore
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class SourceRepositoryServiceTest {
    @Test
    fun catalogsPreserveSameKeyChoicesAndExplicitBindingPinsOneExactScript() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                val catalogs = f.service.refreshRepositories()
                assertEquals(listOf(2, 1), catalogs.map { it.entries.size })
                assertEquals(
                    3,
                    catalogs
                        .flatMap { it.entries }
                        .map { it.id }
                        .distinct()
                        .size,
                )
                assertEquals(SourceBindingState.Unbound, f.service.sourceBindings.value[KEY])
                assertTrue(
                    f.service.availableUpdates.value
                        .isEmpty(),
                )
                f.bind("a", "/a/two.js")
                assertEquals(
                    "3",
                    f.service.availableUpdates.value[KEY]
                        ?.version,
                )
                assertIs<AppResult.Success<ComicSourceInfo>>(f.service.update(KEY))
                assertEquals(0, f.hits("/a/one.js"))
                assertEquals(1, f.hits("/a/two.js"))
                assertEquals(0, f.hits("/b/one.js"))
                assertEquals(0, f.hits("/legacy.js"))
                assertEquals(
                    "3",
                    f.service.sources.value
                        .single()
                        .version,
                )
                assertEquals(f.url("/a/two.js"), f.binding().scriptUrl)
            }
        }

    @Test
    fun repositoryOutageDoesNotSwitchMaintainerAndOtherCatalogStillLoads() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.service.refreshRepositories()
                f.bind("a", "/a/one.js")
                f.status["/a/index.json"] = 503
                val catalogs = f.service.refreshRepositories()
                assertNotNull(catalogs.first { it.repository.id == "a" }.error)
                assertEquals(1, catalogs.first { it.repository.id == "b" }.entries.size)
                assertTrue(
                    f.service.availableUpdates.value
                        .isEmpty(),
                )
                assertIs<AppResult.Failure>(f.service.update(KEY))
                assertEquals("a", f.binding().repositoryId)
                assertEquals(0, f.hits("/b/one.js"))
                assertEquals(0, f.hits("/legacy.js"))
            }
        }

    @Test
    fun deletingOriginKeepsTombstoneAndRequiresExplicitRebinding() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.service.refreshRepositories()
                f.bind("a", "/a/one.js")
                assertIs<AppResult.Success<Unit>>(f.service.removeRepository("a"))
                assertIs<AppResult.Failure>(f.service.update(KEY))
                assertEquals("a", f.binding().repositoryId)
                assertEquals(0, f.hits("/legacy.js"))
                f.bind("b", "/b/one.js")
                assertEquals(
                    "1",
                    f.service.sources.value
                        .single()
                        .version,
                )
                assertIs<AppResult.Success<ComicSourceInfo>>(f.service.update(KEY))
                assertEquals("b", f.binding().repositoryId)
                assertEquals(1, f.hits("/b/one.js"))
            }
        }

    @Test
    fun readdingTheSameUrlDoesNotReviveDeletedRepositoryPins() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.service.refreshRepositories()
                f.bind("a", "/a/one.js")
                val original = f.binding()
                assertIs<AppResult.Success<Unit>>(f.service.removeRepository("a"))
                val added =
                    assertIs<AppResult.Success<SourceRepository>>(
                        f.service.saveRepository(name = "A again", url = f.url("/a/index.json")),
                    ).value
                assertTrue(added.id != original.repositoryId)
                f.service.refreshRepositories()
                assertIs<AppResult.Failure>(f.service.update(KEY))
                assertEquals(original, f.binding())
                f.bind(added.id, "/a/one.js")
                assertIs<AppResult.Success<ComicSourceInfo>>(f.service.update(KEY))
                assertEquals(added.id, f.binding().repositoryId)
            }
        }

    @Test
    fun disabledRepositoryAndEditedIndexUrlKeepOriginalPin() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.service.refreshRepositories()
                f.bind("a", "/a/one.js")
                assertIs<AppResult.Success<Unit>>(f.service.setRepositoryEnabled("a", false))
                assertIs<AppResult.Failure>(f.service.update(KEY))
                assertIs<AppResult.Success<Unit>>(f.service.setRepositoryEnabled("a", true))
                assertIs<AppResult.Success<SourceRepository>>(
                    f.service.saveRepository("a", "New A", f.url("/new/index.json")),
                )
                assertIs<AppResult.Failure>(f.service.update(KEY))
                assertEquals(f.url("/a/index.json"), f.binding().indexUrl)
                assertEquals(0, f.hits("/legacy.js"))
                assertEquals(0, f.hits("/b/one.js"))
            }
        }

    @Test
    fun movedScriptCannotBeSubstitutedByMatchingKeyOrFileBasename() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.service.refreshRepositories()
                f.bind("a", "/a/one.js")
                f.bodies["/a/index.json"] = f.index("/other/one.js", "8")
                assertIs<AppResult.Failure>(f.service.update(KEY))
                assertEquals(f.url("/a/one.js"), f.binding().scriptUrl)
                assertEquals(0, f.hits("/other/one.js"))
                assertEquals(0, f.hits("/legacy.js"))
            }
        }

    @Test
    fun malformedRestoredBindingFailsClosedInsteadOfUsingLegacyUrl() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.database.sources.putData(KEY, SOURCE_BINDING_KEY, "{broken")
                f.service.reload()
                assertEquals(SourceBindingState.Invalid, f.service.sourceBindings.value[KEY])
                assertIs<AppResult.Failure>(f.service.update(KEY))
                assertEquals(0, f.hits("/legacy.js"))
                f.service.refreshRepositories()
                f.bind("b", "/b/one.js")
                assertEquals("b", f.binding().repositoryId)
            }
        }

    @Test
    fun newCatalogInstallCommitsPinAndRestartPreservesIt() =
        runBlocking {
            withRepositoryFixture { f ->
                f.service.refreshRepositories()
                val candidate = f.candidate("a", "/a/one.js")
                assertIs<AppResult.Success<ComicSourceInfo>>(
                    f.service.install(candidate.entry, candidate.repository.url),
                )
                val binding = f.binding()
                f.restart()
                assertEquals(SourceBindingState.Bound(binding), f.service.sourceBindings.value[KEY])
                assertEquals(
                    "2",
                    f.service.sources.value
                        .single()
                        .version,
                )
                assertIs<AppResult.Failure>(
                    f.service.install(f.candidateAfterRefresh("b", "/b/one.js").entry, f.url("/b/index.json")),
                )
                assertEquals(binding, f.binding())
            }
        }

    @Test
    fun failedNewInstallDoesNotLeavePhantomSourceOrBinding() =
        runBlocking {
            withRepositoryFixture { f ->
                f.service.refreshRepositories()
                f.bodies["/a/one.js"] = f.script("2", "throw new Error('init failed');")
                val candidate = f.candidate("a", "/a/one.js")
                assertIs<AppResult.Failure>(f.service.install(candidate.entry, candidate.repository.url))
                assertTrue(
                    f.service.sources.value
                        .isEmpty(),
                )
                assertTrue(
                    f.database.sources
                        .all()
                        .isEmpty(),
                )
                assertNull(f.database.sources.getData(KEY, SOURCE_BINDING_KEY))
                assertTrue(FileSystem.SYSTEM.list(f.root / "comic_source").isEmpty())
            }
        }

    @Test
    fun databaseFailureRollsBackNewScriptAndAtomicBinding() =
        runBlocking {
            withRepositoryFixture { f ->
                f.service.refreshRepositories()
                f.driver.execute(
                    null,
                    "CREATE TRIGGER reject_binding BEFORE INSERT ON source_data WHEN NEW.data_key = '$SOURCE_BINDING_KEY' BEGIN SELECT RAISE(ABORT, 'binding rejected'); END",
                    0,
                )
                val candidate = f.candidate("a", "/a/one.js")
                val failure = assertIs<AppResult.Failure>(f.service.install(candidate.entry, candidate.repository.url))
                assertTrue(failure.message.contains("binding rejected"), failure.message)
                assertTrue(
                    f.database.sources
                        .all()
                        .isEmpty(),
                )
                assertNull(f.database.sources.getData(KEY, SOURCE_BINDING_KEY))
                assertTrue(FileSystem.SYSTEM.list(f.root / "comic_source").isEmpty())
                f.driver.execute(null, "DROP TRIGGER reject_binding", 0)
                assertIs<AppResult.Success<ComicSourceInfo>>(
                    f.service.install(candidate.entry, candidate.repository.url),
                )
            }
        }

    @Test
    fun failedUpdateRetainsPinFileAndOriginalRuntimeObject() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.service.refreshRepositories()
                f.bind("a", "/a/one.js")
                val binding = f.binding()
                f.service.evaluateJavaScript("ComicSource.sources.$KEY.warm = 'session'")
                f.bodies["/a/one.js"] = f.script("2", "this.saveData('temporary', 1); throw new Error('failed init');")
                assertIs<AppResult.Failure>(f.service.update(KEY))
                assertEquals(binding, f.binding())
                assertEquals(
                    "1",
                    f.service.sources.value
                        .single()
                        .version,
                )
                assertEquals(
                    "session",
                    assertIs<AppResult.Success<String>>(
                        f.service.evaluateJavaScript("ComicSource.sources.$KEY.warm"),
                    ).value,
                )
                assertNull(f.database.sources.getData(KEY, "temporary"))
                assertTrue(f.readInstalled().contains("version = \"1\""))
            }
        }

    @Test
    fun scriptsCannotReadWriteDeleteOrBatchOverwriteInternalMetadata() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.service.refreshRepositories()
                f.bind("a", "/a/one.js")
                val binding = f.binding()
                listOf(
                    "loadData('$SOURCE_BINDING_KEY')",
                    "saveData('$SOURCE_BINDING_KEY', {})",
                    "deleteData('$SOURCE_BINDING_KEY')",
                ).forEach { call ->
                    assertIs<AppResult.Failure>(f.service.evaluateJavaScript("ComicSource.sources.$KEY.$call"), call)
                    assertEquals(binding, f.binding())
                }
                listOf("clear_data", "replace_data", "save_all_data", "delete_all_data").forEach { method ->
                    f.service.evaluateJavaScript("sendMessage({method:'$method',key:'$KEY',data:{}})")
                    assertEquals(binding, f.binding())
                }
                f.bodies["/a/one.js"] = f.script("2", "this.saveData('$SOURCE_BINDING_KEY', {});")
                assertIs<AppResult.Failure>(f.service.update(KEY))
                assertEquals(binding, f.binding())
            }
        }

    @Test
    fun legacyDataImportCannotForgeBindingDuringReloadOrInstall() =
        runBlocking {
            withRepositoryFixture { f ->
                val fake = SourceBinding("b", f.url("/b/index.json"), f.url("/b/one.js")).encoded()
                val legacy = "{\"$SOURCE_BINDING_KEY\":$fake,\"ordinary\":\"kept\"}"
                FileSystem.SYSTEM.write(f.root / "comic_source" / "$KEY.data") { writeUtf8(legacy) }
                f.installLegacy()
                assertEquals(SourceBindingState.Unbound, f.service.sourceBindings.value[KEY])
                assertEquals("\"kept\"", f.database.sources.getData(KEY, "ordinary"))
                FileSystem.SYSTEM.write(f.root / "comic_source" / "$KEY.data") { writeUtf8(legacy) }
                f.service.reload()
                assertEquals(SourceBindingState.Unbound, f.service.sourceBindings.value[KEY])
                assertNull(f.database.sources.getData(KEY, SOURCE_BINDING_KEY))
            }
        }

    @Test
    fun staleCatalogCompletionCannotRestoreRemovedRepositoryCandidates() =
        runBlocking {
            withRepositoryFixture { f ->
                val gate = f.block("/a/index.json")
                val loading = async { f.service.loadIndex(f.url("/a/index.json")) }
                gate.awaitEntered()
                assertIs<AppResult.Success<Unit>>(f.service.removeRepository("a"))
                gate.release.countDown()
                assertIs<AppResult.Failure>(loading.await())
                assertFalse(
                    f.service.repositoryCatalogs.value
                        .any { it.repository.id == "a" },
                )
                assertTrue(
                    f.service.availableUpdates.value
                        .isEmpty(),
                )
            }
        }

    @Test
    fun newerRefreshWinsOverSlowOlderResponse() =
        runBlocking {
            withRepositoryFixture { f ->
                val gate = f.block("/a/index.json", once = true)
                val old = async { f.service.loadIndex(f.url("/a/index.json")) }
                gate.awaitEntered()
                f.bodies["/a/index.json"] = f.index("/a/two.js", "6")
                assertIs<AppResult.Success<*>>(f.service.loadIndex(f.url("/a/index.json")))
                gate.release.countDown()
                assertIs<AppResult.Failure>(old.await())
                assertEquals(
                    "6",
                    f.service.repositoryCatalogs.value
                        .first { it.repository.id == "a" }
                        .entries
                        .single()
                        .entry.version,
                )
            }
        }

    @Test
    fun staleCandidateCannotBeBoundAfterRefreshChangedEntry() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.service.refreshRepositories()
                val selected = f.candidate("a", "/a/one.js")
                f.bodies["/a/index.json"] = f.index("/a/two.js", "7")
                f.service.refreshRepositories()
                assertIs<AppResult.Failure>(f.service.bindSource(KEY, selected))
                assertEquals(SourceBindingState.Unbound, f.service.sourceBindings.value[KEY])
            }
        }

    @Test
    fun cancellationRetainsOriginalBindingAndRejectsConcurrentRebind() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.service.refreshRepositories()
                f.bind("a", "/a/one.js")
                val original = f.binding()
                val candidateB = f.candidate("b", "/b/one.js")
                val gate = f.block("/a/one.js")
                val pending = async { f.service.update(KEY) }
                gate.awaitEntered()
                assertIs<AppResult.Failure>(f.service.bindSource(KEY, candidateB))
                withTimeout(15.seconds) { pending.cancelAndJoin() }
                gate.release.countDown()
                assertEquals(original, f.binding())
                assertEquals(
                    "1",
                    f.service.sources.value
                        .single()
                        .version,
                )
                f.restart()
                assertEquals(original, f.binding())
            }
        }

    @Test
    fun externalSettingsChangeDuringDownloadInvalidatesCommit() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.service.refreshRepositories()
                f.bind("a", "/a/one.js")
                val binding = f.binding()
                val gate = f.block("/a/one.js")
                val pending = async { f.service.update(KEY) }
                gate.awaitEntered()
                f.settings.update {
                    it.copy(
                        comicSourceRepositories =
                            it.comicSourceRepositories.filterNot { repository ->
                                repository.id ==
                                    "a"
                            },
                    )
                }
                gate.release.countDown()
                assertIs<AppResult.Failure>(pending.await())
                assertEquals(binding, f.binding())
                assertEquals(
                    "1",
                    f.service.sources.value
                        .single()
                        .version,
                )
            }
        }

    @Test
    fun repositoryManagementRejectsCanonicalDuplicatesAndCredentialUrls() =
        runBlocking {
            withRepositoryFixture { f ->
                assertIs<AppResult.Failure>(
                    f.service.saveRepository(name = "Duplicate", url = f.url("/a/dir/../index.json")),
                )
                assertIs<AppResult.Failure>(
                    f.service.saveRepository(name = "Secret", url = "https://user:password@example.com/index.json"),
                )
                assertEquals(2, f.settings.settings.value.comicSourceRepositories.size)
            }
        }

    @Test
    fun damagedRepositorySettingsAreRejectedWithoutSilentCleanupOrNewRepositories() =
        runBlocking {
            withRepositoryFixture { f ->
                val original = f.settings.settings.value.comicSourceRepositories
                for (damaged in listOf(
                    original + original.first().copy(id = "duplicate-url"),
                    original.map { it.copy(id = "duplicate-id") },
                    original.map { if (it.id == "a") it.copy(id = "") else it },
                )) {
                    f.settings.update { it.copy(comicSourceRepositories = original) }
                    f.service.refreshRepositories()
                    val candidate = f.candidate("a", "/a/one.js")
                    f.settings.update { it.copy(comicSourceRepositories = damaged) }
                    assertIs<AppResult.Failure>(f.service.loadIndex(f.url("/a/index.json")))
                    assertIs<AppResult.Failure>(f.service.install(candidate.entry, candidate.repository.url))
                    assertEquals(damaged, f.settings.settings.value.comicSourceRepositories)
                    assertTrue(
                        f.service.sources.value
                            .isEmpty(),
                    )
                }
            }
        }

    @Test
    fun ambiguousRepositoryIdentityCannotDeleteMultipleRowsButUniqueBlankCanBeRemovedExplicitly() =
        runBlocking {
            withRepositoryFixture { f ->
                val original = f.settings.settings.value.comicSourceRepositories
                val ambiguous = original.map { it.copy(id = "duplicate") }
                f.settings.update { it.copy(comicSourceRepositories = ambiguous) }
                assertIs<AppResult.Failure>(f.service.removeRepository("duplicate"))
                assertIs<AppResult.Failure>(f.service.setRepositoryEnabled("duplicate", false))
                assertIs<AppResult.Failure>(f.service.saveRepository("duplicate", "Changed", f.url("/new/index.json")))
                assertEquals(ambiguous, f.settings.settings.value.comicSourceRepositories)
                val blank = original.map { if (it.id == "a") it.copy(id = "") else it }
                f.settings.update { it.copy(comicSourceRepositories = blank) }
                assertIs<AppResult.Failure>(f.service.setRepositoryEnabled("", false))
                assertIs<AppResult.Failure>(f.service.saveRepository("", "Changed", f.url("/new/index.json")))
                assertEquals(blank, f.settings.settings.value.comicSourceRepositories)
                assertIs<AppResult.Success<Unit>>(f.service.removeRepository(""))
                assertEquals(listOf(original.last()), f.settings.settings.value.comicSourceRepositories)
            }
        }

    @Test
    fun unboundSourceUsesOnlyItsOwnExistingScriptUrlAndNeverAdoptsMatchingKey() =
        runBlocking {
            withRepositoryFixture { f ->
                f.installLegacy()
                f.service.refreshRepositories()
                assertIs<AppResult.Success<ComicSourceInfo>>(f.service.update(KEY))
                assertEquals(1, f.hits("/legacy.js"))
                assertEquals(0, f.hits("/a/one.js"))
                assertEquals(0, f.hits("/b/one.js"))
                assertEquals(SourceBindingState.Unbound, f.service.sourceBindings.value[KEY])
            }
        }
}

private const val KEY = "repo_source"

private suspend fun withRepositoryFixture(block: suspend (RepositoryFixture) -> Unit) {
    val fixture = RepositoryFixture()
    try {
        fixture.start()
        block(fixture)
    } finally {
        fixture.close()
    }
}

private class RepositoryFixture : AutoCloseable {
    val root = Files.createTempDirectory("venera-source-repositories").toFile().toOkioPath()
    private val platform = TestPlatformServices(root)
    val driver = platform.createDatabaseDriver()
    val database = AppDatabase(driver)
    val settings = SettingsStore(FileSystem.SYSTEM, root)
    private val cookies = DatabaseCookieStorage(database.database)
    private lateinit var network: NetworkClient
    lateinit var service: ComicSourceService
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val executor = Executors.newCachedThreadPool()
    val bodies = ConcurrentHashMap<String, String>()
    val status = ConcurrentHashMap<String, Int>()
    private val requests = ConcurrentHashMap<String, AtomicInteger>()
    private val gates = ConcurrentHashMap<String, RepositoryGate>()

    fun url(path: String): String = "http://127.0.0.1:${server.address.port}$path"

    fun hits(path: String): Int = requests[path]?.get() ?: 0

    fun script(version: String, init: String = ""): String =
        """
        class RepositorySource extends ComicSource {
            name = "Repository Source";
            key = "$KEY";
            version = "$version";
            url = "${url("/legacy.js")}";
            async init() { $init }
        }
        """.trimIndent()

    fun index(path: String, version: String): String = """[{"name":"Repository Source","key":"$KEY","version":"$version","url":"${url(
        path,
    )}"}]"""

    suspend fun start() {
        settings.load()
        settings.update {
            it.copy(
                comicSourceRepositories =
                    listOf(
                        SourceRepository("a", "Maintainer A", url("/a/index.json")),
                        SourceRepository("b", "Maintainer B", url("/b/index.json")),
                    ),
                comicSourceRepositoriesMigrated = true,
            )
        }
        bodies["/a/index.json"] = index("/a/one.js", "2").dropLast(1) + "," + index("/a/two.js", "3").drop(1)
        bodies["/b/index.json"] = index("/b/one.js", "9")
        bodies["/a/one.js"] = script("2")
        bodies["/a/two.js"] = script("3")
        bodies["/b/one.js"] = script("9")
        bodies["/legacy.js"] = script("4")
        server.executor = executor
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            requests.computeIfAbsent(path) { AtomicInteger() }.incrementAndGet()
            val body = bodies[path] ?: "Not found"
            val responseStatus = status[path] ?: if (bodies.containsKey(path)) 200 else 404
            gates[path]?.let { gate ->
                if (!gate.once || gate.calls.getAndIncrement() == 0) {
                    gate.entered.countDown()
                    gate.release.await(20, TimeUnit.SECONDS)
                }
            }
            val bytes = body.encodeToByteArray()
            exchange.sendResponseHeaders(responseStatus, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        network = NetworkClient(cookies, settings.settings.value)
        service = createComicSourceService(platform, FileSystem.SYSTEM, network, database.sources, settings)
        service.initialize()
    }

    suspend fun installLegacy() {
        assertIs<AppResult.Success<ComicSourceInfo>>(service.installCode("local.js", script("1")))
    }

    fun candidate(repository: String, path: String): SourceCatalogEntry =
        service.repositoryCatalogs.value
            .first {
                it.repository.id ==
                    repository
            }.entries
            .first { it.scriptUrl == url(path) }

    suspend fun candidateAfterRefresh(repository: String, path: String): SourceCatalogEntry {
        service.refreshRepositories()
        return candidate(repository, path)
    }

    suspend fun bind(repository: String, path: String) {
        assertIs<AppResult.Success<Unit>>(service.bindSource(KEY, candidate(repository, path)))
    }

    fun binding(): SourceBinding =
        assertIs<SourceBindingState.Bound>(
            parseSourceBinding(database.sources.getData(KEY, SOURCE_BINDING_KEY)),
        ).binding

    fun readInstalled(): String =
        FileSystem.SYSTEM.read(
            root / "comic_source" /
                service.sources.value
                    .single()
                    .fileName,
        ) {
            readUtf8()
        }

    fun block(path: String, once: Boolean = false): RepositoryGate = RepositoryGate(once).also { gates[path] = it }

    suspend fun restart() {
        service.close()
        service = createComicSourceService(platform, FileSystem.SYSTEM, network, database.sources, settings)
        service.initialize()
    }

    override fun close() {
        gates.values.forEach { it.release.countDown() }
        server.stop(0)
        executor.shutdownNow()
        if (::service.isInitialized) service.close()
        if (::network.isInitialized) network.close()
        cookies.close()
        database.close()
        FileSystem.SYSTEM.deleteRecursively(root)
    }
}

private class RepositoryGate(
    val once: Boolean,
) {
    val entered = CountDownLatch(1)
    val release = CountDownLatch(1)
    val calls = AtomicInteger()

    suspend fun awaitEntered() {
        assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
    }
}
