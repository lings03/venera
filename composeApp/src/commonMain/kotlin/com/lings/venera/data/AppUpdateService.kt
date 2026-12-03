package com.lings.venera.data

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.core.compareVersionStrings
import com.lings.venera.network.NetworkClient
import com.lings.venera.network.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class AppUpdateInfo(
    val version: String,
    val releaseUrl: String,
    val name: String? = null,
)

class AppUpdateService(
    private val networkClient: NetworkClient,
    private val currentVersion: String,
) {
    private val mutableAvailableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = mutableAvailableUpdate.asStateFlow()

    suspend fun check(): AppResult<AppUpdateInfo?> =
        runCatching {
            val response =
                networkClient.request(
                    NetworkRequest(
                        url = LATEST_RELEASE_API,
                        headers =
                            mapOf(
                                "Accept" to "application/vnd.github+json",
                                "X-GitHub-Api-Version" to "2022-11-28",
                            ),
                    ),
                )
            require(response.status in 200..299) { "Update check failed (HTTP ${response.status})" }
            val root = AppJson.parseToJsonElement(response.body.decodeToString()) as JsonObject
            val version =
                root
                    .string("tag_name")
                    .trim()
                    .removePrefix("v")
                    .removePrefix("V")
            require(version.isNotBlank()) { "The latest release does not contain a version" }
            val releaseUrl = root.string("html_url").ifBlank { RELEASES_URL }
            val update =
                AppUpdateInfo(
                    version = version,
                    releaseUrl = releaseUrl,
                    name = root.string("name").takeIf(String::isNotBlank),
                ).takeIf { compareVersionStrings(it.version, currentVersion) > 0 }
            mutableAvailableUpdate.value = update
            update
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { throwable ->
                AppLogger.warning("AppUpdate", "Failed to check for application updates", throwable)
                AppResult.Failure(throwable.message ?: "Update check failed", throwable)
            },
        )
}

private fun JsonObject.string(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

const val APP_SOURCE_URL = "https://github.com/lings03/venera"
const val RELEASES_URL = "$APP_SOURCE_URL/releases"
private const val LATEST_RELEASE_API = "https://api.github.com/repos/lings03/venera/releases/latest"
