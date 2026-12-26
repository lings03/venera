package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppResult
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.FavoriteItem
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.ImplicitDataStore
import com.lings.venera.settings.SettingsStore
import com.lings.venera.settings.normalized
import com.lings.venera.source.ComicSourceService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.lang.reflect.Proxy
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock

class FollowUpdateScopeTest {
    @Test
    fun oldSettingsRetainSingleFolderAndDailyInterval() {
        val settings = AppJson.decodeFromString(AppSettings.serializer(), """{"followUpdatesFolder":"Legacy"}""")
        assertEquals(FollowUpdateScope(folderNames = setOf("Legacy")), settings.followUpdateScope())
        assertEquals(24, settings.followUpdateIntervalHours())
        assertFalse(AppSettings().followUpdateScope().isEnabled)
    }

    @Test
    fun explicitEmptySelectionOverridesLegacyFolderAndAllFoldersOverridesEmptySelection() {
        val disabled = AppSettings(followUpdatesFolder = "Legacy", followUpdatesFolders = emptyList())
        assertFalse(disabled.followUpdateScope().isEnabled)
        assertTrue(disabled.copy(followUpdatesAllFolders = true).followUpdateScope().includes("Future"))
        val selected = disabled.copy(followUpdatesFolders = listOf("New")).followUpdateScope()
        assertEquals(setOf("New"), selected.folderNames)
    }

    @Test
    fun serializationAndNormalizationPreserveValidNamesAndRejectInvalidIntervals() {
        val settings =
            AppSettings(
                followUpdatesFolder = "Legacy",
                followUpdatesFolders = listOf("A", "", "  ", " A ", "A", "B"),
                followUpdatesAllFolders = true,
                followUpdatesIntervalHours = 6,
            ).normalized()
        assertEquals(listOf("A", " A ", "B"), settings.followUpdatesFolders)
        val encoded = AppJson.encodeToString(AppSettings.serializer(), settings)
        val decoded = AppJson.decodeFromString(AppSettings.serializer(), encoded)
        assertEquals(settings, decoded)
        listOf(Int.MIN_VALUE, -1, 0, 169, Int.MAX_VALUE).forEach { hours ->
            val normalized = settings.copy(followUpdatesIntervalHours = hours).normalized()
            assertEquals(24, normalized.followUpdatesIntervalHours)
            assertEquals(24, settings.copy(followUpdatesIntervalHours = hours).followUpdateIntervalHours())
        }
        listOf(1, 7, 24, 168).forEach { hours ->
            val normalized = settings.copy(followUpdatesIntervalHours = hours).normalized()
            assertEquals(hours, normalized.followUpdatesIntervalHours)
        }
    }

    @Test
    fun deduplicationUsesSourceAndComicWithoutConcatenatedKeyCollisions() {
        val rows =
            listOf(
                item("A", "b:c", "a"),
                item("B", "c", "a:b"),
                item("C", "b:c", "a").copy(hasNewUpdate = true),
                item("D", "b:c", "a").copy(lastCheckTime = Long.MAX_VALUE),
            )
        val all = FollowUpdateScope(allFolders = true).select(rows)
        assertEquals(2, all.size)
        assertTrue(all.first { it.sourceKey == "a" }.hasNewUpdate)
        assertFalse(all.first { it.sourceKey == "a" }.isUnavailableForFollowUpdates)
        val unavailable = FollowUpdateScope(folderNames = setOf("D")).select(rows).single()
        assertTrue(unavailable.isUnavailableForFollowUpdates)
        assertFalse(unavailable.hasNewUpdate)
    }

    @Test
    fun scopedQueriesMatchCopySelectionIncludingUnavailableAndUncheckedCopies() =
        runBlocking {
            withFixture { fixture ->
                val favorites = fixture.database.favorites
                val unread = item("A", "same").copy(hasNewUpdate = true)
                val gone = unread.copy(folderName = "B", lastCheckTime = Long.MAX_VALUE)
                val recent = item("C", "same").copy(lastCheckTime = 100)
                listOf(
                    unread,
                    gone,
                    recent,
                    unread.copy(folderName = "D"),
                    unread.copy(sourceKey = "other"),
                    gone.copy(comicId = "unavailable"),
                ).forEach(favorites::add)

                val rows = favorites.allItemsNow()
                val scopes =
                    listOf(
                        FollowUpdateScope(),
                        FollowUpdateScope(folderNames = setOf("B", "C")),
                        FollowUpdateScope(folderNames = setOf("D", "A")),
                        FollowUpdateScope(allFolders = true),
                        FollowUpdateScope(folderNames = (1..999).map { "folder-$it" }.toSet() + "A"),
                    )
                for (scope in scopes) {
                    val settings = AppSettings().withFollowUpdateScope(scope, 24)
                    val expected = scope.select(rows)
                    val count = expected.count { it.hasNewUpdate && !it.isUnavailableForFollowUpdates }.toLong()
                    assertEquals(expected, favorites.followedItemsNow(settings))
                    assertEquals(expected, favorites.followedItems(settings).first())
                    assertEquals(count, favorites.followedUpdateCountNow(settings))
                    assertEquals(count, favorites.followedUpdateCount(settings).first())
                    assertEquals(
                        expected.filter { it.isDueForFollowUpdates(200, 24) }.map { it.sourceKey }.toSet(),
                        favorites.dueSources(scope, 200, 24),
                    )
                }
            }
        }

