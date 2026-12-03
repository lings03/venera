package com.lings.venera.data

import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

internal actual fun decodePixelImage(image: ByteArray): PixelImage {
    val decoded =
        ByteArrayInputStream(image).use { bytes ->
            ImageIO.createImageInputStream(bytes).use { input ->
                val readers = ImageIO.getImageReaders(input)
                require(readers.hasNext()) { "Could not decode source image" }
                val reader = readers.next()
                try {
                    reader.input = input
                    requireValidImageDimensions(reader.getWidth(0), reader.getHeight(0))
                    reader.read(0)
                } finally {
                    reader.dispose()
                }
            }
        }
    return PixelImage(
        width = decoded.width,
        height = decoded.height,
        pixels = decoded.getRGB(0, 0, decoded.width, decoded.height, null, 0, decoded.width),
    )
}

internal actual fun encodePixelImage(image: PixelImage): ByteArray {
    val output = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB)
    output.setRGB(0, 0, image.width, image.height, image.pixels, 0, image.width)
    return ByteArrayOutputStream().use { bytes ->
        check(ImageIO.write(output, "png", bytes)) { "Could not encode source image" }
        bytes.toByteArray()
    }
}
