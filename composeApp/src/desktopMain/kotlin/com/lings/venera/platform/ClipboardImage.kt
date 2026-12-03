package com.lings.venera.platform

import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO

/** Use the reader's decoder (including WebP), then give AWT an independently owned pixel buffer. */
internal fun decodeClipboardImage(bytes: ByteArray): BufferedImage =
    Image.makeFromEncoded(bytes).use { image ->
        requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { png ->
            ByteArrayInputStream(png.bytes).use { input ->
                requireNotNull(ImageIO.read(input)) { "Could not decode clipboard image" }
            }
        }
    }