    @Test
    fun intervalBoundaryAndClockCorrectionAreSafe() {
        val hour = 60L * 60 * 1_000
        val now = 500 * hour
        val checked = item("A", "one").copy(lastCheckTime = now - 6 * hour)
        assertTrue(checked.isDueForFollowUpdates(now, 6))
        assertFalse(checked.isDueForFollowUpdates(now - 1, 6))
        assertFalse(checked.isDueForFollowUpdates(now, 24))
        assertTrue(checked.copy(lastCheckTime = null).isDueForFollowUpdates(now, 168))
        assertTrue(checked.copy(lastCheckTime = now + hour).isDueForFollowUpdates(now, 24))
        assertFalse(checked.copy(lastCheckTime = Long.MAX_VALUE).isDueForFollowUpdates(now, 1))
    }

    @Test
    fun multiFolderCheckFetchesEachComicOnceAndRefreshesAllCopiesWithoutChangingTheirOrder() =
        runBlocking {
            withFixture { fixture ->
                val a = fixture.add("A", "same").copy(createdAt = 7, displayOrder = 3)
                val b = fixture.add("B", "same").copy(createdAt = 9, displayOrder = 11)
                val outside = fixture.add("Outside", "same").copy(createdAt = 13, displayOrder = 15)
                listOf(a, b, outside).forEach(fixture.database.favorites::add)
                fixture.add("B", "second")
                val untouched = fixture.add("Outside", "outside-only")
                fixture.select(FollowUpdateScope(folderNames = setOf("A", "B")))
                val progress = mutableListOf<FollowUpdateProgress>()
                val response = fixture.service.checkNow { progress += it }
                val report = assertIs<AppResult.Success<FollowUpdatesReport>>(response)
                assertEquals(FollowUpdatesReport(2, 2, 0), report.value)
                assertEquals(listOf("source" to "same", "source" to "second"), fixture.source.requests)
                assertTrue(progress.all { it.total == 2 })
                assertEquals(listOf(0, 1, 1, 2), progress.map { it.current })
                listOf(a, b, outside).forEach { original ->
                    val updated =
                        fixture.database.favorites
                            .allNow(original.folderName)
                            .single { it.comicId == "same" }
                    assertEquals(original.createdAt, updated.createdAt)
                    assertEquals(original.displayOrder, updated.displayOrder)
                    assertEquals("refreshed same", updated.title)
                    assertEquals("2026-10-05", updated.lastUpdateTime)
                    assertTrue(updated.hasNewUpdate)
                    assertNotNull(updated.lastCheckTime)
                }
                assertEquals(
                    untouched,
                    fixture.database.favorites
                        .allNow("Outside")
                        .single { it.comicId == "outside-only" },
                )
                assertEquals(2L, fixture.database.favorites.followedUpdateCountNow(fixture.settings.settings.value))
                val settings = fixture.settings.settings.value
                assertEquals(
                    2L,
                    fixture.database.favorites
                        .followedUpdateCount(settings)
                        .first(),
                )
            }
        }

    @Test
    fun alreadyUnreadComicDoesNotCountAgainWhenAnotherFolderCopyWasRead() =
        runBlocking {
            withFixture { fixture ->
                val unread = fixture.add("A", "same").copy(hasNewUpdate = true)
                fixture.database.favorites.add(unread)
                fixture.add("B", "same")
                fixture.add("Outside", "same")
                fixture.select(FollowUpdateScope(folderNames = setOf("A", "B")))
                val report = assertIs<AppResult.Success<FollowUpdatesReport>>(fixture.service.checkNow())
                assertEquals(FollowUpdatesReport(1, 0, 0), report.value)
                assertTrue(
                    fixture.database.favorites
                        .allItemsNow()
                        .all { it.hasNewUpdate },
                )
            }
        }

