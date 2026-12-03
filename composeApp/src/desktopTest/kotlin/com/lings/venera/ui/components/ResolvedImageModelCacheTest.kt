package com.lings.venera.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ResolvedImageModelCacheTest {
    @Test
    fun entriesUseAccessOrderedLruAndExpectedValueRemoval() {
        val cache = ResolvedImageModelCache(maxSize = 2, ttlMillis = 100L)
        cache.put("first", "path-1", nowMillis = 0L)
        cache.put("second", "path-2", nowMillis = 0L)

        assertEquals("path-1", cache.get("first", nowMillis = 10L) { true })
        cache.put("third", "path-3", nowMillis = 10L)

        assertNull(cache.get("second", nowMillis = 10L) { true })
        assertEquals("path-1", cache.get("first", nowMillis = 10L) { true })
        cache.remove("first", expectedValue = "stale")
        assertEquals("path-1", cache.get("first", nowMillis = 10L) { true })
        cache.remove("first", expectedValue = "path-1")
        assertNull(cache.get("first", nowMillis = 10L) { true })
    }

    @Test
    fun expiredOrMissingPathsAreInvalidated() {
        val cache = ResolvedImageModelCache(maxSize = 2, ttlMillis = 100L)
        cache.put("expired", "path-1", nowMillis = 0L)
        cache.put("missing", "path-2", nowMillis = 50L)

        assertNull(cache.get("expired", nowMillis = 101L) { true })
        assertNull(cache.get("missing", nowMillis = 60L) { false })
        assertNull(cache.get("missing", nowMillis = 60L) { true })
    }
}
