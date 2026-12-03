package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppResult
import com.lings.venera.model.ComicChapter
import com.lings.venera.model.ComicChapters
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FollowUpdateDetectionTest {
    @Test
    fun newChapterIdIsAnUpdateEvenWithTheSameUpdateTime() {
        val decision = followUpdateDecision(listOf("1", "2"), listOf("1", "2", "3"), "2026-11-15", "2026-11-15")
        assertTrue(decision.sourceChanged)
        assertEquals(listOf("1", "2", "3"), decision.chapterBaseline)
    }

    @Test
    fun changedUpdateTimeAloneIsNotAnUpdateOnceABaselineExists() {
        val decision = followUpdateDecision(listOf("1", "2"), listOf("2", "1"), "2026-11-16", "2026-11-15")
        assertFalse(decision.sourceChanged)
        assertEquals(listOf("2", "1"), decision.chapterBaseline)
    }

    @Test
    fun removedChaptersAreNotAnUpdate() {
        val decision = followUpdateDecision(listOf("1", "2", "3"), listOf("1", "2"), null, null)
        assertFalse(decision.sourceChanged)
        assertEquals(listOf("1", "2"), decision.chapterBaseline)
    }

    @Test
    fun firstChapterListIsRecordedSilentlyAndFallsBackToTheUpdateTime() {
        val unchanged = followUpdateDecision(null, listOf("1", "1", "2"), "2026-11-15", "2026-11-15")
        assertFalse(unchanged.sourceChanged)
        assertEquals(listOf("1", "2"), unchanged.chapterBaseline)

        val changed = followUpdateDecision(null, listOf("1", "2"), "2026-11-16", "2026-11-15")
        assertTrue(changed.sourceChanged)
        assertEquals(listOf("1", "2"), changed.chapterBaseline)
    }

    @Test
    fun missingChaptersUseTheUpdateTimeAndKeepTheBaseline() {
        listOf(null, emptyList<String>()).forEach { current ->
            val changed = followUpdateDecision(listOf("1"), current, "2026-11-16", "2026-11-15")
            assertTrue(changed.sourceChanged)
            assertEquals(listOf("1"), changed.chapterBaseline)

            val blank = followUpdateDecision(listOf("1"), current, "", "2026-11-15")
            assertFalse(blank.sourceChanged)
        }
    }

    @Test
    fun syncedFavoritesCarryTheChapterBaselineAndOlderPayloadsStillDecode() {
        val older =
            """{"folderName":"F","comicId":"c","sourceKey":"s","title":"T","cover":"x",""" +
                """"createdAt":1,"displayOrder":0,"lastUpdateTime":"2026-11-15"}"""
        assertNull(AppJson.decodeFromString(FavoriteItem.serializer(), older).lastUpdateChapters)

        val item =
            FavoriteItem("F", "c", "s", "T", "x", createdAt = 1, displayOrder = 0, lastUpdateChapters = listOf("1"))
        val encoded = AppJson.encodeToString(FavoriteItem.serializer(), item)
        assertEquals(item, AppJson.decodeFromString(FavoriteItem.serializer(), encoded))
    }

    @Test
    fun checksPersistTheChapterBaselineAndDetectSameDayAdditions() =
        runBlocking {
            withService { fixture ->
                fixture.add("comic", lastUpdateTime = "2026-11-15")
                fixture.chapters = listOf("1", "2")

                assertEquals(FollowUpdatesReport(1, 0, 0), fixture.check())
                val baseline = fixture.item("comic")
                assertFalse(baseline.hasNewUpdate)
                assertEquals(listOf("1", "2"), baseline.lastUpdateChapters)

                // Same update day, new chapter: caught by the chapter IDs.
                fixture.chapters = listOf("1", "2", "3")
                assertEquals(FollowUpdatesReport(1, 1, 0), fixture.check())
                assertTrue(fixture.item("comic").hasNewUpdate)
                assertEquals(listOf("1", "2", "3"), fixture.item("comic").lastUpdateChapters)
            }
        }

    @Test
    fun changedUpdateTimeWithKnownChaptersDoesNotFlagTheComic() =
        runBlocking {
            withService { fixture ->
                fixture.add("comic", lastUpdateTime = "2026-11-15", lastUpdateChapters = listOf("1", "2"))
                fixture.chapters = listOf("1", "2")
                fixture.updateTime = "2026-11-20"

                assertEquals(FollowUpdatesReport(1, 0, 0), fixture.check())
                val checked = fixture.item("comic")
                assertFalse(checked.hasNewUpdate)
                assertEquals("2026-11-20", checked.lastUpdateTime)
            }
        }

    @Test
    fun sourcesWithoutChaptersKeepUsingTheUpdateTime() =
        runBlocking {
            withService { fixture ->
                fixture.add("comic", lastUpdateTime = "2026-11-15")
                fixture.chapters = null
                fixture.updateTime = "2026-11-16"

                assertEquals(FollowUpdatesReport(1, 1, 0), fixture.check())
                assertTrue(fixture.item("comic").hasNewUpdate)
                assertNull(fixture.item("comic").lastUpdateChapters)
            }
        }

    private suspend fun withService(block: suspend (Fixture) -> Unit) {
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
        val root = Files.createTempDirectory("venera-follow-detection").toFile().toOkioPath()
        val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabaseSchema))
        val settings = SettingsStore(FileSystem.SYSTEM, root)
        val implicit = ImplicitDataStore(FileSystem.SYSTEM, root)
        var chapters: List<String>? = null
        var updateTime: String? = "2026-11-15"
        private val source =
            object : ComicSourceService by unsupportedSource() {
                override val sources = MutableStateFlow(listOf(ComicSourceInfo(SOURCE, "Test source", "1", "t.js")))

                override suspend fun loadDetails(sourceKey: String, comicId: String): AppResult<ComicDetails> =
                    AppResult.Success(
                        ComicDetails(
                            comicId,
                            sourceKey,
                            comicId,
                            "cover",
                            updateTime = updateTime,
                            chapters =
                                chapters?.let { ids ->
                                    ComicChapters(
                                        listOf(ComicChapters.ChapterGroup("", ids.map { ComicChapter(it, "Ch $it") })),
                                    )
                                },
                        ),
                    )
            }
        val service = FollowUpdatesService(database.favorites, source, settings, implicit)

        fun add(id: String, lastUpdateTime: String?, lastUpdateChapters: List<String>? = null) {
            database.favorites.add(
                FavoriteItem(
                    folderName = FOLDER,
                    comicId = id,
                    sourceKey = SOURCE,
                    title = id,
                    cover = "cover",
                    createdAt = 1,
                    displayOrder = 1,
                    lastUpdateTime = lastUpdateTime,
                    lastUpdateChapters = lastUpdateChapters,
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
        const val SOURCE = "test"

        fun unsupportedSource(): ComicSourceService =
            Proxy.newProxyInstance(
                ComicSourceService::class.java.classLoader,
                arrayOf(ComicSourceService::class.java),
            ) { _, method, _ -> error("Unexpected source operation: ${method.name}") } as ComicSourceService
    }
}
