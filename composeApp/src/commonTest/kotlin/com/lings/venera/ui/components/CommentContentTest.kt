package com.lings.venera.ui.components

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CommentContentTest {
    @Test
    fun parsesFormattingLinksImagesAndEntities() {
        val result =
            parseRichComment(
                "<b>Hello &amp; hi</b><br><a href=\"https://example.com/page\">site" +
                    "<img src='https://example.com/image.png'></a> https://example.org",
                Color.Blue,
            )

        assertEquals("Hello & hi\nsite https://example.org", result.text.text)
        assertEquals("https://example.com/image.png", result.images.single().url)
        assertEquals("https://example.com/page", result.images.single().link)
        assertEquals(2, result.text.getLinkAnnotations(0, result.text.length).size)
        assertTrue(result.text.spanStyles.isNotEmpty())
    }
}
