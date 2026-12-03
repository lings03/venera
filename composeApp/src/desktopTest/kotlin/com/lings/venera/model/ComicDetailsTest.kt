package com.lings.venera.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ComicDetailsTest {
    @Test
    fun resolvesCompatibleAuthorAndUpdateTimeNamespaces() {
        val details =
            ComicDetails(
                comicId = "comic",
                sourceKey = "source",
                title = "Title",
                cover = "cover",
                tags =
                    mapOf(
                        "\u753b\u5e08" to listOf("Artist"),
                        "\u6700\u5f8c\u66f4\u65b0" to listOf("2026-07-11 12:34:56"),
                    ),
            )

        assertEquals("Artist", details.firstAuthor())
        assertEquals("2026-07-11", details.findUpdateTime())
    }

    @Test
    fun rejectsInvalidExplicitUpdateTime() {
        val details =
            ComicDetails(
                comicId = "comic",
                sourceKey = "source",
                title = "Title",
                cover = "cover",
                updateTime = "not-a-date",
                tags = mapOf("update" to listOf("2026-07-11")),
            )

        assertNull(details.findUpdateTime())
    }

    @Test
    fun rejectsImpossibleCalendarDate() {
        val details =
            ComicDetails(
                comicId = "comic",
                sourceKey = "source",
                title = "Title",
                cover = "cover",
                updateTime = "2025-02-29",
            )

        assertNull(details.findUpdateTime())
        assertEquals("2024-02-29", "2024-2-29".normalizedComicUpdateDate())
    }
}
