package com.lings.venera.ui.components

import com.lings.venera.model.Comic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComicBlockCandidatesTest {
    @Test
    fun splitsTitleWithoutBreakingBracketedNames() {
        val comic =
            Comic(
                id = "comic",
                sourceKey = "source",
                title = "[Circle, Team] Main Title, Alt (Edition)",
                cover = "cover",
                subtitle = "Subtitle",
                tags = listOf("artist:Author", "genre:Action"),
            )

        assertEquals(
            listOf("Circle, Team", "Main Title", "Alt", "Edition", "Subtitle", "artist:Author", "genre:Action"),
            comicBlockCandidates(comic),
        )
    }

    @Test
    fun matchesBlockedWordsAcrossAllVisibleMetadata() {
        val comic =
            Comic(
                id = "comic",
                sourceKey = "source",
                title = "Title",
                cover = "cover",
                subtitle = "Subtitle",
                description = "Hidden release group",
                tags = listOf("genre:Action"),
            )

        assertTrue(comic.isBlockedBy(listOf("RELEASE")))
        assertTrue(comic.isBlockedBy(listOf("action")))
        assertFalse(comic.isBlockedBy(listOf("romance")))
    }
}
