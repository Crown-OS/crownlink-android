package com.crownos.link.capture.sketch

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.crownos.link.util.GpuRaster
import kotlin.math.max
import kotlin.math.roundToInt

private const val LIGHTEST_PRESSURE_SCALE = 0.35f

/** Draws ink the same way on screen and into the exported image, so what is seen is what is sent. */
object SketchRenderer {
    fun draw(canvas: Canvas, strokes: List<InkStroke>, scale: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        strokes.forEach { stroke ->
            paint.color = stroke.argb
            val first = stroke.points.first()
            if (stroke.points.size == 1) {
                paint.style = Paint.Style.FILL
                canvas.drawCircle(first.x * scale, first.y * scale, widthAt(stroke, first.pressure, scale) / 2, paint)
                paint.style = Paint.Style.STROKE
                return@forEach
            }
            stroke.points.zipWithNext { from, to ->
                paint.strokeWidth = widthAt(stroke, (from.pressure + to.pressure) / 2, scale)
                canvas.drawLine(from.x * scale, from.y * scale, to.x * scale, to.y * scale, paint)
            }
        }
    }

    /** The sketch on white, scaled so the drawing area's longer edge is `maxEdge` pixels. */
    fun export(sketch: Sketch, areaWidth: Int, areaHeight: Int, maxEdge: Int): Bitmap {
        val scale = maxEdge.toFloat() / max(areaWidth, areaHeight)
        val width = (areaWidth * scale).roundToInt().coerceAtLeast(1)
        val height = (areaHeight * scale).roundToInt().coerceAtLeast(1)
        return GpuRaster.render(width, height) { canvas ->
            canvas.drawColor(Color.WHITE)
            draw(canvas, sketch.strokes, scale)
        }
    }

    private fun widthAt(stroke: InkStroke, pressure: Float, scale: Float): Float =
        stroke.width * scale * (LIGHTEST_PRESSURE_SCALE + (1 - LIGHTEST_PRESSURE_SCALE) * pressure.coerceIn(0f, 1f))
}
