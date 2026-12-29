package com.lings.venera.data

import okio.Buffer
import okio.BufferedSource
import okio.FileNotFoundException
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
    Buffer().write(bytes, 0, minOf(bytes.size, IMAGE_DIMENSION_PROBE_BYTES.toInt())).readImageDimensions()

internal fun FileSystem.readImageDimensions(path: Path): ImageDimensions? =
    try {
        source(path).buffer().use { it.readImageDimensions() }
    } catch (_: FileNotFoundException) {
        // Cache eviction between the prefetch and this optional size probe is harmless.
        null
    }

private fun BufferedSource.readImageDimensions(): ImageDimensions? =
    runCatching {
        // WebP needs 30 bytes, other fixed-size headers need even less. Only JPEG may need
        // more, in which case request its segments as the parser reaches them.
        request(FIXED_HEADER_BYTES)
        val bytes = ByteArray(minOf(buffer.size, FIXED_HEADER_BYTES).toInt()) { buffer[it.toLong()] }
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
                jpegDimensions()
            }

            else -> {
                null
            }
        }
    }.getOrNull()?.takeIf { it.width > 0 && it.height > 0 }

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

private fun BufferedSource.jpegDimensions(): ImageDimensions? {
    var offset = 2L
    while (offset + 4 <= IMAGE_DIMENSION_PROBE_BYTES && request(offset + 4)) {
        if (buffer[offset].toInt() and 0xFF != 0xFF) return null
        val marker = buffer[offset + 1].toInt() and 0xFF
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
        val length = buffer.u16be(offset + 2)
        if (length < 2) return null
        if (marker in JPEG_FRAME_MARKERS) {
            if (offset + 9 > IMAGE_DIMENSION_PROBE_BYTES || !request(offset + 9)) return null
            return ImageDimensions(width = buffer.u16be(offset + 7), height = buffer.u16be(offset + 5))
        }
        offset += 2 + length
    }
    return null
}

private val JPEG_FRAME_MARKERS = (0xC0..0xCF).toSet() - setOf(0xC4, 0xC8, 0xCC)

private fun Buffer.u16be(offset: Long): Int =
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

private const val FIXED_HEADER_BYTES = 30L

/** EXIF and ICC segments come before the JPEG frame header and can be large. */
private const val IMAGE_DIMENSION_PROBE_BYTES = 256L * 1024L
