package com.crownos.link.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.util.Log

private const val TAG = "GpuRaster"

/** Draws into a new software bitmap through the GPU renderer, falling back to the CPU where the GPU path is unavailable. */
object GpuRaster {
    /** Blocks until the frame is drawn; call it off the main thread. */
    fun render(width: Int, height: Int, draw: (Canvas) -> Unit): Bitmap =
        runCatching { hardware(width, height, draw) }
            .onFailure { Log.w(TAG, "the GPU could not draw a ${width}x$height bitmap: ${it.message}") }
            .getOrNull()
            ?: software(width, height, draw)

    private fun hardware(width: Int, height: Int, draw: (Canvas) -> Unit): Bitmap? {
        val usage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 1, usage)
        val node = RenderNode("gpu-raster").apply { setPosition(0, 0, width, height) }
        val renderer = HardwareRenderer()
        try {
            val canvas = node.beginRecording(width, height)
            try {
                draw(canvas)
            } finally {
                node.endRecording()
            }
            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            return reader.acquireNextImage()?.use { image ->
                image.hardwareBuffer?.use { buffer ->
                    Bitmap.wrapHardwareBuffer(buffer, ColorSpace.get(ColorSpace.Named.SRGB))?.let { wrapped ->
                        wrapped.copy(Bitmap.Config.ARGB_8888, false).also { wrapped.recycle() }
                    }
                }
            }
        } finally {
            renderer.destroy()
            node.discardDisplayList()
            reader.close()
        }
    }

    private fun software(width: Int, height: Int, draw: (Canvas) -> Unit): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }
}
