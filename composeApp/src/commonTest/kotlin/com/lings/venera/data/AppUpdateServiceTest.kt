package com.lings.venera.data

import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.network.NetworkResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

class AppUpdateServiceTest {
    init {
        // Android host tests run without the platform Log implementation.
        AppLogger.mutePlatformOutputForSession()
    }

    @Test
    fun validApiResultDoesNotFetchTheWebPageEvenWhenCurrent() =
        runBlocking {
            var calls = 0
            val service =
                AppUpdateService("2.0.2") { request ->
                    calls++
                    assertEquals(API, request.url)
                    val tag = if (calls == 1) "v2.0.10" else "v2.0.2"
                    response(200, """{"tag_name":"$tag","name":"Release"}""")
                }
            val expected = AppUpdateInfo("2.0.10", "$RELEASES_URL/tag/v2.0.10", "Release")
            assertEquals(AppResult.Success(expected), service.check())
            assertEquals(expected, service.availableUpdate.value)
            assertEquals(AppResult.Success(null), service.check())
            assertNull(service.availableUpdate.value)
            assertEquals(2, calls)
        }

    @Test
    fun rateLimitsUseLatestReleaseRedirectWithoutApiHeaders() =
        runBlocking {
            for (status in listOf(403, 429)) {
                val urls = mutableListOf<String>()
                val service =
                    AppUpdateService("2.0.2") { request ->
                        urls += request.url
                        if (request.url == API) {
                            response(status)
                        } else {
                            assertEquals("text/html", request.headers["Accept"])
                            assertFalse("X-GitHub-Api-Version" in request.headers)
                            response(200, finalUrl = "$RELEASES_URL/tag/v2.1.0")
                        }
                    }
                val expected = AppUpdateInfo("2.1.0", "$RELEASES_URL/tag/v2.1.0")
                assertEquals(AppResult.Success(expected), service.check())
                assertEquals(expected, service.availableUpdate.value)
                assertEquals(listOf(API, "$RELEASES_URL/latest"), urls)
            }
        }

    @Test
    fun networkAndInvalidApiResponsesFallBackToRelativePageMetadata() =
        runBlocking {
            for (invalid in listOf(null, "invalid json", """{"tag_name":"missing"}""")) {
                val service =
                    AppUpdateService("2.0.2") { request ->
                        if (request.url == API) {
                            response(200, invalid ?: error("Connection unavailable"))
                        } else {
                            response(
                                200,
                                """<meta property="og:url" content="/lings03/venera/releases/tag/v2.0.3"><h1>Next</h1>""",
                                "$RELEASES_URL/latest",
                            )
                        }
                    }
                assertEquals(
                    AppResult.Success(AppUpdateInfo("2.0.3", "$RELEASES_URL/tag/v2.0.3", "Next")),
                    service.check(),
                )
            }
        }

    @Test
    fun invalidFallbackDoesNotClearAnEarlierUpdate() =
        runBlocking {
            var page = response(200, finalUrl = "$RELEASES_URL/tag/v2.0.3")
            val service = AppUpdateService("2.0.2") { if (it.url == API) response(429) else page }
            service.check()
            for (failure in listOf(response(503), response(200, "<h1>Login</h1>"), response(200, finalUrl = OTHER))) {
                page = failure
                assertIs<AppResult.Failure>(service.check())
                assertEquals("2.0.3", service.availableUpdate.value?.version)
            }
        }

    @Test
    fun cancellationDoesNotTriggerAnotherRequest() =
        runBlocking {
            var calls = 0
            val service =
                AppUpdateService("2.0.2") {
                    calls++
                    throw CancellationException()
                }
            assertFailsWith<CancellationException> { service.check() }
            assertEquals(1, calls)
        }

    private fun response(status: Int, body: String = "", finalUrl: String? = null) =
        NetworkResponse(status, emptyMap(), body.encodeToByteArray(), finalUrl)

    private companion object {
        const val API = "https://api.github.com/repos/lings03/venera/releases/latest"
        const val OTHER = "https://github.com/other/app/releases/tag/v9.9.9"
    }
}
