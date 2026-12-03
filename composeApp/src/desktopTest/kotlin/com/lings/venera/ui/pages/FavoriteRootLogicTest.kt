package com.lings.venera.ui.pages

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class FavoriteRootLogicTest {
    @Test
    fun readsCurrentStableLocationKey() {
        assertEquals("local:default", JsonPrimitive("local:default").favoriteLocationKey())
        assertEquals("network:picacg", JsonPrimitive("network:picacg").favoriteLocationKey())
    }

    @Test
    fun readsLegacyFlutterFavoriteSelection() {
        val local =
            buildJsonObject {
                put("name", JsonPrimitive("folder"))
                put("isNetwork", JsonPrimitive(false))
            }
        val network =
            buildJsonObject {
                put("name", JsonPrimitive("ehentai"))
                put("isNetwork", JsonPrimitive(true))
            }

        assertEquals("local:folder", local.favoriteLocationKey())
        assertEquals("network:ehentai", network.favoriteLocationKey())
    }

    @Test
    fun restoresRememberedFolderAfterFoldersLoad() {
        val initialSelection =
            resolveFavoriteLocationSelection(
                currentKey = null,
                rememberedKey = "local:copy",
                availableKeys = listOf("local:all"),
                selectedByUser = false,
            )

        assertEquals("local:all", initialSelection)
        assertEquals(
            "local:copy",
            resolveFavoriteLocationSelection(
                currentKey = initialSelection,
                rememberedKey = "local:copy",
                availableKeys = listOf("local:all", "local:copy"),
                selectedByUser = false,
            ),
        )
    }

    @Test
    fun keepsUserSelectionWhenFoldersLoad() {
        assertEquals(
            "local:all",
            resolveFavoriteLocationSelection(
                currentKey = "local:all",
                rememberedKey = "local:copy",
                availableKeys = listOf("local:all", "local:copy"),
                selectedByUser = true,
            ),
        )
    }
}
