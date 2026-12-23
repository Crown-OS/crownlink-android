package com.crownos.link.medium

import java.io.IOException
import java.io.InputStream

/**
 * Reads the USB accessory in whole driver requests.
 *
 * The accessory driver gives one USB transfer to one `read` call and drops what does not fit, so
 * every read asks for [MediumContract.ACCESSORY_REQUEST_BYTES] and the stream hands the bytes out
 * from its own buffer. A read of zero bytes is not end of stream here: the driver normally waits
 * again after a zero-length packet, but the stream does not depend on it.
 *
 * [readRequest] reads into the array at the offset for up to the length, returns the count, and
 * throws `IOException` when the accessory is gone.
 */
internal class AccessoryInputStream(
    private val readRequest: (ByteArray, Int, Int) -> Int,
    private val isClosed: () -> Boolean,
) : InputStream() {
    private val request = ByteArray(MediumContract.ACCESSORY_REQUEST_BYTES)
    private var position = 0
    private var limit = 0

    override fun read(): Int {
        val single = ByteArray(1)
        return if (read(single, 0, 1) < 0) -1 else single[0].toInt() and 0xFF
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (offset < 0 || length < 0 || length > buffer.size - offset) throw IndexOutOfBoundsException()
        if (length == 0) return 0
        while (position == limit) {
            if (isClosed()) return -1
            val count = readRequest(request, 0, request.size)
            if (count < 0) return -1
            if (count > request.size) throw IOException("the accessory returned $count bytes for ${request.size}")
            position = 0
            limit = count
        }
        if (isClosed()) return -1
        val count = minOf(length, limit - position)
        request.copyInto(buffer, offset, position, position + count)
        position += count
        return count
    }

    override fun available(): Int = limit - position
}
