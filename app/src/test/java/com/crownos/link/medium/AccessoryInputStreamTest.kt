package com.crownos.link.medium

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AccessoryInputStreamTest {
    /** Plays back transfers, as the accessory driver gives them to one read each. */
    private class Transfers(vararg transfers: ByteArray) {
        val pending = ArrayDeque(transfers.toList())
        val requestedLengths = mutableListOf<Int>()

        fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            requestedLengths += length
            val transfer = pending.removeFirstOrNull() ?: throw IOException("detached")
            transfer.copyInto(buffer, offset)
            return transfer.size
        }
    }

    @Test
    fun everyDriverReadAsksForAWholeRequestWhateverTheCallerAsksFor() {
        val transfers = Transfers(byteArrayOf(1, 2, 3, 4, 5), byteArrayOf(6))
        val stream = AccessoryInputStream(transfers::read) { false }

        val header = ByteArray(2)
        assertEquals(2, stream.read(header))
        assertArrayEquals(byteArrayOf(1, 2), header)
        assertEquals(3, stream.read())
        val rest = ByteArray(8)
        assertEquals(2, stream.read(rest))
        assertEquals(6, stream.read())

        assertEquals(listOf(MediumContract.ACCESSORY_REQUEST_BYTES, MediumContract.ACCESSORY_REQUEST_BYTES), transfers.requestedLengths)
    }

    /** A transfer that is a whole number of USB packets ends with a zero-length packet. */
    @Test
    fun aZeroLengthPacketIsNotEndOfStream() {
        val transfers = Transfers(ByteArray(0), byteArrayOf(7))
        val stream = AccessoryInputStream(transfers::read) { false }
        assertEquals(7, stream.read())
    }

    @Test
    fun aClosedLinkReadsAsEndOfStreamAndDropsWhatIsLeft() {
        var closed = false
        val transfers = Transfers(byteArrayOf(1, 2), byteArrayOf(3))
        val stream = AccessoryInputStream(transfers::read) { closed }
        assertEquals(1, stream.read())
        closed = true
        assertEquals(-1, stream.read())
        assertEquals(-1, stream.read(ByteArray(4)))
        assertEquals(1, transfers.requestedLengths.size)
    }

    @Test
    fun aDetachedAccessoryFailsTheRead() {
        val stream = AccessoryInputStream(Transfers()::read) { false }
        val error = runCatching { stream.read() }.exceptionOrNull()
        assertTrue(error is IOException)
    }

    @Test
    fun anEmptyReadDoesNotTouchTheDriver() {
        val transfers = Transfers()
        val stream = AccessoryInputStream(transfers::read) { false }
        assertEquals(0, stream.read(ByteArray(4), 0, 0))
        assertTrue(transfers.requestedLengths.isEmpty())
    }
}
