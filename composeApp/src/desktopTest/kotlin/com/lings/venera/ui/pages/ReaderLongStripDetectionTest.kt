package com.lings.venera.ui.pages

import com.lings.venera.data.ImageDimensions
import com.lings.venera.data.readImageDimensions
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.effectiveReaderSettings
import com.lings.venera.settings.withComicReaderSetting
import com.lings.venera.settings.withComicReaderSettingsEnabled
import com.lings.venera.settings.withReaderSetting
import com.lings.venera.settings.withSourceReaderSettingsEnabled
import kotlinx.serialization.json.JsonPrimitive
import okio.Buffer
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderLongStripDetectionTest {
    private fun size(
        width: Int,
        height: Int,
    ) = ImageDimensions(width, height)

    @Test
    fun tallPagesAreLongStrips() {
        val tall = List(5) { size(800, 2400) }
        assertTrue(isLongStripComic(tall, pageCount = 40))
        assertTrue(isLongStripComic(tall.take(4) + size(800, 1100), pageCount = 40))
        assertFalse(isLongStripComic(tall.take(3) + List(2) { size(800, 1100) }, pageCount = 40))
        assertFalse(isLongStripComic(List(5) { size(800, 1900) }, pageCount = 40))
    }

    @Test
    fun ordinaryPagesAndSpreadsAreNot() {
        assertFalse(isLongStripComic(List(5) { size(1000, 1500) }, pageCount = 30))
        assertFalse(isLongStripComic(List(5) { size(2000, 1400) }, pageCount = 30))
    }

    @Test
    fun equalWidthSlicesAreLongStrips() {
        val slices = listOf(size(720, 300), size(720, 280), size(720, 340), size(720, 200), size(720, 310))
        assertTrue(isLongStripComic(slices, pageCount = 80))
        assertFalse(isLongStripComic(slices.mapIndexed { index, it -> it.copy(width = 720 + index * 40) }, 80))
    }

    @Test
    fun needsEnoughSamples() {
        assertFalse(isLongStripComic(List(2) { size(800, 3000) }, pageCount = 40))
        assertTrue(isLongStripComic(List(3) { size(800, 3000) }, pageCount = 40))
        assertTrue(isLongStripComic(listOf(size(800, 6000)), pageCount = 1))
        assertFalse(isLongStripComic(emptyList(), pageCount = 0))
    }

    @Test
    fun onlyComicsWithoutTheirOwnModeAreSwitched() {
        val base = AppSettings(readerMode = "galleryLeftToRight")
        assertTrue(base.longStripDetectionApplies("comic", "source"))
        assertFalse(base.copy(detectLongStripComics = false).longStripDetectionApplies("comic", "source"))
        assertFalse(base.copy(readerMode = "continuousTopToBottom").longStripDetectionApplies("comic", "source"))

        val switched =
            base.withComicReaderSetting("comic", "source", "readerMode", JsonPrimitive("webtoon"), "Title")
        assertEquals("webtoon", switched.effectiveReaderSettings("comic", "source").readerMode)
        assertEquals("galleryLeftToRight", switched.effectiveReaderSettings("other", "source").readerMode)
        assertFalse(switched.longStripDetectionApplies("comic", "source"))

        // An undo is stored as the comic's own choice, so it is never examined again.
        val undone =
            switched.withComicReaderSetting(
                "comic",
                "source",
                "readerMode",
                JsonPrimitive("galleryLeftToRight"),
            )
        assertEquals("galleryLeftToRight", undone.effectiveReaderSettings("comic", "source").readerMode)
        assertFalse(undone.longStripDetectionApplies("comic", "source"))

        val explicit =
            base
                .withComicReaderSettingsEnabled("comic", "source", true)
                .withReaderSetting("readerMode", JsonPrimitive("galleryRightToLeft"), "comic", "source")
        assertFalse(explicit.longStripDetectionApplies("comic", "source"))

        // Turning a left-over, disabled set of comic settings back on would change more than the mode.
        val disabled =
            base
                .withComicReaderSettingsEnabled("comic", "source", true)
                .withReaderSetting("enablePageAnimation", JsonPrimitive(false), "comic", "source")
                .withComicReaderSettingsEnabled("comic", "source", false)
        assertFalse(disabled.longStripDetectionApplies("comic", "source"))

        // A mode chosen for the whole source is the user's choice too.
        val sourceScoped =
            base
                .withSourceReaderSettingsEnabled("source", true)
                .withReaderSetting("readerMode", JsonPrimitive("galleryLeftToRight"), "comic", "source")
        assertFalse(sourceScoped.longStripDetectionApplies("comic", "source"))
        assertTrue(sourceScoped.longStripDetectionApplies("comic", "another-source"))
    }

    @Test
    fun readsSizesFromImageHeaders() {
        fun encode(
            format: String,
            width: Int,
            height: Int,
        ): ByteArray =
            ByteArrayOutputStream().use { stream ->
                ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, stream)
                stream.toByteArray()
            }
        assertEquals(size(37, 913), readImageDimensions(encode("png", 37, 913)))
        assertEquals(size(64, 300), readImageDimensions(encode("jpg", 64, 300)))
        assertEquals(size(51, 7), readImageDimensions(encode("gif", 51, 7)))
        assertEquals(size(12, 34), readImageDimensions(encode("bmp", 12, 34)))
        assertNull(readImageDimensions("not an image".encodeToByteArray()))
    }

    @Test
    fun dimensionsStopAfterTheHeaderButFollowLargeJpegMetadata() {
        val data = Buffer()
        val files =
            object : ForwardingFileSystem(FileSystem.SYSTEM) {
                override fun source(file: Path): Source = data
            }
        val path = "page".toPath()
        data
            .writeUtf8("GIF89a")
            .writeShortLe(640)
            .writeShortLe(480)
            .write(ByteArray(512 * 1_024))
        val before = data.size
        assertEquals(size(640, 480), files.readImageDimensions(path))
        assertTrue(before - data.size <= 8_192L)

        fun jpeg(segments: Int) {
            data.clear()
            data.writeShort(0xFFD8)
            repeat(segments) { data.writeShort(0xFFE1).writeShort(16_384).write(ByteArray(16_382)) }
            data
                .writeShort(0xFFC0)
                .writeShort(17)
                .writeByte(8)
                .writeShort(2_400)
                .writeShort(800)
        }
        jpeg(2)
        assertEquals(size(800, 2_400), files.readImageDimensions(path))
        jpeg(17)
        assertNull(files.readImageDimensions(path))
    }

    @Test
    fun readsWebpHeaders() {
        fun riff(
            chunk: String,
            payload: ByteArray,
        ): ByteArray =
            "RIFF".encodeToByteArray() + ByteArray(4) + "WEBP".encodeToByteArray() + chunk.encodeToByteArray() +
                ByteArray(4) +
                payload

        // VP8X: flags, reserved, then 24-bit width-1 and height-1.
        val extended = riff("VP8X", byteArrayOf(0, 0, 0, 0, 0x1F, 0x03, 0, 0x57, 0x0B, 0) + ByteArray(8))
        assertEquals(size(800, 2904), readImageDimensions(extended))
        // VP8L: signature byte, then 14-bit width-1 and height-1.
        val bits = (99L) or (199L shl 14)
        val lossless =
            riff(
                "VP8L",
                byteArrayOf(0x2F) + ByteArray(4) { index -> ((bits shr (8 * index)) and 0xFF).toByte() } + ByteArray(8),
            )
        assertEquals(size(100, 200), readImageDimensions(lossless))
    }

    @Test
    fun autoScrollMovesAConstantShareOfTheViewport() {
        // Eight screens a minute is 1/450 of a screen per 16.67 ms frame... at 900 px, 2 px.
        assertEquals(2F, readerAutoScrollDelta(viewport = 900, screensPerMinute = 8, frameNanos = 16_666_667L), 0.01F)
        // A stalled frame is capped instead of jumping.
        assertEquals(
            readerAutoScrollDelta(900, 8, 50_000_000L),
            readerAutoScrollDelta(900, 8, 2_000_000_000L),
        )
        assertEquals(0F, readerAutoScrollDelta(0, 8, 16_666_667L))
    }
}
