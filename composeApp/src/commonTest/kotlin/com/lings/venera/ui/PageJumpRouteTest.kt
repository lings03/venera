package com.lings.venera.ui

import com.lings.venera.model.PageJumpTarget
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PageJumpRouteTest {
    @Test
    fun preservesSearchOptions() {
        val target =
            PageJumpTarget(
                sourceKey = "source",
                page = "search",
                attributes =
                    buildJsonObject {
                        put("text", JsonPrimitive("artist:name"))
                        put("options", JsonArray(listOf(JsonPrimitive("popular"), JsonPrimitive("all"))))
                    },
            )

        assertEquals(
            AppRoute.Search("source", "artist:name", listOf("popular", "all")),
            target.toAppRoute(),
        )
    }

    @Test
    fun supportsLegacyCategoryAttributesAndOptions() {
        val target =
            PageJumpTarget(
                sourceKey = "source",
                page = "category",
                attributes =
                    buildJsonObject {
                        put("keyword", JsonPrimitive("doujinshi"))
                        put("param", JsonPrimitive("english"))
                        put("options", JsonArray(listOf(JsonPrimitive("newest"))))
                    },
            )

        assertEquals(
            AppRoute.CategoryComics(
                sourceKey = "source",
                category = "doujinshi",
                parameter = "english",
                initialOptions = listOf("newest"),
            ),
            target.toAppRoute(),
        )
    }

    @Test
    fun rejectsCategoryWithoutAName() {
        assertNull(PageJumpTarget("source", "category").toAppRoute())
    }
}
