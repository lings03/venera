package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppResult
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.FavoriteItem
import com.lings.venera.settings.ImplicitDataStore
import com.lings.venera.settings.SettingsStore
import com.lings.venera.source.ComicSourceService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

class FollowUpdatesServiceLifecycleTest {
    @Test
    fun cancellationWrappedAsSourceFailureIsNotPersisted() =
        runBlocking {
            assertCancelledResponseIsNotPersisted(includeCancellationCause = true)
        }

    @Test
    fun cancellationSwallowedBySourceIsNotPersisted() =
        runBlocking {
            assertCancelledResponseIsNotPersisted(includeCancellationCause = false)
        }

    private suspend fun assertCancelledResponseIsNotPersisted(includeCancellationCause: Boolean) =
        withFixture { fixture ->
            val original = fixture.add("cancelled")
            val entered = CompletableDeferred<Unit>()
            val calls = AtomicInteger()
            fixture.source.response = {
                calls.incrementAndGet()
                entered.complete(Unit)
                try {
                    awaitCancellation()
                } catch (cancelled: CancellationException) {
                    // Adapters sometimes translate cancellation into an ordinary failure result.
                    AppResult.Failure("HTTP 404 Not Found", if (includeCancellationCause) cancelled else null)
                }
            }
            val progress = mutableListOf<FollowUpdateProgress>()
            val check = async { fixture.service.checkNow { progress += it } }
            entered.await()
            assertTrue(fixture.service.checking.value)
            check.cancelAndJoin()

            assertTrue(check.isCancelled)
            assertFalse(fixture.service.checking.value)
            assertEquals(
                original,
                fixture.database.favorites
                    .allNow(FOLDER)
                    .single(),
            )
            assertEquals(1, calls.get())
            assertEquals(listOf(0), progress.map { it.current })
            assertNull(fixture.implicit.data.value[LAST_CHECK_KEY])

            // Cancellation must also release the operation lock so another manual check can run.
            fixture.source.response = { id -> AppResult.Success(details(id)) }
            val next = assertIs<AppResult.Success<FollowUpdatesReport>>(fixture.service.checkNow())
            assertEquals(1, next.value.checked)
            assertFalse(fixture.service.checking.value)
        }

    @Test
    fun dueAndDuplicateManualChecksDoNotQueueBehindManualCheck() =
        runBlocking {
            withFixture { fixture ->
                fixture.add("one")
                val entered = CompletableDeferred<Unit>()
                val release = CompletableDeferred<Unit>()
                val calls = AtomicInteger()
                fixture.source.response = { id ->
                    calls.incrementAndGet()
                    entered.complete(Unit)
                    release.await()
                    AppResult.Success(details(id))
                }
                val manual = async { fixture.service.checkNow() }
                entered.await()

                // These must finish while the first request is still blocked, rather than enqueue.
                withTimeout(2_000.milliseconds) { fixture.service.checkNow(onlyIfDue = true) }
                val duplicate = withTimeout(2_000.milliseconds) { fixture.service.checkNow() }
                assertIs<AppResult.Failure>(duplicate)
                assertEquals("An update check is already running", duplicate.message)
                assertEquals(1, calls.get())
                assertTrue(fixture.service.checking.value)

                release.complete(Unit)
                val report = assertIs<AppResult.Success<FollowUpdatesReport>>(manual.await())
                assertEquals(FollowUpdatesReport(1, 1, 0), report.value)
                fixture.service.checkNow(onlyIfDue = true)
                assertEquals(1, calls.get())
                assertFalse(fixture.service.checking.value)
            }
        }

    @Test
    fun manualCheckDoesNotDuplicateAnActiveAutomaticCheck() =
        runBlocking {
            withFixture { fixture ->
                fixture.add("one")
                val entered = CompletableDeferred<Unit>()
                val release = CompletableDeferred<Unit>()
                val calls = AtomicInteger()
                fixture.source.response = { id ->
                    calls.incrementAndGet()
                    entered.complete(Unit)
                    release.await()
                    AppResult.Success(details(id))
                }
                val automatic = async { fixture.service.checkNow(onlyIfDue = true) }
                entered.await()
                assertIs<AppResult.Failure>(withTimeout(2_000.milliseconds) { fixture.service.checkNow() })
                assertTrue(fixture.service.checking.value)
                release.complete(Unit)
                automatic.await()
                assertEquals(1, calls.get())
                assertFalse(fixture.service.checking.value)
            }
        }

