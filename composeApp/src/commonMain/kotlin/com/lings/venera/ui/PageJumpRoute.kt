package com.lings.venera.ui

import com.lings.venera.model.Comic
import com.lings.venera.model.PageJumpTarget
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal fun PageJumpTarget.toAppRoute(): AppRoute? {
    val attributes = attributes
    return when (page.lowercase()) {
        "search", "searchpage" -> {
            AppRoute.Search(
                sourceKey = sourceKey,
                initialQuery = attributes.primitive("text", "keyword", "query", "tag"),
                initialOptions = attributes.stringList("options"),
            )
        }

        "category", "categorycomics", "categorycomicspage" -> {
            val category = attributes.primitive("category", "target", "keyword")
            category.takeIf(String::isNotBlank)?.let {
                AppRoute.CategoryComics(
                    sourceKey = sourceKey,
                    category = category,
                    parameter = attributes.primitive("param", "parameter").ifBlank { null },
                    title = attributes.primitive("title").ifBlank { category },
                    initialOptions = attributes.stringList("options"),
                )
            }
        }

        "comic", "details", "comicdetailspage" -> {
            val id = attributes.primitive("id", "comicId")
            id.takeIf(String::isNotBlank)?.let {
                AppRoute.Details(
                    Comic(
                        id = id,
                        sourceKey = sourceKey,
                        title = attributes.primitive("title").ifBlank { id },
                        cover = attributes.primitive("cover"),
                        subtitle = attributes.primitive("subtitle"),
                    ),
                )
            }
        }

        "ranking" -> {
            AppRoute.Ranking(sourceKey)
        }

        "categories" -> {
            AppRoute.Categories(sourceKey)
        }

        else -> {
            null
        }
    }
}

private fun JsonObject.primitive(vararg keys: String): String =
    keys.firstNotNullOfOrNull { key -> (this[key] as? JsonPrimitive)?.contentOrNull }.orEmpty()

private fun JsonObject.stringList(key: String): List<String> =
    (this[key] as? JsonArray)
        ?.mapNotNull { element -> (element as? JsonPrimitive)?.contentOrNull }
        .orEmpty()
