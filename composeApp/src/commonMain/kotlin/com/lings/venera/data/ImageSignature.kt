package com.lings.venera.data

import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use

/**
 * Image formats recognised by their leading bytes.
 *
 * [extension] is only set for formats the local library lists as pages. The other formats keep
 * the header and URL based extension fallback so existing local folders stay readable.
 */
internal enum class ImageFormat(
    val extension: String?,
) {
    Jpeg("jpg"),
    Png("png"),
    Gif("gif"),
    Webp("webp"),
    Bmp("bmp"),
    Avif("avif"),
    Heif(null),
    Tiff(null),
    Ico(null),
    JpegXl(null),
}

internal sealed interface ImageBytesCheck {
    data class Accepted(
        val format: ImageFormat?,
    ) : ImageBytesCheck

    data class Rejected(
        val reason: String,
    ) : ImageBytesCheck
}

internal class InvalidImageDataException(
    message: String,
) : IllegalStateException(message)

internal fun detectImageFormat(bytes: ByteArray): ImageFormat? =
    when {
        bytes.startsWith(PNG_SIGNATURE) -> ImageFormat.Png
        bytes.startsWith(JPEG_SIGNATURE) -> ImageFormat.Jpeg
        bytes.startsWith(GIF87_SIGNATURE) || bytes.startsWith(GIF89_SIGNATURE) -> ImageFormat.Gif
        bytes.isWebp() -> ImageFormat.Webp
        bytes.isBmp() -> ImageFormat.Bmp
        bytes.startsWith(TIFF_LITTLE_ENDIAN) || bytes.startsWith(TIFF_BIG_ENDIAN) -> ImageFormat.Tiff
        bytes.isIco() -> ImageFormat.Ico
        bytes.startsWith(JPEG_XL_CODESTREAM) || bytes.startsWith(JPEG_XL_CONTAINER) -> ImageFormat.JpegXl
        else -> bytes.isoBaseMediaFormat()
    }

/**
 * Checks whether [bytes] can be an image. [bytes] may be only the first part of the data, in which
 * case [totalSize] is the full length.
 */
internal fun checkImageBytes(
    bytes: ByteArray,
    totalSize: Long = bytes.size.toLong(),
): ImageBytesCheck {
    if (totalSize <= 0L || bytes.isEmpty()) return ImageBytesCheck.Rejected("Image data is empty")
    detectImageFormat(bytes)?.let { format -> return ImageBytesCheck.Accepted(format) }
    if (bytes.looksLikeText()) {
        return ImageBytesCheck.Rejected("Image data is text, not an image: ${bytes.textPreview()}")
    }
    if (totalSize < MIN_UNKNOWN_IMAGE_BYTES) {
        return ImageBytesCheck.Rejected("Image data is too short ($totalSize bytes)")
    }
    return ImageBytesCheck.Accepted(null)
}

internal fun requireImageBytes(bytes: ByteArray) {
    val check = checkImageBytes(bytes)
    if (check is ImageBytesCheck.Rejected) throw InvalidImageDataException(check.reason)
}

/** Reads only the file header, so large pages are not loaded into memory. */
internal fun FileSystem.checkImageFile(path: Path): ImageBytesCheck {
    val size = metadataOrNull(path)?.size ?: 0L
    if (size <= 0L) return ImageBytesCheck.Rejected("Image file is empty")
    val head = source(path).buffer().use { source -> source.readByteArray(minOf(size, IMAGE_PROBE_BYTES)) }
    return checkImageBytes(head, size)
}

private fun ByteArray.startsWith(
    prefix: ByteArray,
    offset: Int = 0,
): Boolean = size >= offset + prefix.size && prefix.indices.all { index -> this[offset + index] == prefix[index] }

private fun ByteArray.isWebp(): Boolean = startsWith(RIFF) && startsWith(WEBP, offset = 8)

private fun ByteArray.isBmp(): Boolean {
    if (!startsWith(BMP_SIGNATURE) || size < 18) return false
    return uInt32LittleEndian(14) in BMP_DIB_HEADER_SIZES
}

private fun ByteArray.isIco(): Boolean =
    startsWith(ICO_SIGNATURE) && size >= 6 && ((this[4].toInt() and 0xFF) or ((this[5].toInt() and 0xFF) shl 8)) > 0

