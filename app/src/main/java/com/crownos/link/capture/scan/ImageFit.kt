package com.crownos.link.capture.scan

import kotlin.math.min

/** An image scaled to fit a view and centred in it. */
data class ImageFit(val scale: Float, val left: Float, val top: Float) {
    fun toView(corner: Corner): Corner = Corner(left + corner.x * scale, top + corner.y * scale)

    fun toImage(x: Float, y: Float): Corner = Corner((x - left) / scale, (y - top) / scale)

    companion object {
        fun of(imageWidth: Int, imageHeight: Int, viewWidth: Int, viewHeight: Int): ImageFit {
            val scale = min(viewWidth.toFloat() / imageWidth, viewHeight.toFloat() / imageHeight)
            return ImageFit(scale, (viewWidth - imageWidth * scale) / 2, (viewHeight - imageHeight * scale) / 2)
        }
    }
}
