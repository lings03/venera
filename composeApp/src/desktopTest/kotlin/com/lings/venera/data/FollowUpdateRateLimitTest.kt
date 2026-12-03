package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppResult
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.FavoriteItem
import com.lings.venera.settings.ImplicitDataStore
import com.lings.venera.settings.SettingsStore
import com.lings.venera.source.ComicSourceService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.lang.reflect.Proxy
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

class FollowUpdateRateLimitTest {
    @Test
    fun rateLimitMessagesAreRecognized() {
        listOf(
            "HTTP 429",
            "Request failed: 429",
            "Too Many Requests",
            "error: too many requests, slow down",
            "Status code 429\n    at source.js:12",
        ).forEach { message -> assertTrue(isRateLimitedFailureMessage(message), message) }
        listOf(
            "HTTP 500",
            "Comic 14290 failed",
            "Timeout\n    at source.js:429",
            "Too many redirects",
        ).forEach { message -> assertFalse(isRateLimitedFailureMessage(message), message) }
        assertTrue(AppResult.Failure("too many requests").isRateLimitedFailure())
        assertFalse(AppResult.Failure("HTTP 404").isRateLimitedFailure())
    }

    @Test
    fun backoffStartsAtFifteenMinutesAndDoublesUpToSixHours() {
        val now = 1_000_000L
        var backoff = nextSourceBackoff(null, now)
        assertEquals(INITIAL_RATE_LIMIT_BACKOFF_MILLIS, backoff.durationMillis)
        assertEquals(now + INITIAL_RATE_LIMIT_BACKOFF_MILLIS, backoff.until)
        val durations = mutableListOf(backoff.durationMillis)
        repeat(6) {
            backoff = nextSourceBackoff(backoff, now)
            durations += backoff.durationMillis
        }
        val minutes = durations.map { it / 60_000 }
        assertEquals(listOf(15L, 30L, 60L, 120L, 240L, 360L, 360L), minutes)
        assertTrue(backoff.isActive(now))
        assertFalse(backoff.isActive(backoff.until))
        // A backoff that ends beyond the maximum came from a clock change.
        assertFalse(SourceBackoff(now + MAX_RATE_LIMIT_BACKOFF_MILLIS + 1, 1).isActive(now))
    }

    @Test
    fun backoffPersistsAndResets() =
        runBlocking {
            withFixture { fixture ->
                val limits = FollowUpdateRateLimits(fixture.implicit)
                val now = Clock.System.now().toEpochMilliseconds()
                assertFalse(limits.isBackingOff(LIMITED, now))
                limits.recordRateLimit(LIMITED, now)
                val second = limits.recordRateLimit(LIMITED, now)
                assertEquals(2 * INITIAL_RATE_LIMIT_BACKOFF_MILLIS, second.durationMillis)

                val reloaded = ImplicitDataStore(FileSystem.SYSTEM, fixture.root).also { it.load() }
                assertTrue(FollowUpdateRateLimits(reloaded).isBackingOff(LIMITED, now))

                limits.reset(LIMITED)
                assertNull(limits.backoff(LIMITED))
            }
        }

    @Test
    fun rateLimitedSourceIsSkippedWithoutRetryAndStaysDue() =
        runBlocking {
            withFixture { fixture ->
                fixture.add("a1", LIMITED)
                fixture.add("b1", OTHER)
                fixture.add("a2", LIMITED)
                fixture.add("b2", OTHER)
                fixture.responses[LIMITED] = { AppResult.Failure("HTTP 429 Too Many Requests") }

                val report = fixture.check()
                assertEquals(FollowUpdatesReport(checked = 2, updated = 0, failed = 0, rateLimited = 2), report)
                // One request for the limited source, no retries, and the second item is never requested.
                assertEquals(listOf("a1", "b1", "b2"), fixture.requests)
                assertNull(fixture.item("a1").lastCheckTime)
                assertNull(fixture.item("a2").lastCheckTime)
                assertNotNull(fixture.item("b1").lastCheckTime)
                assertNotNull(fixture.item("b2").lastCheckTime)
                assertTrue(fixture.limits.isBackingOff(LIMITED, Clock.System.now().toEpochMilliseconds()))
                assertFalse(fixture.limits.isBackingOff(OTHER, Clock.System.now().toEpochMilliseconds()))

                // During the backoff the source is not requested at all and its items are not "due".
                fixture.requests.clear()
                fixture.responses.remove(LIMITED)
                assertFalse(fixture.service.hasDueItems())
                assertEquals(FollowUpdatesReport(2, 0, 0, 2), fixture.check())
                assertEquals(listOf("b1", "b2"), fixture.requests)
                assertNull(fixture.item("a1").lastCheckTime)
            }
        }

