package com.crownos.link.capture.scan

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt

private const val MILLIMETRES_PER_INCH = 25.4f

data class Corner(val x: Float, val y: Float)

/** A document's four corners in image pixels, clockwise from the top left. */
data class Quad(val corners: List<Corner>) {
    init {
        require(corners.size == CORNERS) { "a quad has four corners" }
    }

    fun moved(index: Int, to: Corner, width: Int, height: Int): Quad =
        Quad(corners.mapIndexed { at, corner -> if (at == index) Corner(to.x.coerceIn(0f, width.toFloat()), to.y.coerceIn(0f, height.toFloat())) else corner })

    /** `x0, y0, … x3, y3`, as `Matrix.setPolyToPoly` takes them. */
    fun toPoints(): FloatArray = FloatArray(CORNERS * 2) { if (it % 2 == 0) corners[it / 2].x else corners[it / 2].y }

    /** Height over width, each the mean of the two opposite edges. */
    val aspect: Float
        get() {
            val (topLeft, topRight, bottomRight, bottomLeft) = corners
            val width = (distance(topLeft, topRight) + distance(bottomLeft, bottomRight)) / 2
            val height = (distance(topLeft, bottomLeft) + distance(topRight, bottomRight)) / 2
            return if (width > 0f) height / width else 1f
        }

    companion object {
        const val CORNERS = 4
        private const val DEFAULT_INSET = 0.08f

        /** The starting guess: the whole image, `fraction` in from every side. */
        fun inset(width: Int, height: Int, fraction: Float = DEFAULT_INSET): Quad {
            val left = width * fraction
            val top = height * fraction
            val right = width - left
            val bottom = height - top
            return Quad(listOf(Corner(left, top), Corner(right, top), Corner(right, bottom), Corner(left, bottom)))
        }

        private fun distance(from: Corner, to: Corner) = hypot(to.x - from.x, to.y - from.y)
    }
}

/** The paper sizes a scan is straightened onto; the one closest to the document's shape wins. */
enum class Paper(private val shortMillimetres: Float, private val longMillimetres: Float) {
    A4(210f, 297f),
    Letter(215.9f, 279.4f);

    /** Width and height in pixels at `dpi`, turned sideways for a landscape document. */
    fun pixels(dpi: Int, landscape: Boolean): Pair<Int, Int> {
        val short = (shortMillimetres / MILLIMETRES_PER_INCH * dpi).roundToInt()
        val long = (longMillimetres / MILLIMETRES_PER_INCH * dpi).roundToInt()
        return if (landscape) long to short else short to long
    }

    private val ratio: Float get() = longMillimetres / shortMillimetres

    companion object {
        /** `aspect` is height over width; a landscape document is matched by its long-over-short ratio. */
        fun nearest(aspect: Float): Paper {
            val portrait = if (aspect < 1f) 1f / aspect else aspect
            return entries.minBy { abs(ln(portrait) - ln(it.ratio)) }
        }
    }
}
