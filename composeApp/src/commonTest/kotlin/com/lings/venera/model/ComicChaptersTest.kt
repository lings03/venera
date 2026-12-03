package com.lings.venera.model

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class ComicChaptersTest {
    @Test
    fun preservesFlatAndGroupedChaptersWhenShapesAreMixed() {
        val chapters =
            ComicChapters.fromJson(
                buildJsonObject {
                    put("flat", JsonPrimitive("Flat chapter"))
                    put(
                        "Group",
                        buildJsonObject {
                            put("grouped", JsonPrimitive("Grouped chapter"))
                        },
                    )
                },
            )

        assertEquals(
            listOf(
                ComicChapters.ChapterGroup(
                    title = "",
                    chapters = listOf(ComicChapter("flat", "Flat chapter")),
                ),
                ComicChapters.ChapterGroup(
                    title = "Group",
                    chapters = listOf(ComicChapter("grouped", "Grouped chapter", "Group")),
                ),
            ),
            chapters?.groups,
        )
    }

    @Test
    fun removesFlatDuplicatesAlreadyPresentInNamedGroups() {
        val chapters =
            ComicChapters.fromJson(
                buildJsonObject {
                    put("shared", JsonPrimitive("Flat chapter"))
                    put(
                        "Group",
                        buildJsonObject {
                            put("shared", JsonPrimitive("Grouped chapter"))
                        },
                    )
                },
            )

        assertEquals(
            listOf(
                ComicChapters.ChapterGroup(
                    title = "Group",
                    chapters = listOf(ComicChapter("shared", "Grouped chapter", "Group")),
                ),
            ),
            chapters?.groups,
        )
    }

    @Test
    fun keepsGroupedChaptersWhenNoFlatEntriesExist() {
        val chapters =
            ComicChapters.fromJson(
                buildJsonObject {
                    put(
                        "Group",
                        buildJsonObject {
                            put("grouped", JsonPrimitive("Grouped chapter"))
                        },
                    )
                },
            )

        assertEquals(listOf(ComicChapter("grouped", "Grouped chapter", "Group")), chapters?.all)
    }
}
