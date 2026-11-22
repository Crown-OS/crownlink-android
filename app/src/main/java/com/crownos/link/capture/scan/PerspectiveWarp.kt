package com.crownos.link.capture.scan

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import com.crownos.link.util.GpuRaster

private const val DOCUMENT_CONTRAST = 1.4f
private const val MID_GREY = 128f

/** Straightens the part of a photo inside a [Quad] onto a sheet of the nearest [Paper]. */
object PerspectiveWarp {
    /** Pages come out at this resolution, which is also what the PDF embeds. */
    const val DPI = 150

    fun warp(source: Bitmap, quad: Quad, documentFilter: Boolean): Bitmap {
        val aspect = quad.aspect
        val (width, height) = Paper.nearest(aspect).pixels(DPI, landscape = aspect < 1f)
        val sheet = floatArrayOf(0f, 0f, width.toFloat(), 0f, width.toFloat(), height.toFloat(), 0f, height.toFloat())
        val matrix = Matrix().apply { setPolyToPoly(quad.toPoints(), 0, sheet, 0, Quad.CORNERS) }
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
            if (documentFilter) colorFilter = ColorMatrixColorFilter(documentMatrix())
        }
        return GpuRaster.render(width, height) { canvas ->
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(source, matrix, paint)
        }
    }

    /** Grey, with the contrast raised around mid grey, so paper turns white and ink black. */
    private fun documentMatrix(): ColorMatrix {
        val offset = MID_GREY * (1 - DOCUMENT_CONTRAST)
        val contrast = ColorMatrix(
            floatArrayOf(
                DOCUMENT_CONTRAST, 0f, 0f, 0f, offset,
                0f, DOCUMENT_CONTRAST, 0f, 0f, offset,
                0f, 0f, DOCUMENT_CONTRAST, 0f, offset,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        return ColorMatrix().apply {
            setSaturation(0f)
            postConcat(contrast)
        }
    }
}
