package com.lings.venera.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ContentLinkHandlerTest {
    @Test
    fun notificationLinkReturnsToFollowUpdatesWithoutStartingAnotherCheck() {
        assertEquals(AppRoute.FollowUpdates, parseContentRoute("venera://follow-updates"))
    }

    @Test
    fun parsesEmbeddedComicAndSearchLinks() {
        val details = parseContentRoute("Shared title\nvenera://comic?id=42&source=test&title=Comic")
        val search = parseContentRoute("venera://search/keyword?source=test")

        assertEquals(
            AppRoute.Details(
                com.lings.venera.model.Comic(
                    id = "42",
                    sourceKey = "test",
                    title = "Comic",
                    cover = "",
                ),
            ),
            details,
        )
        assertEquals(AppRoute.Search(sourceKey = "test", initialQuery = "keyword"), search)
    }

    @Test
    fun rejectsIncompleteOrUnrelatedLinks() {
        assertNull(parseContentRoute("venera://comic?id=42"))
        assertNull(parseContentRoute("https://example.com"))
        assertNull(parseContentRoute(""))
    }
}
