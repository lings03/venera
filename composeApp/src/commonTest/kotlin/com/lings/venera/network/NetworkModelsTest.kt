package com.lings.venera.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class NetworkModelsTest {
    @Test
    fun requestsWithIndependentBodiesCompareByContent() {
        val first = NetworkRequest("https://example.com", body = byteArrayOf(1, 2))
        val second = first.copy(body = byteArrayOf(1, 2))

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
        assertEquals(1, setOf(first, second).size)
        assertNotEquals(first, first.copy(body = byteArrayOf(1, 3)))
        assertNotEquals(first, first.copy(method = "POST"))
        assertNotEquals(first, first.copy(headers = mapOf("Accept" to "application/json")))
        assertNotEquals(first, first.copy(textBody = "text"))
        assertNotEquals(first, first.copy(timeoutMillis = 1000))
        assertNotEquals(first, first.copy(isWebDav = true))
        assertNotEquals(first, first.copy(url = "https://example.org"))
    }

    @Test
    fun absentAndEmptyRequestBodiesAreDistinct() {
        val request = NetworkRequest("https://example.com")

        assertEquals(request, request.copy())
        assertEquals(request.hashCode(), request.copy().hashCode())
        assertNotEquals(request, request.copy(body = byteArrayOf()))
    }

    @Test
    fun responsesWithIndependentBodiesCompareByContent() {
        val first = NetworkResponse(200, emptyMap(), byteArrayOf(1, 2))
        val second = first.copy(body = byteArrayOf(1, 2))

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
        assertEquals(1, setOf(first, second).size)
        assertNotEquals(first, first.copy(body = byteArrayOf(1, 3)))
        assertNotEquals(first, first.copy(status = 201))
        assertNotEquals(first, first.copy(finalUrl = "https://example.com/tag/v2.0.3"))
        assertNotEquals(first, first.copy(headers = mapOf("Content-Type" to "application/json")))
    }
}
