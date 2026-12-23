package com.crownos.link.medium

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

/** The open USB accessory. Make one with [UsbAccessoryConnector.open]. */
class UsbAccessoryLink internal constructor(private val descriptor: ParcelFileDescriptor) : MediumLink {
    private val closed = AtomicBoolean(false)

    override val kind = LinkKind.UsbAccessory
    override val isClosed: Boolean get() = closed.get()

    override val input: InputStream = AccessoryInputStream(
        readRequest = { buffer, offset, length ->
            try {
                Os.read(descriptor.fileDescriptor, buffer, offset, length)
            } catch (error: ErrnoException) {
                throw IOException("the USB accessory is gone", error)
            }
        },
        isClosed = ::isClosed,
    )

    override val output: OutputStream =
        PacketOutputStream(FileOutputStream(descriptor.fileDescriptor), MediumContract.ACCESSORY_WRITE_BYTES)

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { output.close() }
        runCatching { descriptor.close() }
    }
}
