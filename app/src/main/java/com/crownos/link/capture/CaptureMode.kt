package com.crownos.link.capture

import com.crownos.link.protocol.CaptureKind
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the phone captures for a computer, and how its result is named and encoded. */
enum class CaptureMode(val kind: CaptureKind, private val label: String, private val extension: String) {
    Photo(CaptureKind.PHOTO, "Photo", "jpg"),
    ScanPdf(CaptureKind.SCAN_PDF, "Scan", "pdf"),
    ScanJpeg(CaptureKind.SCAN_JPEG, "Scan", "jpg"),
    Sketch(CaptureKind.SKETCH, "Sketch", "png");

    val usesCamera: Boolean get() = this != Sketch

    /** Such as `Scan 2026-11-11 14.03.pdf`, or `Scan 2026-11-11 14.03 (2).jpg` for the second page. */
    fun fileName(at: LocalDateTime, page: Int? = null): String = buildString {
        append(label).append(' ').append(STAMP.format(at))
        page?.let { append(" (").append(it).append(')') }
        append('.').append(extension)
    }

    companion object {
        /** Used when a request leaves the size to the phone. */
        const val DEFAULT_MAX_EDGE = 4096

        private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm", Locale.ROOT)

        fun of(kind: CaptureKind): CaptureMode? = entries.firstOrNull { it.kind == kind }
    }
}