    @Test
    fun allFolderScopeIncludesFoldersCreatedAfterConfigurationAndSeparatesSources() =
        runBlocking {
            withFixture { fixture ->
                fixture.select(FollowUpdateScope(allFolders = true))
                fixture.add("A", "same")
                fixture.add("Future", "same", "other")
                val report = assertIs<AppResult.Success<FollowUpdatesReport>>(fixture.service.checkNow())
                assertEquals(2, report.value.checked)
                assertEquals(setOf("source" to "same", "other" to "same"), fixture.source.requests.toSet())
                assertEquals(
                    2,
                    fixture.database.favorites
                        .followedItemsNow(fixture.settings.settings.value)
                        .size,
                )
            }
        }

    @Test
    fun automaticCheckUsesConfiguredIntervalAndDoesNotRepeatRecentlyCheckedCopies() =
        runBlocking {
            withFixture { fixture ->
                val now = Clock.System.now().toEpochMilliseconds()
                fixture.database.favorites.add(fixture.add("A", "one").copy(lastCheckTime = now - 7 * 60L * 60 * 1_000))
                fixture.add("B", "one")
                fixture.select(FollowUpdateScope(folderNames = setOf("A")), interval = 24)
                assertFalse(fixture.service.hasDueItems())
                fixture.select(FollowUpdateScope(folderNames = setOf("A", "B")), interval = 6)
                assertTrue(fixture.service.hasDueItems())
                val first = assertIs<AppResult.Success<FollowUpdatesReport>>(fixture.service.checkNow(onlyIfDue = true))
                assertEquals(1, first.value.checked)
                assertFalse(fixture.service.hasDueItems())
                val next = assertIs<AppResult.Success<FollowUpdatesReport>>(fixture.service.checkNow(onlyIfDue = true))
                assertEquals(0, next.value.checked)
                assertEquals(1, fixture.source.requests.size)
            }
        }

    @Test
    fun unavailableResultMarksEveryCopyAndDoesNotRepeatTheRequest() =
        runBlocking {
            withFixture { fixture ->
                fixture.add("A", "gone")
                fixture.add("B", "gone")
                fixture.select(FollowUpdateScope(folderNames = setOf("A")))
                fixture.source.response = { _, _ -> AppResult.Failure("HTTP 410 Gone") }
                val result = assertIs<AppResult.Success<FollowUpdatesReport>>(fixture.service.checkNow())
                assertEquals(FollowUpdatesReport(1, 0, 1), result.value)
                assertTrue(
                    fixture.database.favorites
                        .allItemsNow()
                        .all { it.isUnavailableForFollowUpdates },
                )
                fixture.select(FollowUpdateScope(allFolders = true))
                assertFalse(fixture.service.hasDueItems())
                val empty = assertIs<AppResult.Success<FollowUpdatesReport>>(fixture.service.checkNow())
                assertEquals(0, empty.value.checked)
                assertEquals(1, fixture.source.requests.size)
            }
        }

    @Test
    fun deletingComicOrFolderDuringRequestDoesNotResurrectThem() =
        runBlocking {
            listOf(false, true).forEach { deleteFolder ->
                withFixture { fixture ->
                    fixture.add("A", "same")
                    fixture.add("B", "same")
                    fixture.select(FollowUpdateScope(allFolders = true))
                    val entered = CompletableDeferred<Unit>()
                    val release = CompletableDeferred<Unit>()
                    fixture.source.response = { source, id ->
                        entered.complete(Unit)
                        release.await()
                        AppResult.Success(details(source, id))
                    }
                    val running = async { fixture.service.checkNow() }
                    entered.await()
                    if (deleteFolder) {
                        fixture.database.favorites.deleteFolder("A")
                    } else {
                        fixture.database.favorites.remove("A", "same", "source")
                    }
                    release.complete(Unit)
                    running.await()
                    assertTrue(
                        fixture.database.favorites
                            .allNow("A")
                            .isEmpty(),
                    )
                    if (deleteFolder) {
                        assertFalse(
                            fixture.database.favorites
                                .allFoldersNow()
                                .any { it.name == "A" },
                        )
                    }
                    assertEquals(
                        "refreshed same",
                        fixture.database.favorites
                            .allNow("B")
                            .single()
                            .title,
                    )
                }
            }
        }

