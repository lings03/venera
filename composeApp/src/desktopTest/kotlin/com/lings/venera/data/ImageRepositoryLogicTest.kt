package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.data.db.VeneraDatabase
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ImageRepositoryLogicTest {
    @Test
    fun thumbnailIdentityIncludesTheComicPassedToTheSourceCallback() {
        val keys = listOf(null, "", "a", "b").map { id -> thumbnailCacheKey("source", "1", "cover-key", id) }
        assertEquals(4, keys.toSet().size)
        assertEquals(keys[2], thumbnailCacheKey("source", "1", "cover-key", "a"))
    }

    @Test
    fun cacheMaintenanceGateBatchesByWriteCountOrAccumulatedBytes() =
        runBlocking {
            val gate = CacheMaintenanceBatchGate(writeBatchSize = 3, byteBatchSize = 10L)

            assertFalse(gate.recordWrite(3L))
            assertFalse(gate.recordWrite(3L))
            assertTrue(gate.recordWrite(3L))
            assertFalse(gate.recordWrite(4L))
            assertTrue(gate.recordWrite(6L))
        }

    @Test
    fun cacheAccessTimestampsAreThrottledWithoutIgnoringClockRollback() {
        assertFalse(shouldTouchCacheEntry(lastAccessAt = 1_000L, now = 1_999L, intervalMillis = 1_000L))
        assertTrue(shouldTouchCacheEntry(lastAccessAt = 1_000L, now = 2_000L, intervalMillis = 1_000L))
        assertTrue(shouldTouchCacheEntry(lastAccessAt = 2_000L, now = 1_000L, intervalMillis = 1_000L))
    }

    @Test
    fun touchingACacheEntrySlidesItsExpiryButNeverShortensIt() {
        val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema))
        val cache = database.cache
        val ttl = CACHE_ENTRY_SLIDING_TTL_MILLIS
        cache.put(
            CacheEntry("old", "dir", "a", expiresAt = 1_000L + ttl, type = null, sizeBytes = 5L, lastAccessAt = 1_000L),
        )
        cache.put(
            CacheEntry("far", "dir", "b", expiresAt = 99L * ttl, type = null, sizeBytes = 7L, lastAccessAt = 1_000L),
        )
        cache.touch("old", 5_000L)
        cache.touch("far", 5_000L)
        assertEquals(5_000L + ttl, cache.get("old")?.expiresAt)
        assertEquals(5_000L, cache.get("old")?.lastAccessAt)
        assertEquals(99L * ttl, cache.get("far")?.expiresAt)
        assertEquals(12L, cache.totalSize())
    }
}
