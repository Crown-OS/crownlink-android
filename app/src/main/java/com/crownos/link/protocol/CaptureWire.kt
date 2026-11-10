package com.crownos.link.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class CaptureKind(val code: Int) {
    /** The only MIME type a result of this kind may carry; `null` for a kind this build does not know. */
    val mime: String?
        get() = when (this) {
            PHOTO, SCAN_JPEG -> "image/jpeg"
            SCAN_PDF -> "application/pdf"
            SKETCH -> "image/png"
            else -> null
        }

    companion object {
        val PHOTO = CaptureKind(0)
        val SCAN_PDF = CaptureKind(1)
        val SCAN_JPEG = CaptureKind(2)
        val SKETCH = CaptureKind(3)
    }
}

/** `maxEdge` of `0` leaves the size to the device. */
@Serializable
data class Capture(val request: Long, val kind: CaptureKind, @SerialName("max_edge") val maxEdge: Int)
