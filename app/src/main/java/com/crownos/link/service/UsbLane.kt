package com.crownos.link.service

import android.hardware.usb.UsbAccessory
import android.util.Log
import com.crownos.link.medium.MediumLink
import com.crownos.link.medium.UsbAccessoryAttachments
import com.crownos.link.medium.UsbAccessoryConnector
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

internal class UsbLane(private val usb: UsbAccessoryConnector) {
    private val opening = AtomicBoolean()

    suspend fun serve(connected: suspend (MediumLink) -> Unit) {
        val changed = Channel<Unit>(Channel.CONFLATED)
        val listener = UsbAccessoryAttachments.Listener { changed.trySend(Unit) }
        UsbAccessoryAttachments.addListener(listener)
        var permissionRequested = false
        try {
            while (currentCoroutineContext().isActive) {
                val accessory = usb.attachedAccessory()
                try {
                    when {
                        accessory == null -> permissionRequested = false
                        usb.hasPermission(accessory) -> {
                            open(accessory)?.use { link ->
                                usb.watchDetach { link.close() }.use { connected(link) }
                            }
                        }
                        // UsbAccessory.equals reads the serial, which needs USB permission.
                        !permissionRequested -> {
                            permissionRequested = true
                            usb.requestPermission(accessory) { granted ->
                                if (!granted) Log.i(TAG, "USB permission declined")
                                changed.trySend(Unit)
                            }
                        }
                    }
                } catch (failure: IOException) {
                    Log.d(TAG, "USB lane unavailable", failure)
                } catch (failure: SecurityException) {
                    Log.w(TAG, "USB permission unavailable", failure)
                }
                withTimeoutOrNull(1000) { changed.receive() }
            }
        } finally {
            UsbAccessoryAttachments.removeListener(listener)
            changed.close()
        }
    }

    // Android can keep a read blocked until the host sends SYNC or the cable is removed.
    // Only one reader can own this wait, even when the selected peer changes.
    private suspend fun open(accessory: UsbAccessory): MediumLink? {
        if (!opening.compareAndSet(false, true)) return null
        return suspendCancellableCoroutine { continuation ->
            thread(name = "llts-usb-open", isDaemon = true) {
                try {
                    val link = usb.open(accessory)
                    continuation.resume(link) { _, abandoned, _ -> abandoned?.close() }
                } catch (failure: Exception) {
                    continuation.resumeWithException(IOException("USB handshake failed", failure))
                } finally {
                    opening.set(false)
                }
            }
        }
    }

    private companion object {
        const val TAG = "UsbLane"
    }
}
