package com.crownos.link.util

import java.io.ByteArrayOutputStream
import java.io.InputStream

private const val READ_CHUNK_BYTES = 8 * 1024

/** Up to `limit` bytes of the stream; fewer only when it ends first. */
fun InputStream.readAtMost(limit: Int): ByteArray {
    val collected = ByteArrayOutputStream()
    val chunk = ByteArray(READ_CHUNK_BYTES)
    while (collected.size() < limit) {
        val read = read(chunk, 0, minOf(chunk.size, limit - collected.size()))
        if (read < 0) break
        collected.write(chunk, 0, read)
    }
    return collected.toByteArray()
}
