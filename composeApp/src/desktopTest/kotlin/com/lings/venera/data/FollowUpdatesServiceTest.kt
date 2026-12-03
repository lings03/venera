package com.lings.venera.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FollowUpdatesServiceTest {
    @Test
    fun recognizesOnlyUnavailableHttpStatusMessages() {
        listOf(
            "HTTP 404 Not Found",
            "HTTP/1.1 410 Gone",
            "Request failed with status code 404",
            "Response status: 410",
            "{\"status\":404,\"message\":\"missing\"}",
            "Error: 404 Not Found",
            "Request failed: 410",
            "404",
            "\u6f2b\u753b\u4e0d\u5b58\u5728\u6216\u5df2\u88ab\u5220\u9664\nat comic.loadInfo",
        ).forEach { message ->
            assertTrue(isUnavailableFollowUpdateFailureMessage(message), message)
        }

        listOf(400, 401, 403, 408, 422, 429, 451, 500, 502, 503, 504).forEach { status ->
            assertFalse(isUnavailableFollowUpdateFailureMessage("HTTP $status"), status.toString())
        }
        listOf(
            "Comic 404 failed to parse",
            "Failed to load https://example.com/comics/404",
            "Parsed 410 items",
            "Temporary network error\nat HTTP 404 handler",
        ).forEach { message ->
            assertFalse(isUnavailableFollowUpdateFailureMessage(message), message)
        }
    }
}
