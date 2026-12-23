package com.crownos.link.medium

import android.bluetooth.BluetoothSocket
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

/** A connected RFCOMM socket or LE L2CAP channel. [close] wakes a blocked read at once. */
class BluetoothSocketLink internal constructor(
    private val socket: BluetoothSocket,
    override val kind: LinkKind,
) : MediumLink {
    private val closed = AtomicBoolean(false)

    override val isClosed: Boolean get() = closed.get()

    override val input: InputStream = socket.inputStream

    /** An L2CAP channel takes one service data unit for each write. */
    override val output: OutputStream = PacketOutputStream(socket.outputStream, writeBytes(socket, kind))

    /** The address of the other device, for logs and for matching the link to a peer. */
    val remoteAddress: String get() = socket.remoteDevice.address

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { socket.close() }
    }
}

/** Android cuts a longer L2CAP write itself, so an unknown unit size only costs a log line. */
private fun writeBytes(socket: BluetoothSocket, kind: LinkKind): Int {
    val transmitUnit = if (kind == LinkKind.BluetoothL2cap) socket.maxTransmitPacketSize else 0
    return if (transmitUnit > 0) transmitUnit else MediumContract.RFCOMM_WRITE_BYTES
}
