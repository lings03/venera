package com.lings.venera.data

interface CustomImageProcessor : AutoCloseable {
    suspend fun process(
        image: ByteArray,
        script: String,
        comicId: String,
        chapterId: String,
        page: Int,
        sourceKey: String,
    ): ByteArray

    suspend fun processSourceImage(
        image: ByteArray,
        script: String,
    ): ByteArray
}

internal class PixelImage(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
) {
    init {
        requireValidImageDimensions(width, height)
        require(pixels.size == width * height) { "Pixel data does not match image dimensions" }
    }
}

internal fun requireValidImageDimensions(
    width: Int,
    height: Int,
) {
    require(width > 0 && height > 0) { "Image dimensions must be positive" }
    require(width.toLong() * height <= MAX_SOURCE_IMAGE_PIXELS) { "Image is too large to process safely" }
}

internal expect fun decodePixelImage(image: ByteArray): PixelImage

internal expect fun encodePixelImage(image: PixelImage): ByteArray

internal const val MAX_SOURCE_IMAGE_PIXELS = 24_000_000L
