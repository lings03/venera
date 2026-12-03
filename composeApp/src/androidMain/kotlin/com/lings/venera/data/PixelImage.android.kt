package com.lings.venera.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.createBitmap
import java.io.ByteArrayOutputStream

internal actual fun decodePixelImage(image: ByteArray): PixelImage {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(image, 0, image.size, bounds)
    requireValidImageDimensions(bounds.outWidth, bounds.outHeight)

    val bitmap =
        requireNotNull(
            BitmapFactory.decodeByteArray(
                image,
                0,
                image.size,
                BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 },
            ),
        ) { "Could not decode source image" }
    return try {
        requireValidImageDimensions(bitmap.width, bitmap.height)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        PixelImage(bitmap.width, bitmap.height, pixels)
    } finally {
        bitmap.recycle()
    }
}

internal actual fun encodePixelImage(image: PixelImage): ByteArray {
    val bitmap = createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
    return try {
        bitmap.setPixels(image.pixels, 0, image.width, 0, 0, image.width, image.height)
        ByteArrayOutputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "Could not encode source image" }
            output.toByteArray()
        }
    } finally {
        bitmap.recycle()
    }
}
