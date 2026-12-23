package com.crownos.link.medium

import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream

/**
 * The start of a USB accessory session, as `accessory_sync.rs` on the computer defines it.
 *
 * The accessory is one pipe with no connection state, so bytes of an earlier session can still
 * arrive, and a read that waited when an earlier link closed takes one computer transfer. Each
 * computer attempt has a random attempt id, and each marker carries it. The computer sends [SYNC]
 * until it reads [ACK] with its attempt id, then sends [GO]. This end drops every byte up to a
 * [SYNC] and answers one [ACK]. Until [GO], it answers each [SYNC] with a different attempt id
 * again, because the computer can stop after [ACK] and start again. After a [GO] with the
 * attempt id answered last, every byte belongs to the new session.
 */
internal object AccessorySync {
    const val MARKER_HEAD = "CrownLink-AOA-"
    const val SYNC = "S2"
    const val ACK = "A2"
    const val GO = "G2"
    const val ATTEMPT_LENGTH = 16

    private val head = MARKER_HEAD.toByteArray(Charsets.US_ASCII)

    /** Blocks until the computer starts a session. Throws `IOException` when the accessory goes. */
    fun startSession(input: InputStream, output: OutputStream) {
        var answered: String? = null
        while (true) {
            val marker = input.nextMarker()
            val kind = marker.take(SYNC.length)
            val attempt = marker.drop(SYNC.length)
            if (kind == SYNC && attempt != answered) {
                output.write(marker(ACK, attempt))
                output.flush()
                answered = attempt
            } else if (kind == GO && attempt == answered) {
                return
            }
        }
    }

    fun marker(kind: String, attempt: String): ByteArray =
        (MARKER_HEAD + kind + attempt).toByteArray(Charsets.US_ASCII)

    /**
     * The kind and the attempt id of the next marker. The first byte of the head is not in the
     * rest of a marker, so a failed partial match can only start again at the current byte.
     */
    private fun InputStream.nextMarker(): String {
        var headMatched = 0
        val tail = StringBuilder()
        while (true) {
            val byte = read()
            if (byte < 0) throw closedEarly()
            if (headMatched == head.size) {
                if (fitsTail(tail.length, byte.toChar())) {
                    tail.append(byte.toChar())
                    if (tail.length == SYNC.length + ATTEMPT_LENGTH) return tail.toString()
                    continue
                }
                headMatched = 0
                tail.clear()
            }
            headMatched = when {
                byte.toByte() == head[headMatched] -> headMatched + 1
                byte.toByte() == head[0] -> 1
                else -> 0
            }
        }
    }

    private fun fitsTail(position: Int, character: Char): Boolean = when (position) {
        0 -> listOf(SYNC, ACK, GO).any { it[0] == character }
        1 -> character == SYNC[1]
        else -> character in '0'..'9' || character in 'a'..'f'
    }

    private fun closedEarly() = EOFException("the accessory closed before the session started")
}
