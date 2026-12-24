package com.lings.venera.ui

import coil3.BitmapImage
import coil3.PlatformContext
import coil3.decode.ImageSource
import coil3.request.Options
import coil3.size.Scale
import coil3.size.Size
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okio.FileSystem
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SmoothSkiaImageDecoderTest {
    @Test
    fun downscaledDetailBlendsInsteadOfAliasing() =
        runBlocking {
            // Nearest-neighbour sampling would keep only pure black or pure white from 1px stripes.
            val options = Options(PlatformContext.INSTANCE, size = Size(100, 150), scale = Scale.FILL)
            val source = ImageSource(Buffer().write(stripedPng(width = 800, height = 1_200)), FileSystem.SYSTEM)

            val result = SmoothSkiaImageDecoder(source, options).decode()

            val bitmap = (result.image as BitmapImage).bitmap
            assertEquals(100 to 150, bitmap.width to bitmap.height)
            assertTrue(result.isSampled)
            val red = Color.getR(bitmap.getColor(50, 75))
            assertTrue(red in 64..192, "Expected a blended grey, got red channel $red")
        }

    private fun stripedPng(
        width: Int,
        height: Int,
    ): ByteArray {
        val surface = Surface.makeRasterN32Premul(width, height)
        val black = Paint().apply { color = Color.BLACK }
        surface.canvas.clear(Color.WHITE)
        for (x in 0 until width step 2) {
            surface.canvas.drawRect(Rect.makeXYWH(x.toFloat(), 0F, 1F, height.toFloat()), black)
        }
        return requireNotNull(surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)).bytes
    }
}
