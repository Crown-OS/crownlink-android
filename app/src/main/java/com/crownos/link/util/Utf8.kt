package com.crownos.link.util

/** The text cut to at most `maxBytes` of UTF-8 without splitting a character, and whether it was cut. */
fun String.truncateUtf8(maxBytes: Int): Pair<String, Boolean> {
    if (length <= maxBytes / UTF8_MAX_BYTES_PER_CHAR || utf8Length() <= maxBytes) return this to false
    var bytes = 0
    var end = 0
    while (end < length) {
        val codePoint = codePointAt(end)
        val size = utf8Size(codePoint)
        if (bytes + size > maxBytes) break
        bytes += size
        end += Character.charCount(codePoint)
    }
    return substring(0, end) to true
}

fun String.utf8Length(): Int {
    var bytes = 0
    var index = 0
    while (index < length) {
        val codePoint = codePointAt(index)
        bytes += utf8Size(codePoint)
        index += Character.charCount(codePoint)
    }
    return bytes
}

private const val UTF8_MAX_BYTES_PER_CHAR = 3

private fun utf8Size(codePoint: Int): Int = when {
    codePoint < 0x80 -> 1
    codePoint < 0x800 -> 2
    codePoint < 0x10000 -> 3
    else -> 4
}
