package com.crownos.link.medium

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

class PacketOutputStreamTest {
    private class RecordingTarget : OutputStream() {
        val writes = mutableListOf<ByteArray>()
        var flushes = 0
        var closes = 0

        override fun write(byte: Int) = throw AssertionError("one byte at a time")

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            writes += buffer.copyOfRange(offset, offset + length)
        }

        override fun flush() {
            flushes++
        }

        override fun close() {
            closes++
        }

        fun joined(): ByteArray = ByteArrayOutputStream().also { out -> writes.forEach(out::write) }.toByteArray()
    }

    @Test
    fun noWriteIsLargerThanAPacketAndTheBytesKeepTheirOrder() {
        val target = RecordingTarget()
        val stream = PacketOutputStream(target, packetBytes = 4)
        val frame = ByteArray(11) { it.toByte() }

        stream.write(frame, 0, 3)
        stream.write(frame, 3, 8)
        stream.flush()

        assertTrue(target.writes.all { it.size <= 4 })
        assertArrayEquals(frame, target.joined())
        assertEquals(1, target.flushes)
    }

    @Test
    fun smallWritesWaitForAFlush() {
        val target = RecordingTarget()
        val stream = PacketOutputStream(target, packetBytes = 16)
        stream.write(byteArrayOf(1, 2, 3))
        stream.write(9)
        assertTrue(target.writes.isEmpty())
        stream.flush()
        assertEquals(listOf(listOf<Byte>(1, 2, 3, 9)), target.writes.map { it.toList() })
    }

    @Test
    fun aFlushWithNothingWaitingWritesNothing() {
        val target = RecordingTarget()
        PacketOutputStream(target, packetBytes = 16).flush()
        assertTrue(target.writes.isEmpty())
    }

    @Test
    fun closeIsIdempotentAndLaterWritesFail() {
        val target = RecordingTarget()
        val stream = PacketOutputStream(target, packetBytes = 16)
        stream.close()
        stream.close()
        assertEquals(1, target.closes)
        assertTrue(runCatching { stream.write(1) }.exceptionOrNull() is IOException)
        assertTrue(runCatching { stream.flush() }.exceptionOrNull() is IOException)
    }
}
