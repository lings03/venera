package com.lings.venera.data

import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertSame

class CustomImageProcessorTest {
    @Test
    fun keepsOriginalWhenCustomScriptMutatesInputButReturnsInvalidData() =
        runBlocking {
            val processor = createCustomImageProcessor()
            val image = byteArrayOf(1, 2, 3, 4)
            try {
                val output =
                    processor.process(
                        image = image,
                        script =
                            """
                            function processImage(image) {
                                new Uint8Array(image).fill(0);
                                return null;
                            }
                            """.trimIndent(),
                        comicId = "comic",
                        chapterId = "chapter",
                        page = 1,
                        sourceKey = "source",
                    )
                assertContentEquals(byteArrayOf(1, 2, 3, 4), output)
                assertContentEquals(byteArrayOf(1, 2, 3, 4), image)
            } finally {
                processor.close()
            }
        }

    @Test
    fun returnsOnlyTheSelectedBytesAndDoesNotMutateInput() =
        runBlocking {
            val processor = createCustomImageProcessor()
            val image = byteArrayOf(99, 0, -1, 88)
            try {
                val output =
                    processor.process(
                        image = image,
                        script =
                            """
                            function processImage(image) {
                                const bytes = new Uint8Array(image);
                                bytes[1] = 127;
                                return bytes.subarray(1, 3);
                            }
                            """.trimIndent(),
                        comicId = "comic",
                        chapterId = "chapter",
                        page = 1,
                        sourceKey = "source",
                    )
                assertContentEquals(byteArrayOf(127, -1), output)
                assertContentEquals(byteArrayOf(99, 0, -1, 88), image)
            } finally {
                processor.close()
            }
        }

    @Test
    fun processesArrayBufferAndFallsBackSafely() =
        runBlocking {
            val processor = createCustomImageProcessor()
            try {
                val source = byteArrayOf(1, 2, 3, 4)
                val processed =
                    processor.process(
                        image = source,
                        script =
                            """
                            async function processImage(image) {
                                const bytes = new Uint8Array(image);
                                return new Uint8Array(Array.from(bytes).reverse()).buffer;
                            }
                            """.trimIndent(),
                        comicId = "comic",
                        chapterId = "chapter",
                        page = 1,
                        sourceKey = "source",
                    )
                assertContentEquals(byteArrayOf(4, 3, 2, 1), processed)

                val fallback =
                    processor.process(
                        image = source,
                        script = "function processImage() { throw new Error('broken'); }",
                        comicId = "comic",
                        chapterId = "chapter",
                        page = 1,
                        sourceKey = "source",
                    )
                assertContentEquals(source, fallback)
            } finally {
                processor.close()
            }
        }

    @Test
    fun processesLegacySourceImageOperations() =
        runBlocking {
            val source = BufferedImage(2, 3, BufferedImage.TYPE_INT_ARGB)
            val colors =
                intArrayOf(
                    0xFFFF0000.toInt(),
                    0xFF00FF00.toInt(),
                    0xFF0000FF.toInt(),
                    0xFFFFFF00.toInt(),
                    0xFF00FFFF.toInt(),
                    0xFFFF00FF.toInt(),
                )
            source.setRGB(0, 0, 2, 3, colors, 0, 2)
            val encoded =
                ByteArrayOutputStream().use { output ->
                    ImageIO.write(source, "png", output)
                    output.toByteArray()
                }
            val processor = createCustomImageProcessor()
            try {
                val processed =
                    processor.processSourceImage(
                        image = encoded,
                        script =
                            """
                            function modifyImage(image) {
                                const rotated = image.copyAndRotate90();
                                const output = Image.empty(rotated.width, rotated.height);
                                const firstRow = rotated.copyRange(0, 0, rotated.width, 1);
                                output.fillImageAt(0, 0, firstRow);
                                output.fillImageRangeAt(0, 1, rotated, 0, 1, rotated.width, 1);
                                return output;
                            }
                            """.trimIndent(),
                    )
                val decoded = ByteArrayInputStream(processed).use(ImageIO::read)
                assertEquals(3, decoded.width)
                assertEquals(2, decoded.height)
                assertContentEquals(
                    intArrayOf(
                        0xFF00FFFF.toInt(),
                        0xFF0000FF.toInt(),
                        0xFFFF0000.toInt(),
                        0xFFFF00FF.toInt(),
                        0xFFFFFF00.toInt(),
                        0xFF00FF00.toInt(),
                    ),
                    decoded.getRGB(0, 0, 3, 2, null, 0, 3),
                )
            } finally {
                processor.close()
            }
        }

    @Test
    fun keepsOriginalEncodingWhenLegacyScriptDoesNotModifyImage() =
        runBlocking {
            val source = BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB)
            val encoded =
                ByteArrayOutputStream().use { output ->
                    ImageIO.write(source, "png", output)
                    output.toByteArray()
                }
            val processor = createCustomImageProcessor()
            try {
                val processed =
                    processor.processSourceImage(
                        image = encoded,
                        script =
                            """
                            function modifyImage(image) {
                                const dimensions = [image.width, image.height];
                                return image;
                            }
                            """.trimIndent(),
                    )

                assertSame(encoded, processed)
            } finally {
                processor.close()
            }
        }
}
