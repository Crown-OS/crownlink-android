package com.crownos.link.medium

import java.io.IOException
import java.io.OutputStream

/**
 * Collects bytes into packets of at most [packetBytes] and writes each packet in one call.
 *
 * An L2CAP channel takes at most one service data unit for each write, and the USB accessory
 * driver sends one transfer for each write of up to 16 KiB. Many small writes cost one radio
 * frame or one USB transfer each, so the bytes wait here until a packet is full or [flush].
 */
internal class PacketOutputStream(
    private val target: OutputStream,
    private val packetBytes: Int,
) : OutputStream() {
    private val packet = ByteArray(packetBytes.also { require(it > 0) { "packetBytes must be positive" } })
    private var filled = 0
    @Volatile private var closed = false

    override fun write(byte: Int) {
        write(byteArrayOf(byte.toByte()), 0, 1)
    }

    @Synchronized
    override fun write(buffer: ByteArray, offset: Int, length: Int) {
        if (offset < 0 || length < 0 || length > buffer.size - offset) throw IndexOutOfBoundsException()
        ensureOpen()
        var written = 0
        while (written < length) {
            if (filled == 0 && length - written >= packetBytes) {
                target.write(buffer, offset + written, packetBytes)
                written += packetBytes
                continue
            }
            val count = minOf(length - written, packetBytes - filled)
            buffer.copyInto(packet, filled, offset + written, offset + written + count)
            filled += count
            written += count
            if (filled == packetBytes) writePacket()
        }
    }

    @Synchronized
    override fun flush() {
        ensureOpen()
        writePacket()
        target.flush()
    }

    /** Drops bytes that are not flushed, and closes the target. */
    override fun close() {
        if (closed) return
        closed = true
        target.close()
    }

    private fun writePacket() {
        if (filled == 0) return
        target.write(packet, 0, filled)
        filled = 0
    }

    private fun ensureOpen() {
        if (closed) throw IOException("the link is closed")
    }
}
