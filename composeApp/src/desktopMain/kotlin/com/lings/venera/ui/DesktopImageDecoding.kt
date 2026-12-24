package com.lings.venera.ui

import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.DecodeUtils
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.request.maxBitmapSize
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.isOriginal
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

/** Must run before the first image request creates Coil's default loader. */
fun installDesktopImageLoader() {
    SingletonImageLoader.setSafe { context ->
        ImageLoader
            .Builder(context)
            .components { add(SmoothSkiaImageDecoder.Factory()) }
            .build()
    }
}

/**
 * Coil's desktop decoder shrinks images to their display size with nearest-neighbour sampling,
 * which leaves covers jagged. This one keeps Coil's sizing and filters through mipmaps instead.
 */
internal class SmoothSkiaImageDecoder(
    private val source: ImageSource,
    private val options: Options,
) : Decoder {
    override suspend fun decode(): DecodeResult {
        val bytes = source.source().use { it.readByteArray() }
        return Image.makeFromEncoded(bytes).use { image ->
            val bitmap = image.toBitmap(options)
            bitmap.setImmutable()
            DecodeResult(
                image = bitmap.asImage(),
                isSampled = bitmap.width < image.width || bitmap.height < image.height,
            )
        }
    }

    class Factory : Decoder.Factory {
        override fun create(
            result: SourceFetchResult,
            options: Options,
            imageLoader: ImageLoader,
        ): Decoder = SmoothSkiaImageDecoder(result.source, options)
    }
}

internal fun Image.toBitmap(options: Options): Bitmap {
    val srcWidth = width
    val srcHeight = height
    val maxSize = options.maxBitmapSize
    val original = options.size.isOriginal
    val targetWidth = (if (original) srcWidth else options.size.width.toPx(options.scale)).limitedBy(maxSize.width)
    val targetHeight = (if (original) srcHeight else options.size.height.toPx(options.scale)).limitedBy(maxSize.height)
    var multiplier =
        DecodeUtils.computeSizeMultiplier(srcWidth, srcHeight, targetWidth, targetHeight, options.scale, maxSize)
    if (options.precision == Precision.INEXACT) multiplier = multiplier.coerceAtMost(1.0)
    val dstWidth = (multiplier * srcWidth).toInt().coerceAtLeast(1)
    val dstHeight = (multiplier * srcHeight).toInt().coerceAtLeast(1)
    val sampling =
        when {
            dstWidth < srcWidth || dstHeight < srcHeight -> FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)
            dstWidth > srcWidth || dstHeight > srcHeight -> SamplingMode.MITCHELL
            else -> SamplingMode.DEFAULT
        }
    val bitmap = Bitmap()
    bitmap.allocN32Pixels(dstWidth, dstHeight)
    Canvas(bitmap).use { canvas ->
        canvas.drawImageRect(
            this,
            Rect.makeWH(srcWidth.toFloat(), srcHeight.toFloat()),
            Rect.makeWH(dstWidth.toFloat(), dstHeight.toFloat()),
            sampling,
            null,
            true,
        )
    }
    return bitmap
}

// Coil's convention: an undefined side never limits a FILL and always fits a FIT.
private fun Dimension.toPx(scale: Scale): Int =
    when (this) {
        is Dimension.Pixels -> px
        Dimension.Undefined -> if (scale == Scale.FILL) Int.MIN_VALUE else Int.MAX_VALUE
    }

private fun Int.limitedBy(max: Dimension): Int =
    if (max is Dimension.Pixels && this != Int.MIN_VALUE && this != Int.MAX_VALUE) coerceAtMost(max.px) else this
