package com.lings.venera.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ImageLoadingConfigTest {
    @Test
    fun binaryBodiesUseContentEqualityWhileMetadataRemainsSignificant() {
        val first = ImageLoadingConfig("https://example.com/image", bodyBytes = byteArrayOf(1, 2))
        val second = first.copy(bodyBytes = byteArrayOf(1, 2))

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
        assertEquals(1, setOf(first, second).size)
        assertNotEquals(first, first.copy(bodyBytes = byteArrayOf(2, 1)))
        assertNotEquals(first, first.copy(url = "https://example.org/image"))
        assertNotEquals(first, first.copy(method = "POST"))
        assertNotEquals(first, first.copy(headers = mapOf("Accept" to "image/png")))
        assertNotEquals(first, first.copy(body = "text"))
        assertNotEquals(first, first.copy(cacheKey = "cached"))
        assertNotEquals(first, first.copy(timeoutMillis = 1000))
        assertNotEquals(first, first.copy(responseCallbackId = "response"))
        assertNotEquals(first, first.copy(loadFailedCallbackId = "failure"))
        assertNotEquals(first, first.copy(modifyImageScript = "modify"))
    }

    @Test
    fun absentAndEmptyBinaryBodiesAreDistinct() {
        val config = ImageLoadingConfig("https://example.com/image")

        assertEquals(config, config.copy())
        assertEquals(config.hashCode(), config.copy().hashCode())
        assertNotEquals(config, config.copy(bodyBytes = byteArrayOf()))
    }
}