    @Test
    fun deletedSelectionStaysEmptyAndCheckOneHonorsMultiScope() =
        runBlocking {
            withFixture { fixture ->
                fixture.add("A", "one")
                fixture.add("B", "two")
                fixture.select(FollowUpdateScope(folderNames = setOf("A", "B")))
                val result = assertIs<AppResult.Success<FollowUpdatesReport>>(fixture.service.checkOne("two", "source"))
                assertEquals(1, result.value.checked)
                fixture.database.favorites.deleteFolder("A")
                fixture.database.favorites.deleteFolder("B")
                assertFalse(fixture.service.hasDueItems())
                assertTrue(
                    fixture.database.favorites
                        .followedItemsNow(fixture.settings.settings.value)
                        .isEmpty(),
                )
                assertIs<AppResult.Failure>(fixture.service.checkOne("one", "source"))
                val empty = assertIs<AppResult.Success<FollowUpdatesReport>>(fixture.service.checkNow())
                assertEquals(0, empty.value.checked)
            }
        }

    @Test
    fun changingMultiFolderScopeToSingleAndDisablingSurvivesReload() =
        runBlocking {
            withFixture { fixture ->
                fixture.settings.update { it.copy(followUpdatesFolder = "Legacy") }
                fixture.select(FollowUpdateScope(folderNames = setOf("A", "B")), 6)
                fixture.select(FollowUpdateScope(folderNames = setOf("Single")), 12)
                val reloaded = SettingsStore(FileSystem.SYSTEM, fixture.root)
                reloaded.load()
                val expected = FollowUpdateScope(folderNames = setOf("Single"))
                assertEquals(expected, reloaded.settings.value.followUpdateScope())
                assertEquals(12, reloaded.settings.value.followUpdateIntervalHours())
                reloaded.update { it.withFollowUpdateScope(FollowUpdateScope(), 24) }
                val disabled = SettingsStore(FileSystem.SYSTEM, fixture.root)
                disabled.load()
                assertFalse(
                    disabled.settings.value
                        .followUpdateScope()
                        .isEnabled,
                )
                assertEquals(emptyList(), disabled.settings.value.followUpdatesFolders)
            }
        }

    @Test
    fun scopePersistenceFailureKeepsDurableSettingsAndARepairAllowsRetry() =
        runBlocking {
            withFixture { fixture ->
                val before = fixture.settings.settings.value
                FileSystem.SYSTEM.createDirectory(fixture.root / "appdata.json.tmp")
                val result = runCatching { fixture.select(FollowUpdateScope(allFolders = true), 6) }
                assertTrue(result.isFailure)
                assertEquals(before, fixture.settings.settings.value)
                assertTrue(fixture.source.requests.isEmpty())
                FileSystem.SYSTEM.delete(fixture.root / "appdata.json.tmp")
                fixture.select(FollowUpdateScope(allFolders = true), 6)
                val reloaded = SettingsStore(FileSystem.SYSTEM, fixture.root)
                reloaded.load()
                assertEquals(FollowUpdateScope(allFolders = true), reloaded.settings.value.followUpdateScope())
                assertEquals(6, reloaded.settings.value.followUpdateIntervalHours())
            }
        }

    @Test
    fun renamingFolderPreservesLegacyMultiAndAllScopesAndQuickFavorite() =
        runBlocking {
            val scopes =
                listOf(
                    AppSettings(followUpdatesFolder = "A"),
                    AppSettings(followUpdatesFolders = listOf("A", "B")),
                    AppSettings(followUpdatesAllFolders = true, followUpdatesFolders = listOf("A", "B")),
                    AppSettings(followUpdatesFolder = "A", followUpdatesFolders = emptyList()),
                )
            scopes.forEach { original ->
                withFixture { fixture ->
                    val comic = fixture.add("A", "one")
                    fixture.add("B", "two")
                    fixture.settings.update {
                        original.copy(deviceId = it.deviceId, quickFavorite = "A", followUpdatesIntervalHours = 6)
                    }
                    fixture.database.favorites.renameFolderWithSettings(fixture.settings, "A", "C")
                    assertTrue(
                        fixture.database.favorites
                            .allNow("A")
                            .isEmpty(),
                    )
                    assertEquals(
                        comic.copy(folderName = "C"),
                        fixture.database.favorites
                            .allNow("C")
                            .single(),
                    )
                    val reloaded = SettingsStore(FileSystem.SYSTEM, fixture.root)
                    reloaded.load()
                    assertEquals("C", reloaded.settings.value.quickFavorite)
                    assertEquals(6, reloaded.settings.value.followUpdateIntervalHours())
                    val expected = original.withRenamedFavoriteFolder("A", "C").followUpdateScope()
                    assertEquals(expected, reloaded.settings.value.followUpdateScope())
                    assertFalse(
                        "A" in
                            reloaded.settings.value
                                .followUpdateScope()
                                .folderNames,
                    )
                }
            }
        }

