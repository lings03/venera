package com.lings.venera.data

import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use

internal data class ImageDimensions(
    val width: Int,
    val height: Int,
)

/** Reads the pixel size from an image header, without decoding. Returns null for unknown formats. */
internal fun readImageDimensions(bytes: ByteArray): ImageDimensions? =
    runCatching {
        when (detectImageFormat(bytes)) {
            ImageFormat.Png -> {
                if (bytes.size < 24) null else ImageDimensions(bytes.u32be(16).toInt(), bytes.u32be(20).toInt())
            }

            ImageFormat.Gif -> {
                if (bytes.size < 10) null else ImageDimensions(bytes.u16le(6), bytes.u16le(8))
            }

            ImageFormat.Bmp -> {
                if (bytes.size < 26) {
                    null
                } else {
                    ImageDimensions(bytes.u32le(18).toInt(), kotlin.math.abs(bytes.u32le(22).toInt()))
                }
            }

            ImageFormat.Webp -> {
                webpDimensions(bytes)
            }

            ImageFormat.Jpeg -> {
                jpegDimensions(bytes)
            }

            else -> {
                null
            }
        }
    }.getOrNull()?.takeIf { it.width > 0 && it.height > 0 }

internal fun FileSystem.readImageDimensions(path: Path): ImageDimensions? {
    val size = metadataOrNull(path)?.size ?: return null
    if (size <= 0L) return null
    val head = source(path).buffer().use { source -> source.readByteArray(minOf(size, IMAGE_DIMENSION_PROBE_BYTES)) }
    return readImageDimensions(head)
}

private fun webpDimensions(bytes: ByteArray): ImageDimensions? {
    if (bytes.size < 30) return null
    val chunk = bytes.decodeToString(12, 16)
    return when (chunk) {
        "VP8 " -> {
            ImageDimensions(bytes.u16le(26) and 0x3FFF, bytes.u16le(28) and 0x3FFF)
        }

        "VP8L" -> {
            val bits = bytes.u32le(21)
            ImageDimensions(((bits and 0x3FFF) + 1).toInt(), (((bits shr 14) and 0x3FFF) + 1).toInt())
        }

        "VP8X" -> {
            ImageDimensions(bytes.u24le(24) + 1, bytes.u24le(27) + 1)
        }

        else -> {
            null
        }
    }
}

private fun jpegDimensions(bytes: ByteArray): ImageDimensions? {
    var offset = 2
    while (offset + 4 <= bytes.size) {
        if (bytes[offset].toInt() and 0xFF != 0xFF) return null
        val marker = bytes[offset + 1].toInt() and 0xFF
        when {
            // Fill bytes before a marker.
            marker == 0xFF -> {
                offset++
                continue
            }

            marker == 0x01 || marker in 0xD0..0xD8 -> {
                offset += 2
                continue
            }

            marker == 0xD9 || marker == 0xDA -> {
                return null
            }
        }
        val length = bytes.u16be(offset + 2)
        if (length < 2) return null
        if (marker in JPEG_FRAME_MARKERS) {
            if (offset + 9 > bytes.size) return null
            return ImageDimensions(width = bytes.u16be(offset + 7), height = bytes.u16be(offset + 5))
        }
        offset += 2 + length
    }
    return null
}

private val JPEG_FRAME_MARKERS = (0xC0..0xCF).toSet() - setOf(0xC4, 0xC8, 0xCC)

private fun ByteArray.u16be(offset: Int): Int =
    ((this[offset].toInt() and 0xFF) shl 8) or (this[offset + 1].toInt() and 0xFF)

private fun ByteArray.u16le(offset: Int): Int =
    (this[offset].toInt() and 0xFF) or ((this[offset + 1].toInt() and 0xFF) shl 8)

private fun ByteArray.u24le(offset: Int): Int = u16le(offset) or ((this[offset + 2].toInt() and 0xFF) shl 16)

private fun ByteArray.u32be(offset: Int): Long =
    (0 until 4).fold(0L) { value, index ->
        (value shl 8) or
            (this[offset + index].toLong() and 0xFF)
    }

private fun ByteArray.u32le(offset: Int): Long =
    (0 until 4).fold(0L) { value, index -> value or ((this[offset + index].toLong() and 0xFF) shl (8 * index)) }

/** EXIF and ICC segments come before the JPEG frame header and can be large. */
private const val IMAGE_DIMENSION_PROBE_BYTES = 256L * 1024L