    @Test
    fun successAfterTheBackoffResetsIt() =
        runBlocking {
            withFixture { fixture ->
                fixture.add("a1", LIMITED)
                val now = Clock.System.now().toEpochMilliseconds()
                // An expired backoff from earlier rate limits.
                fixture.limits.recordRateLimit(LIMITED, now - 2 * MAX_RATE_LIMIT_BACKOFF_MILLIS)

                assertTrue(fixture.service.hasDueItems())
                assertEquals(FollowUpdatesReport(1, 0, 0), fixture.check())
                assertNull(fixture.limits.backoff(LIMITED))
                assertNotNull(fixture.item("a1").lastCheckTime)
            }
        }

    private suspend fun withFixture(block: suspend (Fixture) -> Unit) {
        val fixture = Fixture()
        try {
            fixture.settings.load()
            fixture.settings.update { it.copy(followUpdatesFolder = FOLDER) }
            fixture.implicit.load()
            fixture.database.favorites.createFolder(FOLDER)
            block(fixture)
        } finally {
            fixture.database.close()
            FileSystem.SYSTEM.deleteRecursively(fixture.root)
        }
    }

    private class Fixture {
        val root = Files.createTempDirectory("venera-follow-rate-limit").toFile().toOkioPath()
        val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabaseSchema))
        val settings = SettingsStore(FileSystem.SYSTEM, root)
        val implicit = ImplicitDataStore(FileSystem.SYSTEM, root)
        val limits = FollowUpdateRateLimits(implicit)
        val requests = mutableListOf<String>()
        val responses = mutableMapOf<String, (String) -> AppResult<ComicDetails>>()
        private val source =
            object : ComicSourceService by unsupportedSource() {
                override val sources =
                    MutableStateFlow(
                        listOf(
                            ComicSourceInfo(LIMITED, "Limited", "1", "limited.js"),
                            ComicSourceInfo(OTHER, "Other", "1", "other.js"),
                        ),
                    )

                override suspend fun loadDetails(sourceKey: String, comicId: String): AppResult<ComicDetails> {
                    requests += comicId
                    return responses[sourceKey]?.invoke(comicId)
                        ?: AppResult.Success(ComicDetails(comicId, sourceKey, comicId, "cover"))
                }
            }
        val service = FollowUpdatesService(database.favorites, source, settings, implicit)
        private var order = 0L

        fun add(id: String, sourceKey: String) {
            database.favorites.add(
                FavoriteItem(
                    folderName = FOLDER,
                    comicId = id,
                    sourceKey = sourceKey,
                    title = id,
                    cover = "cover",
                    createdAt = ++order,
                    displayOrder = order,
                ),
            )
        }

        fun item(id: String): FavoriteItem = database.favorites.allItemsNow().single { it.comicId == id }

        suspend fun check(): FollowUpdatesReport =
            assertIs<AppResult.Success<FollowUpdatesReport>>(
                service.checkNow(),
            ).value
    }

    private companion object {
        const val FOLDER = "Followed"
        const val LIMITED = "limited"
        const val OTHER = "other"

        fun unsupportedSource(): ComicSourceService =
            Proxy.newProxyInstance(
                ComicSourceService::class.java.classLoader,
                arrayOf(ComicSourceService::class.java),
            ) { _, method, _ -> error("Unexpected source operation: ${method.name}") } as ComicSourceService
    }
}
