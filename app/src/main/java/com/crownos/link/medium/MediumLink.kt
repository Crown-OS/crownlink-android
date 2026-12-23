package com.crownos.link.medium

import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream

/** The physical medium under a link. [mediumByte] is the llts-multipath `Medium` byte. */
enum class LinkKind(val mediumByte: Int) {
    UsbAccessory(4),
    BluetoothRfcomm(6),
    BluetoothL2cap(7),
}

/**
 * One physical connection as two blocking byte streams.
 *
 * Read [input] on one thread and write [output] on another. Call `output.flush()` after each
 * group of frames: the output holds bytes until a flush or until its packet is full. End of
 * stream or an `IOException` from either stream means that the connection is gone.
 *
 * [close] is safe to call from any thread and more than once. It wakes a blocked Bluetooth read
 * at once. A blocked USB read wakes when the computer sends any bytes or the cable is removed,
 * because the accessory driver ignores a close while a read waits.
 */
interface MediumLink : Closeable {
    val kind: LinkKind
    val input: InputStream
    val output: OutputStream
    val isClosed: Boolean
}
