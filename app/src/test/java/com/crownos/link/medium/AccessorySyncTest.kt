package com.crownos.link.medium

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException

class AccessorySyncTest {
    private val earlier = "0123456789abcdef"
    private val later = "fedcba9876543210"

    private fun bytes(vararg parts: Any): ByteArray = ByteArrayOutputStream().also { out ->
        parts.forEach { part -> out.write(if (part is String) part.toByteArray() else part as ByteArray) }
    }.toByteArray()

    private fun marker(kind: String, attempt: String) = AccessorySync.marker(kind, attempt)

    /** Old bytes, a false start, and the repeated markers of a computer that waited for us. */
    @Test
    fun theSessionStartsAfterGoAndAnswersEachSyncOnce() {
        val input = ByteArrayInputStream(
            bytes(
                "old session CrownLink-AOA-",
                marker(AccessorySync.SYNC, earlier),
                marker(AccessorySync.SYNC, earlier),
                "C",
                marker(AccessorySync.GO, earlier),
                "frame",
            ),
        )
        val output = ByteArrayOutputStream()

        AccessorySync.startSession(input, output)

        assertArrayEquals(marker(AccessorySync.ACK, earlier), output.toByteArray())
        assertArrayEquals("frame".toByteArray(), input.readBytes())
    }

    /** A computer that stopped after our answer and started again gets an answer too. */
    @Test
    fun aNewAttemptIsAnsweredAndAnOldGoIsDropped() {
        val input = ByteArrayInputStream(
            bytes(
                marker(AccessorySync.SYNC, earlier),
                marker(AccessorySync.SYNC, later),
                marker(AccessorySync.GO, earlier),
                marker(AccessorySync.GO, later),
                "frame",
            ),
        )
        val output = ByteArrayOutputStream()

        AccessorySync.startSession(input, output)

        assertArrayEquals(
            bytes(marker(AccessorySync.ACK, earlier), marker(AccessorySync.ACK, later)),
            output.toByteArray(),
        )
        assertArrayEquals("frame".toByteArray(), input.readBytes())
    }

    /** A marker of an older protocol must not swallow the start of the next real marker. */
    @Test
    fun aMarkerWithAnUnknownTailIsDropped() {
        val input = ByteArrayInputStream(
            bytes(
                "CrownLink-AOA-S1",
                marker(AccessorySync.SYNC, earlier),
                "CrownLink-AOA-S2XYZ",
                marker(AccessorySync.GO, earlier),
            ),
        )
        val output = ByteArrayOutputStream()

        AccessorySync.startSession(input, output)

        assertArrayEquals(marker(AccessorySync.ACK, earlier), output.toByteArray())
    }

    @Test
    fun anAccessoryThatClosesBeforeTheMarkersFails() {
        val failure = runCatching {
            AccessorySync.startSession(
                ByteArrayInputStream(bytes(AccessorySync.MARKER_HEAD, "S2", "0123")),
                ByteArrayOutputStream(),
            )
        }.exceptionOrNull()
        assertTrue(failure is EOFException)
    }

    @Test
    fun theMarkerHeadDoesNotRepeatItsFirstByte() {
        val marker = marker(AccessorySync.SYNC, earlier)
        assertEquals(AccessorySync.MARKER_HEAD.length + 2 + AccessorySync.ATTEMPT_LENGTH, marker.size)
        assertTrue(marker.drop(1).none { it == marker[0] })
    }
}
