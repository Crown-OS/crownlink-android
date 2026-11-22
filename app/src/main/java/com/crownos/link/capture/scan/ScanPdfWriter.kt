package com.crownos.link.capture.scan

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import kotlin.math.roundToInt

private const val POINTS_PER_INCH = 72f

/** Writes scanned pages as one PDF, each page sized so its image keeps the resolution it was scanned at. */
object ScanPdfWriter {
    fun write(pages: List<Bitmap>, dpi: Int, output: OutputStream) {
        val document = PdfDocument()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        try {
            pages.forEachIndexed { index, image ->
                val width = points(image.width, dpi)
                val height = points(image.height, dpi)
                val page = document.startPage(PdfDocument.PageInfo.Builder(width, height, index + 1).create())
                page.canvas.drawBitmap(image, null, Rect(0, 0, width, height), paint)
                document.finishPage(page)
            }
            document.writeTo(output)
        } finally {
            document.close()
        }
    }

    fun points(pixels: Int, dpi: Int): Int = (pixels * POINTS_PER_INCH / dpi).roundToInt()
}