private fun ByteArray.isoBaseMediaFormat(): ImageFormat? {
    if (size < 12 || !startsWith(FTYP, offset = 4)) return null
    val boxSize = uInt32BigEndian(0).coerceIn(12L, size.toLong()).toInt()
    val brands =
        buildList {
            add(brandAt(8))
            var offset = 16
            while (offset + 4 <= boxSize) {
                add(brandAt(offset))
                offset += 4
            }
        }
    return when {
        brands.any { brand -> brand in AVIF_BRANDS } -> ImageFormat.Avif
        brands.any { brand -> brand in HEIF_BRANDS } -> ImageFormat.Heif
        else -> null
    }
}

private fun ByteArray.brandAt(offset: Int): String =
    (offset until offset + 4).joinToString("") { index -> (this[index].toInt() and 0xFF).toChar().toString() }

private fun ByteArray.uInt32LittleEndian(offset: Int): Long =
    (0 until 4).fold(0L) { value, index -> value or ((this[offset + index].toLong() and 0xFF) shl (8 * index)) }

private fun ByteArray.uInt32BigEndian(offset: Int): Long =
    (0 until 4).fold(0L) { value, index -> (value shl 8) or (this[offset + index].toLong() and 0xFF) }

private fun ByteArray.textStart(): Int {
    var start = if (startsWith(UTF8_BOM)) UTF8_BOM.size else 0
    while (start < size && this[start].toInt().toChar() in TEXT_WHITESPACE) start++
    return start
}

private fun ByteArray.looksLikeText(): Boolean {
    if (startsWith(UTF16_BE_BOM) || startsWith(UTF16_LE_BOM)) return true
    val start = textStart()
    if (start >= size) return true
    if (this[start].toInt().toChar() in TEXT_OPENERS) return true
    val end = minOf(size, start + IMAGE_PROBE_BYTES.toInt())
    val printable =
        (start until end).count { index ->
            val value = this[index].toInt() and 0xFF
            value in 0x20..0x7E || value.toChar() in TEXT_WHITESPACE
        }
    return printable * 100 >= (end - start) * TEXT_PRINTABLE_PERCENT
}

private fun ByteArray.textPreview(): String {
    val start = textStart()
    val end = minOf(size, start + TEXT_PREVIEW_BYTES)
    return (start until end)
        .map { index -> (this[index].toInt() and 0xFF).toChar() }
        .joinToString("") { char -> if (char.code in 0x20..0x7E) char.toString() else " " }
        .replace(Regex("\\s+"), " ")
        .trim()
}

private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { index -> values[index].toByte() }

private fun ascii(value: String): ByteArray = value.encodeToByteArray()

internal const val IMAGE_PROBE_BYTES = 512L
private const val MIN_UNKNOWN_IMAGE_BYTES = 100L
private const val TEXT_PRINTABLE_PERCENT = 90
private const val TEXT_PREVIEW_BYTES = 48
private const val TEXT_OPENERS = "<{["
private const val TEXT_WHITESPACE = " \t\r\n\u000C"
private val PNG_SIGNATURE = bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
private val JPEG_SIGNATURE = bytes(0xFF, 0xD8, 0xFF)
private val GIF87_SIGNATURE = ascii("GIF87a")
private val GIF89_SIGNATURE = ascii("GIF89a")
private val RIFF = ascii("RIFF")
private val WEBP = ascii("WEBP")
private val BMP_SIGNATURE = ascii("BM")
private val BMP_DIB_HEADER_SIZES = setOf(12L, 16L, 40L, 52L, 56L, 64L, 108L, 124L)
private val TIFF_LITTLE_ENDIAN = bytes(0x49, 0x49, 0x2A, 0x00)
private val TIFF_BIG_ENDIAN = bytes(0x4D, 0x4D, 0x00, 0x2A)
private val ICO_SIGNATURE = bytes(0x00, 0x00, 0x01, 0x00)
private val JPEG_XL_CODESTREAM = bytes(0xFF, 0x0A)
private val JPEG_XL_CONTAINER = bytes(0x00, 0x00, 0x00, 0x0C, 0x4A, 0x58, 0x4C, 0x20, 0x0D, 0x0A, 0x87, 0x0A)
private val FTYP = ascii("ftyp")
private val AVIF_BRANDS = setOf("avif", "avis")
private val HEIF_BRANDS = setOf("heic", "heix", "mif1", "msf1")
private val UTF8_BOM = bytes(0xEF, 0xBB, 0xBF)
private val UTF16_BE_BOM = bytes(0xFE, 0xFF)
private val UTF16_LE_BOM = bytes(0xFF, 0xFE)
