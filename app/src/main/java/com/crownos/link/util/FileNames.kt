package com.crownos.link.util

private const val MAX_EXTENSION_BYTES = 16

object FileNames {
    /** ffsp and the computer's file systems refuse longer names. */
    const val MAX_NAME_BYTES = 255

    /**
     * The last path segment of `raw` without NUL characters, cut to [MAX_NAME_BYTES] of UTF-8
     * while keeping a short extension; `null` when nothing usable is left.
     */
    fun basename(raw: String): String? {
        val name = raw.substringAfterLast('/').replace("\u0000", "").trim()
        if (name.isEmpty() || name == "." || name == "..") return null
        if (name.utf8Length() <= MAX_NAME_BYTES) return name
        val dot = name.lastIndexOf('.')
        val extension = if (dot > 0) name.substring(dot) else ""
        val keptExtension = extension.takeIf { it.utf8Length() <= MAX_EXTENSION_BYTES }.orEmpty()
        val stem = name.removeSuffix(keptExtension).truncateUtf8(MAX_NAME_BYTES - keptExtension.utf8Length()).first
        return (stem + keptExtension).takeIf { stem.isNotEmpty() }
    }
}
