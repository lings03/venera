package com.lings.venera.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.lings.venera.model.ComicKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class SharedElementsTest {
    private val key = ComicKey(id = "comic", sourceKey = "source")

    @Test
    fun defaultKeysRemainCompatibleWithDetailPages() {
        assertEquals("comic-cover:source:comic", comicCoverSharedKey(key))
        assertEquals("comic-title:source:comic", comicTitleSharedKey(key))
    }

    @Test
    fun repeatedCardsCanUseIndependentSectionScopes() {
        val updatesCover = comicCoverSharedKey(key)
        val allCover = comicCoverSharedKey(key, "follow-updates-all")
        val updatesTitle = comicTitleSharedKey(key)
        val allTitle = comicTitleSharedKey(key, "follow-updates-all")

        assertNotEquals(updatesCover, allCover)
        assertNotEquals(updatesTitle, allTitle)
    }

    @Test
    fun coverScaleMatchesBothEndpointsAndInterpolatesBetweenThem() {
        val sourceSize = Size(400F, 300F)
        val destinationSize = Size(200F, 400F)
        val crop = ContentScale.Crop.computeScaleFactor(sourceSize, destinationSize)
        val fit = ContentScale.Fit.computeScaleFactor(sourceSize, destinationSize)

        val detail = interpolatedComicCoverContentScale(0F).computeScaleFactor(sourceSize, destinationSize)
        val midpoint = interpolatedComicCoverContentScale(0.5F).computeScaleFactor(sourceSize, destinationSize)
        val preview = interpolatedComicCoverContentScale(1F).computeScaleFactor(sourceSize, destinationSize)

        assertEquals(crop.scaleX, detail.scaleX, 0.0001F)
        assertEquals(crop.scaleY, detail.scaleY, 0.0001F)
        assertEquals((crop.scaleX + fit.scaleX) / 2F, midpoint.scaleX, 0.0001F)
        assertEquals((crop.scaleY + fit.scaleY) / 2F, midpoint.scaleY, 0.0001F)
        assertEquals(fit.scaleX, preview.scaleX, 0.0001F)
        assertEquals(fit.scaleY, preview.scaleY, 0.0001F)
    }

    @Test
    fun coverCornersMatchDetailAndPreviewEndpoints() {
        assertEquals(16.dp, comicCoverSharedCornerRadius(null))
        assertEquals(16.dp, comicCoverSharedCornerRadius(0F))
        assertEquals(8.dp, comicCoverSharedCornerRadius(0.5F))
        assertEquals(0.dp, comicCoverSharedCornerRadius(1F))
    }
}
