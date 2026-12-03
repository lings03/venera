package com.lings.venera.ui.pages

import com.lings.venera.model.NetworkFavoriteFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NetworkFavoritesLogicTest {
    @Test
    fun allFavoritesFolderUsesDescriptorIdAndAppearsOnce() {
        val options =
            networkFavoriteFolderOptions(
                folders =
                    listOf(
                        NetworkFavoriteFolder(id = "0", name = "Main"),
                        NetworkFavoriteFolder(id = "-1", name = "Source-provided all"),
                    ),
                allFavoritesId = "-1",
                allLabel = "All",
            )

        assertEquals(listOf("-1", "0"), options.map(NetworkFavoriteFolder::id))
        assertEquals("All", options.first().name)
    }

    @Test
    fun sourceWithoutAllFavoritesIdGetsNoSyntheticFolder() {
        val options =
            networkFavoriteFolderOptions(
                folders = listOf(NetworkFavoriteFolder(id = "0", name = "Main")),
                allFavoritesId = null,
                allLabel = "All",
            )

        assertEquals(listOf("0"), options.map(NetworkFavoriteFolder::id))
    }

    @Test
    fun selectionPrefersAllFavoritesIdThenFirstRealFolder() {
        val folders = listOf(NetworkFavoriteFolder(id = "0", name = "Main"))

        assertEquals(
            "-1",
            resolveNetworkFavoriteFolderSelection(
                currentFolderId = null,
                folders = folders,
                allFavoritesId = "-1",
            ),
        )
        assertEquals(
            "0",
            resolveNetworkFavoriteFolderSelection(
                currentFolderId = "missing",
                folders = folders,
                allFavoritesId = null,
            ),
        )
        assertNull(
            resolveNetworkFavoriteFolderSelection(
                currentFolderId = null,
                folders = emptyList(),
                allFavoritesId = null,
            ),
        )
    }
}