    @Test
    fun progressCountsCompletedItemsAndPreservesPartialSuccesses() =
        runBlocking {
            withFixture { fixture ->
                fixture.add("updated")
                fixture.add("unchanged", lastUpdateTime = "2026-10-03")
                fixture.add("already-new", hasNewUpdate = true)
                fixture.add("missing-source", sourceKey = "missing")
                fixture.add("gone")
                val unavailable = fixture.add("unavailable", lastCheckTime = Long.MAX_VALUE)
                val requested = mutableListOf<String>()
                fixture.source.response = { id ->
                    requested += id
                    if (id == "gone") AppResult.Failure("HTTP 410 Gone") else AppResult.Success(details(id))
                }
                val progress = mutableListOf<FollowUpdateProgress>()
                val result =
                    assertIs<AppResult.Success<FollowUpdatesReport>>(
                        fixture.service.checkNow { progress += it },
                    )

                assertEquals(FollowUpdatesReport(5, 1, 2), result.value)
                assertEquals(listOf(0, 1, 1, 2, 2, 3, 3, 4, 4, 5), progress.map { it.current })
                assertTrue(progress.all { it.total == 5 })
                assertEquals(1, progress.count { it.updated })
                assertEquals(2, progress.count { it.error != null })
                assertEquals(setOf("updated", "unchanged", "already-new", "gone"), requested.toSet())
                assertEquals(4, requested.size)
                val persisted =
                    fixture.database.favorites
                        .allNow(FOLDER)
                        .associateBy { it.comicId }
                assertTrue(persisted.getValue("updated").hasNewUpdate)
                assertFalse(persisted.getValue("unchanged").hasNewUpdate)
                assertTrue(persisted.getValue("already-new").hasNewUpdate)
                assertNotNull(persisted.getValue("missing-source").lastCheckTime)
                assertTrue(persisted.getValue("gone").isUnavailableForFollowUpdates)
                assertEquals(unavailable, persisted.getValue("unavailable"))
                assertNotNull(fixture.implicit.data.value[LAST_CHECK_KEY])
                assertFalse(fixture.service.checking.value)
            }
        }

    @Test
    fun dailyChecksUseTheSharedTaskAndOnlyScanDueComics() =
        runBlocking {
            withFixture { fixture ->
                val now = Clock.System.now().toEpochMilliseconds()
                fixture.add("new")
                fixture.add("due", lastCheckTime = now - 25L * 60 * 60 * 1_000)
                val recent = fixture.add("recent", lastCheckTime = now)
                val unavailable = fixture.add("unavailable", lastCheckTime = Long.MAX_VALUE)
                val requested = mutableListOf<String>()
                val notifications = mutableListOf<FollowUpdatesTaskState>()
                var foregroundStarts = 0
                var terminal: FollowUpdatesTaskState? = null
                fixture.source.response = { id ->
                    requested += id
                    AppResult.Success(details(id))
                }
                val task =
                    FollowUpdatesTask(
                        execute = { _, onlyIfDue, onProgress -> fixture.service.checkNow(onlyIfDue, onProgress) },
                        hasDueItems = fixture.service::hasDueItems,
                        beginForeground = { foregroundStarts++ },
                        updateForeground = { notifications += it },
                        endForeground = { terminal = it },
                        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
                    )
                try {
                    assertTrue(task.startIfDue())
                    val result = task.state.first { !it.isActive }
                    assertEquals(FollowUpdatesTaskPhase.Completed, result.phase)
                    assertEquals(FollowUpdatesReport(2, 2, 0), result.report)
                    assertEquals(setOf("new", "due"), requested.toSet())
                    assertEquals(1, foregroundStarts)
                    assertEquals(listOf(0, 1, 1, 2), notifications.mapNotNull { it.progress?.current })
                    assertEquals(result, terminal)
                    val stored =
                        fixture.database.favorites
                            .allNow(FOLDER)
                            .associateBy { it.comicId }
                    assertEquals(recent, stored.getValue("recent"))
                    assertEquals(unavailable, stored.getValue("unavailable"))
                    assertFalse(task.startIfDue())
                    assertEquals(result, task.state.value)
                    assertEquals(1, foregroundStarts)

                    // An explicit check uses the same task but can refresh recently checked comics.
                    requested.clear()
                    assertTrue(task.start())
                    assertEquals(
                        3,
                        task.state
                            .first { !it.isActive }
                            .report
                            ?.checked,
                    )
                    assertEquals(setOf("new", "due", "recent"), requested.toSet())
                    assertEquals(2, foregroundStarts)
                } finally {
                    task.closeAndJoin()
                }
            }
        }

