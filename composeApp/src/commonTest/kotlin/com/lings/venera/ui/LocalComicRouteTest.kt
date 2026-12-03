package com.lings.venera.ui

import com.lings.venera.model.Comic
import com.lings.venera.model.LocalComic
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

class LocalComicRouteTest {
    @Test
    fun importedComicOpensMatchingLocalDetailsWithCurrentMetadata() {
        val comic = comic()
        val local = localComic().copy(title = "Updated local title")
        val lookups = mutableListOf<Pair<String, String>>()

        val route =
            AppRoute.Details(comic).resolveLocalComicDetails { id, sourceKey ->
                lookups += id to sourceKey
                local
            }

        assertEquals(listOf(comic.id to comic.sourceKey), lookups)
        assertEquals(AppRoute.LocalDetails(local), route)
    }

    @Test
    fun missingImportedComicReturnsToLocalLibrary() {
        val route = AppRoute.Details(comic()).resolveLocalComicDetails { _, _ -> null }

        assertSame(AppRoute.LocalComics, route)
    }

    @Test
    fun localRecordForDifferentComicReturnsToLocalLibrary() {
        val route =
            AppRoute.Details(comic()).resolveLocalComicDetails { _, _ ->
                localComic().copy(comicId = "other-comic")
            }

        assertSame(AppRoute.LocalComics, route)
    }

    @Test
    fun localRecordForDifferentSourceReturnsToLocalLibrary() {
        val route =
            AppRoute.Details(comic()).resolveLocalComicDetails { _, _ ->
                localComic().copy(sourceKey = "remote-source")
            }

        assertSame(AppRoute.LocalComics, route)
    }

    @Test
    fun networkComicStillOpensSourceDetailsWhenDownloaded() {
        val requested = AppRoute.Details(comic().copy(sourceKey = "remote-source"))
        var lookedUpLocalComic = false

        val route =
            requested.resolveLocalComicDetails { _, _ ->
                lookedUpLocalComic = true
                localComic().copy(sourceKey = "remote-source")
            }

        assertSame(requested, route)
        assertFalse(lookedUpLocalComic)
    }

    @Test
    fun existingLocalRoutesRetainTheirReaderAndShelfBehavior() {
        val local = localComic()
        val requestedRoutes =
            listOf(
                AppRoute.LocalDetails(local),
                AppRoute.LocalReader(local, chapterId = "chapter-2", initialPage = 3),
                AppRoute.LocalComics,
                AppRoute.History,
            )

        requestedRoutes.forEach { requested ->
            val route = requested.resolveLocalComicDetails { _, _ -> error("No local lookup expected") }
            assertSame(requested, route)
        }
    }

    private fun comic() =
        Comic(
            id = "imported-comic",
            sourceKey = "local",
            title = "Imported comic",
            cover = "cover.jpg",
        )

    private fun localComic() =
        LocalComic(
            comicId = "imported-comic",
            title = "Imported comic",
            subtitle = "",
            tags = emptyList(),
            directory = "imported-comic",
            chapters = JsonObject(emptyMap()),
            cover = "cover.jpg",
            comicType = 0,
            downloadedChapters = emptyList(),
            createdAt = 0L,
        )
}
