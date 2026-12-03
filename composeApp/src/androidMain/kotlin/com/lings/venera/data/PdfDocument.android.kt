package com.lings.venera.data

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import okio.FileSystem
import okio.Path
import java.io.ByteArrayOutputStream
import kotlin.math.min

internal actual fun createPdfDocument(
    fileSystem: FileSystem,
    pages: List<Path>,
    title: String,
): ByteArray {
    val document = PdfDocument()
    try {
        pages.forEachIndexed { index, path ->
            val bytes = fileSystem.read(path) { readByteArray() }
            val bitmap =
                requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) {
                    "Could not decode ${path.name} for PDF"
                }
            try {
                val landscape = bitmap.width > bitmap.height
                val pageWidth = if (landscape) A4_LONG else A4_SHORT
                val pageHeight = if (landscape) A4_SHORT else A4_LONG
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                val page = document.startPage(pageInfo)
                page.canvas.drawColor(Color.WHITE)
                val scale = min(pageWidth / bitmap.width.toFloat(), pageHeight / bitmap.height.toFloat())
                val width = bitmap.width * scale
                val height = bitmap.height * scale
                val left = (pageWidth - width) / 2f
                val top = (pageHeight - height) / 2f
                page.canvas.drawBitmap(
                    bitmap,
                    null,
                    RectF(left, top, left + width, top + height),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
                )
                document.finishPage(page)
            } finally {
                bitmap.recycle()
            }
        }
        return ByteArrayOutputStream().use { output ->
            document.writeTo(output)
            output.toByteArray()
        }
    } finally {
        document.close()
    }
}

private const val A4_SHORT = 595
private const val A4_LONG = 842
