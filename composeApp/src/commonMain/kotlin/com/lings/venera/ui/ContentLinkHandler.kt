package com.lings.venera.ui

import com.lings.venera.AppContainer
import com.lings.venera.core.AppResult
import com.lings.venera.model.Comic
import io.ktor.http.Url

suspend fun handleContentLink(
    container: AppContainer,
    value: String,
    navigate: (AppRoute) -> Unit,
) {
    val link = value.trim()
    if (link.isEmpty()) return
    parseContentRoute(link)?.let { route ->
        navigate(route)
        return
    }
    if (link.startsWith("http://", ignoreCase = true) || link.startsWith("https://", ignoreCase = true)) {
        val sourceKey =
            when (val result = container.sourceService.resolveLink(link)) {
                is AppResult.Success -> result.value
                is AppResult.Failure -> null
            }
        if (sourceKey != null) {
            navigate(
                AppRoute.Details(
                    Comic(
                        id = sourceKey.id,
                        sourceKey = sourceKey.sourceKey,
                        title = sourceKey.id,
                        cover = "",
                    ),
                ),
            )
            return
        }
    }
    container.platformServices.openUrl(link)
}

internal fun parseContentRoute(value: String): AppRoute? {
    val normalized = VENERA_LINK_PATTERN.find(value)?.value ?: value.trim()
    val url = runCatching { Url(normalized) }.getOrNull() ?: return null
    if (!url.protocol.name.equals("venera", ignoreCase = true)) return null
    return when (url.host.lowercase()) {
        "follow-updates" -> {
            AppRoute.FollowUpdates
        }

        "search" -> {
            AppRoute.Search(
                sourceKey = url.parameters["source"] ?: url.parameters["sourceKey"],
                initialQuery =
                    url.parameters["keyword"]
                        ?: url.parameters["query"]
                        ?: url.parameters["q"]
                        ?: url.encodedPath.trim('/'),
            )
        }

        "comic", "details" -> {
            val sourceKey = url.parameters["source"] ?: url.parameters["sourceKey"] ?: return null
            val comicId = url.parameters["id"] ?: return null
            AppRoute.Details(
                Comic(
                    id = comicId,
                    sourceKey = sourceKey,
                    title = url.parameters["title"] ?: comicId,
                    cover = url.parameters["cover"].orEmpty(),
                ),
            )
        }

        "c" -> {
            val parts =
                url.encodedPath
                    .trim('/')
                    .split('/')
                    .filter(String::isNotBlank)
            if (parts.size < 2) return null
            AppRoute.Details(
                Comic(
                    id = parts[1],
                    sourceKey = parts[0],
                    title = url.parameters["title"] ?: parts[1],
                    cover = url.parameters["cover"].orEmpty(),
                ),
            )
        }

        else -> {
            null
        }
    }
}

internal val VENERA_LINK_PATTERN = Regex("venera://\\S+", RegexOption.IGNORE_CASE)
