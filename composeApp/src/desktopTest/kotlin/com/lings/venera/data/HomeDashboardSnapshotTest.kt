package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.model.HistoryItem
import com.lings.venera.model.ImageFavorite
import com.lings.venera.model.ReadLaterItem
import com.lings.venera.settings.AppSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.measureTime

class HomeDashboardSnapshotTest {
    @Test
    fun hiddenShelvesKeepTheirBadgesAndTheLeadOnlyLoadsOneBook() {
        AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)).use { db ->
            db.history.put(HistoryItem("1", "s", "First", "a", updatedAt = 1))
            db.history.put(HistoryItem("2", "s", "Second", "b", updatedAt = 2))
            db.readLater.put(ReadLaterItem("3", "s", "Later", "c", addedAt = 1))
            db.sources.put(StoredComicSource("s", "Source", "1", "s.js", true, "hash", 1L))
            val hidden = mapOf("history" to "hidden", "readLater" to "hidden")
            val lead = db.loadHomeDashboardSnapshot(AppSettings(homeSectionModes = hidden))
            assertEquals("2", lead.histories.single().comicId)
            assertEquals(2L, lead.historyCount)
            assertEquals(1L, lead.readLaterCount)
            assertEquals(0, lead.readLater.size)
            assertEquals(1L, lead.sourceCount)
            val allHidden = AppSettings(homeSectionModes = hidden + ("continue" to "hidden"))
            assertEquals(0, db.loadHomeDashboardSnapshot(allHidden).histories.size)
        }
    }

    @Test
    fun dashboardCountsComicsRegardlessOfImageStatisticsMode() {
        val benchmark = System.getenv("VENERA_DASHBOARD_BENCHMARK") == "1"
        val count = if (benchmark) 5_000 else 3
        val chapters =
            Json
                .parseToJsonElement(
                    """[{"eid":"1","imageFavorites":[{"page":1},{"page":3}]},{"eid":"2","imageFavorites":[{"page":10}]}]""",
                ).jsonArray
        AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema)).use { db ->
            val settings = AppSettings()
            assertEquals(0L, db.loadHomeDashboardSnapshot(settings).imageFavoriteCount)
            db.database.transaction {
                repeat(count) { i ->
                    db.imageFavorites.put(
                        ImageFavorite(
                            comicId = i.toString(),
                            sourceKey = "demo",
                            title = "Comic $i",
                            author = "Author ${i % 48}",
                            tags = listOf("Tag ${i % 37}", "Series ${i % 21}"),
                            createdAt = i.toLong(),
                            chapters = chapters,
                        ),
                    )
                }
            }
            listOf(0, 1, 2).forEach { type ->
                val snapshot = db.loadHomeDashboardSnapshot(settings.copy(imageFavoritesDisplayType = type))
                assertEquals(count.toLong(), snapshot.imageFavoriteCount)
            }
            if (benchmark) {
                fun measure() =
                    measureTime {
                        assertEquals(count.toLong(), db.loadHomeDashboardSnapshot(settings).imageFavoriteCount)
                    }.inWholeNanoseconds
                repeat(4) { measure() }
                println("Home dashboard ($count image favorites), ns: ${List(9) { measure() }}")
            }
        }
    }
}
