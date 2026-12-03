package com.lings.venera.data

import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ImageSignatureTest {
    @Test
    fun recognisesEverySupportedSignature() {
        val samples =
            mapOf(
                ImageFormat.Jpeg to bytes(0xFF, 0xD8, 0xFF, 0xE0),
                ImageFormat.Png to bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
                ImageFormat.Gif to "GIF89a".encodeToByteArray(),
                ImageFormat.Webp to "RIFF".encodeToByteArray() + bytes(0, 0, 0, 0) + "WEBPVP8 ".encodeToByteArray(),
                ImageFormat.Bmp to "BM".encodeToByteArray() + ByteArray(12) + bytes(40, 0, 0, 0),
                ImageFormat.Tiff to bytes(0x49, 0x49, 0x2A, 0x00),
                ImageFormat.Ico to bytes(0x00, 0x00, 0x01, 0x00, 0x01, 0x00),
                ImageFormat.JpegXl to bytes(0xFF, 0x0A, 0x00),
                ImageFormat.Avif to ftyp("avif"),
                ImageFormat.Heif to ftyp("heic"),
            )
        samples.forEach { (format, sample) ->
            assertEquals(format, detectImageFormat(sample), "Signature of $format")
            // Short known images are accepted; the size limit only applies to unknown data.
            assertEquals(ImageBytesCheck.Accepted(format), checkImageBytes(sample))
        }
        val jxlContainer = bytes(0x00, 0x00, 0x00, 0x0C, 0x4A, 0x58, 0x4C, 0x20, 0x0D, 0x0A, 0x87, 0x0A)
        assertEquals(ImageFormat.JpegXl, detectImageFormat(jxlContainer))
        assertEquals(ImageFormat.Heif, detectImageFormat(ftyp("mif1")))
        assertEquals(ImageFormat.Heif, detectImageFormat(ftyp("msf1")))
        assertEquals(ImageFormat.Heif, detectImageFormat(ftyp("heix")))
        assertEquals(ImageFormat.Avif, detectImageFormat(ftyp("avis")))
        assertEquals(ImageFormat.Avif, detectImageFormat(ftyp("mif1", "miaf", "avif")))
    }

    @Test
    fun rejectsTextBodies() {
        listOf(
            "<!DOCTYPE html><html><body>403 Forbidden</body></html>",
            "  \n<html>error</html>",
            """{"error":"rate limited"}""",
            "[1, 2, 3]",
            "Too many requests. Please try again later, this response is plain text and long enough.".repeat(3),
        ).forEach { body ->
            assertIs<ImageBytesCheck.Rejected>(checkImageBytes(body.encodeToByteArray()), body)
        }
        assertIs<ImageBytesCheck.Rejected>(checkImageBytes(bytes(0xFE, 0xFF, 0x00, 0x3C)))
        assertIs<ImageBytesCheck.Rejected>(checkImageBytes(ByteArray(0)))
        val error =
            assertFailsWith<InvalidImageDataException> { requireImageBytes("<html></html>".encodeToByteArray()) }
        assertTrue(error.message.orEmpty().contains("<html>"))
    }

    @Test
    fun rejectsShortUnknownDataButKeepsLongUnknownBinary() {
        val shortBinary = ByteArray(99) { index -> (index * 7 + 0x80).toByte() }
        assertIs<ImageBytesCheck.Rejected>(checkImageBytes(shortBinary))
        val longBinary = ByteArray(4_096) { index -> (index * 31 + 0x80).toByte() }
        assertEquals(ImageBytesCheck.Accepted(null), checkImageBytes(longBinary))
        // A prefix of a long file uses the full size for the length rule.
        assertEquals(ImageBytesCheck.Accepted(null), checkImageBytes(shortBinary, totalSize = 4_096L))
    }

    @Test
    fun weakSignaturesNeedTheirHeaders() {
        assertNull(detectImageFormat("BMW owners club".encodeToByteArray()))
        assertNull(detectImageFormat(bytes(0x00, 0x00, 0x01, 0x00, 0x00, 0x00)))
        assertNull(detectImageFormat(ftyp("isom")))
        assertFalse(checkImageBytes("BM is not a bitmap header".encodeToByteArray()) is ImageBytesCheck.Accepted)
    }

    @Test
    fun checksFilesByHeaderAndRemovesBrokenPages() {
        val root = Files.createTempDirectory("venera-image-signature-").toFile().toOkioPath()
        val fileSystem = FileSystem.SYSTEM
        try {
            val png = bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
            fileSystem.write(root / "00001.png") { write(png) }
            fileSystem.write(root / "00002.jpg") { write("<html>blocked</html>".encodeToByteArray()) }
            fileSystem.write(root / "00003.jpg.part") { write(png) }
            fileSystem.write(root / "00004.png") { write(png) }
            fileSystem.write(root / "00004.png.part") { write(png) }
            fileSystem.write(root / "cover.png") { write(png) }
            fileSystem.write(root / "00009.png") { write(png) }

            assertIs<ImageBytesCheck.Accepted>(fileSystem.checkImageFile(root / "00001.png"))
            assertIs<ImageBytesCheck.Rejected>(fileSystem.checkImageFile(root / "00002.jpg"))

            assertEquals(setOf(0, 3), fileSystem.existingValidPages(root, pageCount = 5))
            assertFalse(fileSystem.exists(root / "00002.jpg"))
            assertFalse(fileSystem.exists(root / "00003.jpg.part"))
            assertFalse(fileSystem.exists(root / "00004.png.part"))
            assertTrue(fileSystem.exists(root / "00004.png"))
            assertTrue(fileSystem.exists(root / "cover.png"))
            // Pages beyond the chapter's current page count are not touched.
            assertTrue(fileSystem.exists(root / "00009.png"))
            assertEquals(emptySet(), fileSystem.existingValidPages(root / "missing", pageCount = 3))
        } finally {
            fileSystem.deleteRecursively(root)
        }
    }

    private fun ftyp(
        major: String,
        vararg compatible: String,
    ): ByteArray {
        val brands = compatible.joinToString("").encodeToByteArray()
        val size = 16 + brands.size
        return bytes(0, 0, 0, size) + "ftyp".encodeToByteArray() + major.encodeToByteArray() + ByteArray(4) + brands
    }

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { index -> values[index].toByte() }
}
