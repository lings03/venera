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

        assertEquals("path-1", cache.get("first", nowMillis = 10L))
        cache.put("third", "path-3", nowMillis = 10L)

        assertNull(cache.get("second", nowMillis = 10L))
        assertEquals("path-1", cache.get("first", nowMillis = 10L))
        cache.remove("first", expectedValue = "stale")
        assertEquals("path-1", cache.get("first", nowMillis = 10L))
        cache.remove("first", expectedValue = "path-1")
        assertNull(cache.get("first", nowMillis = 10L))
    }

    @Test
    fun expiryClockRollbackAndManualClearInvalidatePaths() {
        val cache = ResolvedImageModelCache(maxSize = 2, ttlMillis = 100L)
        cache.put("expired", "path-1", nowMillis = 0L)
        cache.put("rollback", "path-2", nowMillis = 50L)

        assertNull(cache.get("expired", nowMillis = 101L))
        assertNull(cache.get("rollback", nowMillis = 49L))
        assertNull(cache.get("rollback", nowMillis = 50L))
        cache.put("fresh", "path-3", nowMillis = 100L)
        cache.clear()
        assertNull(cache.get("fresh", nowMillis = 100L))
    }

    @Test
    fun sourceImageAndProcessingIdentitiesRemainIsolated() {
        fun key(
            directory: String = "cache",
            source: String = "source",
            model: String = "https://a.test/1",
            comic: String? = "book",
            chapter: String? = "chapter",
            page: Int = 1,
            version: String = "1",
            variant: String = "disabled",
        ) = imageResolutionKey(directory, source, model, comic, chapter, page, version, variant)

        val distinct =
            setOf(
                key(),
                key(directory = "another"),
                key(source = "other"),
                key(model = "https://b.test/1"),
                key(model = "https://a.test/2"),
                key(comic = "book2"),
                key(chapter = null),
                key(chapter = ""),
                key(page = 2),
                key(version = "2"),
                key(variant = "processed"),
            )
        assertEquals(11, distinct.size)
    }
}
