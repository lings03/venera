package com.lings.venera.platform

import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ClipboardImageTest {
    @Test
    fun webpAndPngProduceOwnedClipboardPixelsAfterNativeResourcesClose() {
        for (format in listOf(EncodedImageFormat.WEBP, EncodedImageFormat.PNG)) {
            val encoded =
                Surface.makeRasterN32Premul(8, 6).use { surface ->
                    surface.canvas.clear(0xFFFF0000.toInt())
                    surface.makeImageSnapshot().use { image ->
                        assertNotNull(image.encodeToData(format, 100)).use { it.bytes }
                    }
                }
            val image = decodeClipboardImage(encoded)
            assertEquals(8, image.width)
            assertEquals(6, image.height)
            // The returned AWT image must not reference a disposed Skia bitmap.
            val pixel = image.getRGB(4, 3)
            assertEquals(255, pixel ushr 24)
            assertTrue((pixel shr 16 and 255) >= 253)
            assertTrue((pixel shr 8 and 255) <= 2 && (pixel and 255) <= 2)
        }
    }
}
