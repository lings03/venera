package com.lings.venera.data

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.compareVersionStrings
import com.lings.venera.core.string
import com.lings.venera.network.NetworkClient
import com.lings.venera.network.NetworkRequest
import com.lings.venera.network.NetworkResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject
import org.jsoup.Jsoup

data class AppUpdateInfo(
    val version: String,
    val releaseUrl: String,
    val name: String? = null,
)

class AppUpdateService internal constructor(
    private val currentVersion: String,
    private val request: suspend (NetworkRequest) -> NetworkResponse,
) {
    constructor(networkClient: NetworkClient, currentVersion: String) : this(currentVersion, networkClient::request)

    private val mutableAvailableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = mutableAvailableUpdate.asStateFlow()

    suspend fun check(): AppResult<AppUpdateInfo?> =
        try {
            val latest = latestRelease()
            val update = latest.takeIf { compareVersionStrings(it.version, currentVersion) > 0 }
            mutableAvailableUpdate.value = update
            AppResult.Success(update)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLogger.warning("AppUpdate", "Failed to check for application updates", failure)
            AppResult.Failure(failure.message ?: "Update check failed", failure)
        }

    private suspend fun latestRelease(): AppUpdateInfo =
        try {
            fromApi()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppLogger.info("AppUpdate", "Using the GitHub release page: ${failure.message}")
            fromReleasePage()
        }

    private suspend fun fromApi(): AppUpdateInfo {
        val response =
            request(
                NetworkRequest(
                    url = LATEST_RELEASE_API,
                    headers =
                        mapOf(
                            "Accept" to "application/vnd.github+json",
                            "X-GitHub-Api-Version" to "2022-11-28",
                        ),
                    timeoutMillis = UPDATE_TIMEOUT_MILLIS,
                ),
            )
        require(response.status in 200..299) { "GitHub API returned HTTP ${response.status}" }
        val root = AppJson.parseToJsonElement(response.body.decodeToString()).jsonObject
        return updateInfo(root.string("tag_name").orEmpty().trim(), root.string("name"))
    }

    private suspend fun fromReleasePage(): AppUpdateInfo {
        val response =
            request(
                NetworkRequest(
                    url = LATEST_RELEASE_PAGE,
                    headers = mapOf("Accept" to "text/html"),
                    timeoutMillis = UPDATE_TIMEOUT_MILLIS,
                ),
            )
        require(response.status in 200..299) { "Release page returned HTTP ${response.status}" }
        // A normal redirect contains the tag already. Some proxies return the page at /latest.
        val target = response.finalUrl
        if (target != null && target != LATEST_RELEASE_PAGE) return updateInfo(target.releaseTag())
        return withContext(Dispatchers.Default) {
            val page = Jsoup.parse(response.body.decodeToString(), LATEST_RELEASE_PAGE)
            val url =
                page.selectFirst("meta[property=og:url]")?.absUrl("content")
                    ?: page.selectFirst("link[rel=canonical]")?.absUrl("href")
            updateInfo(url.orEmpty().releaseTag(), page.selectFirst("h1")?.text())
        }
    }

    private fun String.releaseTag(): String {
        require(startsWith(TAG_PREFIX)) { "Unexpected GitHub release URL" }
        return removePrefix(TAG_PREFIX).substringBefore('?').substringBefore('#')
    }

    private fun updateInfo(tag: String, name: String? = null): AppUpdateInfo {
        require(RELEASE_TAG.matches(tag)) { "The latest release does not contain a valid version" }
        return AppUpdateInfo(
            version = tag.removePrefix("v").removePrefix("V"),
            releaseUrl = "$TAG_PREFIX$tag",
            name = name?.takeIf(String::isNotBlank),
        )
    }
}

private const val APP_REPOSITORY = "lings03/venera"
const val APP_SOURCE_URL = "https://github.com/$APP_REPOSITORY"
const val RELEASES_URL = "$APP_SOURCE_URL/releases"
private const val TAG_PREFIX = "$RELEASES_URL/tag/"
private const val LATEST_RELEASE_PAGE = "$RELEASES_URL/latest"
private const val LATEST_RELEASE_API = "https://api.github.com/repos/$APP_REPOSITORY/releases/latest"
private const val UPDATE_TIMEOUT_MILLIS = 15_000L
private val RELEASE_TAG = Regex("""[vV]?\d+(?:\.\d+)+(?:-[0-9A-Za-z.-]+)?(?:\+[0-9A-Za-z.-]+)?""")