    @Test
    fun renameSettingsFailureRollsFolderBackAndRetainsSelectionForRetry() =
        runBlocking {
            withFixture { fixture ->
                val comic = fixture.add("A", "one")
                fixture.select(FollowUpdateScope(folderNames = setOf("A", "B")), 6)
                fixture.settings.update { it.copy(quickFavorite = "A") }
                val before = fixture.settings.settings.value
                FileSystem.SYSTEM.createDirectory(fixture.root / "appdata.json.tmp")
                val failed =
                    runCatching {
                        fixture.database.favorites.renameFolderWithSettings(fixture.settings, "A", "C")
                    }.exceptionOrNull()
                assertFalse(assertIs<FavoriteFolderRenameException>(failed).rollbackFailed)
                assertEquals(before, fixture.settings.settings.value)
                assertEquals(
                    comic,
                    fixture.database.favorites
                        .allNow("A")
                        .single(),
                )
                assertFalse(
                    fixture.database.favorites
                        .allFoldersNow()
                        .any { it.name == "C" },
                )
                FileSystem.SYSTEM.delete(fixture.root / "appdata.json.tmp")
                fixture.database.favorites.renameFolderWithSettings(fixture.settings, "A", "C")
                assertEquals(
                    setOf("C", "B"),
                    fixture.settings.settings.value
                        .followUpdateScope()
                        .folderNames,
                )
            }
        }

    @Test
    fun rejectedRenameDoesNotChangeScopeOrMoveComics() =
        runBlocking {
            withFixture { fixture ->
                val original = fixture.add("A", "one")
                fixture.add("Existing", "two")
                fixture.select(FollowUpdateScope(folderNames = setOf("A")))
                val before = fixture.settings.settings.value
                val failed =
                    runCatching {
                        fixture.database.favorites.renameFolderWithSettings(fixture.settings, "A", "Existing")
                    }
                assertTrue(failed.isFailure)
                assertEquals(before, fixture.settings.settings.value)
                assertEquals(
                    original,
                    fixture.database.favorites
                        .allNow("A")
                        .single(),
                )
            }
        }

    private suspend fun withFixture(block: suspend CoroutineScope.(Fixture) -> Unit) =
        withTimeout(15_000) {
            val fixture = Fixture()
            try {
                fixture.settings.load()
                fixture.implicit.load()
                coroutineScope { block(fixture) }
            } finally {
                fixture.database.close()
                FileSystem.SYSTEM.deleteRecursively(fixture.root)
            }
        }

    private class Fixture {
        val root = Files.createTempDirectory("venera-follow-scope").toFile().toOkioPath()
        val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema))
        val settings = SettingsStore(FileSystem.SYSTEM, root)
        val implicit = ImplicitDataStore(FileSystem.SYSTEM, root)
        val source = ControlledSource()
        val service = FollowUpdatesService(database.favorites, source, settings, implicit)

        fun add(folder: String, id: String, sourceKey: String = "source"): FavoriteItem =
            item(folder, id, sourceKey).also(database.favorites::add)

        suspend fun select(scope: FollowUpdateScope, interval: Int = 24) =
            settings.update { it.withFollowUpdateScope(scope, interval) }
    }

    private class ControlledSource : ComicSourceService by unsupportedSource() {
        override val sources =
            MutableStateFlow(listOf("source", "other").map { ComicSourceInfo(it, it, "1", "$it.js") })
        val requests = mutableListOf<Pair<String, String>>()
        var response: suspend (String, String) -> AppResult<ComicDetails> = { source, id ->
            AppResult.Success(details(source, id))
        }

        override suspend fun loadDetails(sourceKey: String, comicId: String): AppResult<ComicDetails> {
            requests += sourceKey to comicId
            return response(sourceKey, comicId)
        }
    }

    companion object {
        private fun item(folder: String, id: String, source: String = "source") =
            FavoriteItem(folder, id, source, id, "cover", createdAt = 1, displayOrder = 1)

        private fun details(source: String, id: String) =
            ComicDetails(id, source, "refreshed $id", "cover", updateTime = "2026-10-05")

        private fun unsupportedSource(): ComicSourceService =
            Proxy.newProxyInstance(
                ComicSourceService::class.java.classLoader,
                arrayOf(ComicSourceService::class.java),
            ) { _, method, _ -> error("Unexpected source operation: ${method.name}") } as ComicSourceService
    }
}
