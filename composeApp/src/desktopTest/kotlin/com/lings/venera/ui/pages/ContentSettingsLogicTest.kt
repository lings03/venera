package com.lings.venera.ui.pages

import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class ContentSettingsLogicTest {
    private val choices =
        listOf(
            ContentPageChoice("source-a:0", "Popular", "Source A", "Popular"),
            ContentPageChoice("source-b:0", "Popular", "Source B", "Popular"),
            ContentPageChoice("source-c:0", "Latest", "Source C", "Latest"),
        )

    @Test
    fun enablesEveryAvailablePageWhenNoExplicitSelectionExists() {
        assertEquals(
            listOf("source-a:0", "source-b:0", "source-c:0"),
            selectedContentKeys(emptyList(), choices),
        )
    }

    @Test
    fun keepsAnExplicitEmptySelection() {
        assertEquals(
            emptyList(),
            selectedContentKeys(listOf(JsonPrimitive("__none__")), choices),
        )
        assertEquals(listOf(JsonPrimitive("__none__")), emptyList<String>().toStoredContentList())
    }

    @Test
    fun readsLegacyPageNamesAndKeepsTheConfiguredOrder() {
        assertEquals(
            listOf("source-c:0", "source-a:0", "source-b:0"),
            selectedContentKeys(
                listOf(JsonPrimitive("Latest"), JsonPrimitive("Popular")),
                choices,
            ),
        )
    }

    @Test
    fun storesTheUserDefinedOrderWithoutDuplicates() {
        assertEquals(
            listOf(JsonPrimitive("source-c:0"), JsonPrimitive("source-a:0")),
            listOf("source-c:0", "source-a:0", "source-c:0").toStoredContentList(),
        )
    }
}
