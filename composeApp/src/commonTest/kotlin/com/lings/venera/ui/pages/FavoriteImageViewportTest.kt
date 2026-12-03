package com.lings.venera.ui.pages

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals

class FavoriteImageViewportTest {
    @Test
    fun zoomedImageCannotBeDraggedPastItsEdges() {
        assertEquals(
            Offset(150F, -300F),
            clampFavoriteImageOffset(Offset(900F, -900F), IntSize(300, 600), 2F),
        )
    }

    @Test
    fun fittingPortraitImageStaysCenteredOnTheShortAxis() {
        assertEquals(
            Offset(0F, 500F),
            clampFavoriteImageOffset(Offset(900F, 900F), IntSize(1000, 1000), 2F, IntSize(400, 800)),
        )
    }

    @Test
    fun fittingLandscapeImageStaysCenteredOnTheShortAxis() {
        assertEquals(
            Offset(-500F, 0F),
            clampFavoriteImageOffset(Offset(-900F, 900F), IntSize(1000, 1000), 2F, IntSize(800, 400)),
        )
    }

    @Test
    fun zoomingOutResetsTranslation() {
        assertEquals(Offset.Zero, clampFavoriteImageOffset(Offset(120F, -80F), IntSize(300, 600), 1F))
        assertEquals(Offset.Zero, clampFavoriteImageOffset(Offset(120F, -80F), IntSize.Zero, 2F))
    }

    @Test
    fun validPanningIsPreservedAndInvalidGesturesAreIgnored() {
        assertEquals(
            Offset(50F, -80F),
            clampFavoriteImageOffset(Offset(50F, -80F), IntSize(300, 600), 2F),
        )
        assertEquals(
            Offset.Zero,
            clampFavoriteImageOffset(Offset(Float.NaN, Float.POSITIVE_INFINITY), IntSize(300, 600), 2F),
        )
        assertEquals(
            Offset.Zero,
            clampFavoriteImageOffset(Offset(50F, -80F), IntSize(300, 600), Float.NaN),
        )
    }
}