    @Test
    fun disabledEmptyRecentAndUnavailableFoldersDoNotStartDailyChecks() =
        runBlocking {
            withFixture { fixture ->
                assertFalse(fixture.service.hasDueItems())
                fixture.add("recent", lastCheckTime = Clock.System.now().toEpochMilliseconds())
                fixture.add("unavailable", lastCheckTime = Long.MAX_VALUE)
                assertFalse(fixture.service.hasDueItems())
                val result =
                    assertIs<AppResult.Success<FollowUpdatesReport>>(fixture.service.checkNow(onlyIfDue = true))
                assertEquals(0, result.value.checked)
                assertNull(fixture.implicit.data.value[LAST_CHECK_KEY])
                fixture.add("due")
                assertTrue(fixture.service.hasDueItems())
                fixture.settings.update { it.copy(followUpdatesFolder = null) }
                assertFalse(fixture.service.hasDueItems())
            }
        }

    private suspend fun withFixture(block: suspend CoroutineScope.(Fixture) -> Unit) =
        withTimeout(10_000.milliseconds) {
            val fixture = Fixture()
            try {
                fixture.settings.load()
                fixture.settings.update { it.copy(followUpdatesFolder = FOLDER) }
                fixture.implicit.load()
                fixture.database.favorites.createFolder(FOLDER)
                coroutineScope { block(fixture) }
            } finally {
                fixture.database.close()
                FileSystem.SYSTEM.deleteRecursively(fixture.root)
            }
        }

    private class Fixture {
        val root = Files.createTempDirectory("venera-follow-lifecycle").toFile().toOkioPath()
        val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema))
        val settings = SettingsStore(FileSystem.SYSTEM, root)
        val implicit = ImplicitDataStore(FileSystem.SYSTEM, root)
        val source = ControlledSource()
        val service = FollowUpdatesService(database.favorites, source, settings, implicit)
        private var order = 0L

        fun add(
            id: String,
            sourceKey: String = SOURCE,
            lastUpdateTime: String? = null,
            hasNewUpdate: Boolean = false,
            lastCheckTime: Long? = null,
        ): FavoriteItem {
            val item =
                FavoriteItem(
                    folderName = FOLDER,
                    comicId = id,
                    sourceKey = sourceKey,
                    title = id,
                    cover = "cover",
                    createdAt = ++order,
                    displayOrder = order,
                    lastUpdateTime = lastUpdateTime,
                    hasNewUpdate = hasNewUpdate,
                    lastCheckTime = lastCheckTime,
                )
            database.favorites.add(item)
            return item
        }
    }

    // Delegation keeps unrelated source API calls strict without a large, unused fake implementation.
    private class ControlledSource : ComicSourceService by unsupportedSource() {
        override val sources = MutableStateFlow(listOf(ComicSourceInfo(SOURCE, "Test source", "1", "test.js")))
        var response: suspend (String) -> AppResult<ComicDetails> = { id -> AppResult.Success(details(id)) }

        override suspend fun loadDetails(sourceKey: String, comicId: String): AppResult<ComicDetails> {
            assertEquals(SOURCE, sourceKey)
            return response(comicId)
        }
    }

    companion object {
        private const val FOLDER = "Followed"
        private const val SOURCE = "test"
        private const val LAST_CHECK_KEY = "follow_updates_last_check"

        private fun details(id: String) = ComicDetails(id, SOURCE, id, "cover", updateTime = "2026-10-03")

        private fun unsupportedSource(): ComicSourceService =
            Proxy.newProxyInstance(
                ComicSourceService::class.java.classLoader,
                arrayOf(ComicSourceService::class.java),
            ) { _, method, _ -> error("Unexpected source operation: ${method.name}") } as ComicSourceService
    }
}
