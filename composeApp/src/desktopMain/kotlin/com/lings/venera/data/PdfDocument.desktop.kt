package com.lings.venera.data

import okio.FileSystem
import okio.Path
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlin.math.min

internal actual fun createPdfDocument(
    fileSystem: FileSystem,
    pages: List<Path>,
    title: String,
): ByteArray {
    val images =
        pages.map { page ->
            val encoded = fileSystem.read(page) { readByteArray() }
            Image.makeFromEncoded(encoded).use { image ->
                requireNotNull(image.encodeToData(EncodedImageFormat.JPEG, 92)) {
                    "Could not encode ${page.name} for PDF"
                }.use { jpeg ->
                    PdfImage(image.width, image.height, jpeg.bytes)
                }
            }
        }
    return buildPdf(images, title)
}

private fun buildPdf(
    images: List<PdfImage>,
    title: String,
): ByteArray {
    val objects = mutableListOf<ByteArray>()
    objects += ascii("<< /Type /Catalog /Pages 2 0 R >>")
    val pageIds = images.indices.map { index -> 3 + index * 3 }
    objects += ascii("<< /Type /Pages /Count ${images.size} /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] >>")
    images.forEachIndexed { index, image ->
        val pageId = 3 + index * 3
        val imageId = pageId + 1
        val contentId = pageId + 2
        val landscape = image.width > image.height
        val pageWidth = if (landscape) A4_LONG else A4_SHORT
        val pageHeight = if (landscape) A4_SHORT else A4_LONG
        val scale = min(pageWidth / image.width.toDouble(), pageHeight / image.height.toDouble())
        val drawWidth = image.width * scale
        val drawHeight = image.height * scale
        val offsetX = (pageWidth - drawWidth) / 2.0
        val offsetY = (pageHeight - drawHeight) / 2.0
        objects +=
            ascii(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${pageWidth.number()} ${pageHeight.number()}] " +
                    "/Resources << /XObject << /Im0 $imageId 0 R >> >> /Contents $contentId 0 R >>",
            )
        objects +=
            binaryStream(
                "<< /Type /XObject /Subtype /Image /Width ${image.width} /Height ${image.height} " +
                    "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${image.jpeg.size} >>",
                image.jpeg,
            )
        val commands =
            "q ${drawWidth.number()} 0 0 ${drawHeight.number()} ${offsetX.number()} ${offsetY.number()} cm /Im0 Do Q"
        objects += binaryStream("<< /Length ${commands.length} >>", ascii(commands))
    }
    val infoId = objects.size + 1
    objects += ascii("<< /Title <${title.pdfHexString()}> /Producer (Venera) >>")

    val output = ByteArrayOutputStream()
    output.write(ascii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n"))
    val offsets = IntArray(objects.size + 1)
    objects.forEachIndexed { index, body ->
        val id = index + 1
        offsets[id] = output.size()
        output.write(ascii("$id 0 obj\n"))
        output.write(body)
        output.write(ascii("\nendobj\n"))
    }
    val xrefOffset = output.size()
    output.write(ascii("xref\n0 ${objects.size + 1}\n"))
    output.write(ascii("0000000000 65535 f \n"))
    for (id in 1..objects.size) {
        output.write(ascii(offsets[id].toString().padStart(10, '0') + " 00000 n \n"))
    }
    output.write(
        ascii(
            "trailer\n<< /Size ${objects.size + 1} /Root 1 0 R /Info $infoId 0 R >>\n" +
                "startxref\n$xrefOffset\n%%EOF\n",
        ),
    )
    return output.toByteArray()
}

private fun binaryStream(
    dictionary: String,
    data: ByteArray,
): ByteArray =
    ByteArrayOutputStream().use { output ->
        output.write(ascii("$dictionary\nstream\n"))
        output.write(data)
        output.write(ascii("\nendstream"))
        output.toByteArray()
    }

private fun String.pdfHexString(): String =
    buildString {
        append("FEFF")
        this@pdfHexString.forEach { character -> append(character.code.toString(16).padStart(4, '0')) }
    }

private fun Double.number(): String = "%.3f".format(java.util.Locale.ROOT, this).trimEnd('0').trimEnd('.')

private fun ascii(value: String): ByteArray = value.toByteArray(StandardCharsets.ISO_8859_1)

private class PdfImage(
    val width: Int,
    val height: Int,
    val jpeg: ByteArray,
)

private const val A4_SHORT = 595.0
private const val A4_LONG = 842.0
