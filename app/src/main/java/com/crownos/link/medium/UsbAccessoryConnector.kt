package com.crownos.link.medium

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.os.Build
import java.io.Closeable
import java.util.concurrent.atomic.AtomicInteger

private const val OPEN_ATTEMPTS = 10
private const val OPEN_RETRY_MILLIS = 200L

/** Finds, grants and opens the accessory that a CrownLink computer starts. */
class UsbAccessoryConnector(context: Context) {
    private val context = context.applicationContext
    private val usbManager: UsbManager? = context.getSystemService(UsbManager::class.java)
    private val permissionAction = "${context.packageName}.medium.USB_ACCESSORY_PERMISSION"
    private val permissionRequests = AtomicInteger()

    /** The attached CrownLink accessory, for example after the app starts with the cable in. */
    fun attachedAccessory(): UsbAccessory? = usbManager?.accessoryList?.firstOrNull(::isCrownLink)

    fun hasPermission(accessory: UsbAccessory): Boolean = usbManager?.hasPermission(accessory) == true

    /**
     * Asks the user for access to [accessory]. [onResult] runs once, on the main thread.
     * Not needed for an accessory from [UsbAccessoryAttachments]: Android grants that one.
     */
    fun requestPermission(accessory: UsbAccessory, onResult: (granted: Boolean) -> Unit) {
        val manager = usbManager ?: return onResult(false)
        // One action for each request, so one answer does not finish another request.
        val action = "$permissionAction.${permissionRequests.incrementAndGet()}"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                context.unregisterReceiver(this)
                onResult(intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false))
            }
        }
        context.registerPrivateReceiver(receiver, IntentFilter(action))
        // Mutable, because the system adds the result to the intent. Explicit, because Android 14
        // refuses a mutable implicit intent.
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val permissionIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(action).setPackage(context.packageName),
            mutable or PendingIntent.FLAG_ONE_SHOT,
        )
        manager.requestPermission(accessory, permissionIntent)
    }

    /**
     * Opens [accessory] and waits until the computer starts a session on it (see [AccessorySync]).
     * Call it off the main thread. It blocks until the computer sends its first marker, and
     * throws `IOException` when the accessory is removed first. While a read of an earlier link
     * still holds the accessory, the open tries again for up to about two seconds.
     */
    fun open(accessory: UsbAccessory): UsbAccessoryLink {
        val link = openDescriptor(accessory)
        try {
            AccessorySync.startSession(link.input, link.output)
        } catch (failure: Throwable) {
            link.close()
            throw failure
        }
        return link
    }

    private fun openDescriptor(accessory: UsbAccessory): UsbAccessoryLink {
        val manager = usbManager
            ?: throw MediumException(MediumException.Reason.AccessoryNotAttached, "this phone has no USB accessory support")
        if (!manager.hasPermission(accessory)) {
            throw MediumException(MediumException.Reason.PermissionMissing, "no access to the USB accessory")
        }
        repeat(OPEN_ATTEMPTS) {
            val descriptor = try {
                manager.openAccessory(accessory)
            } catch (error: SecurityException) {
                throw MediumException(MediumException.Reason.PermissionMissing, "no access to the USB accessory", error)
            } catch (error: IllegalArgumentException) {
                throw MediumException(MediumException.Reason.AccessoryNotAttached, "the USB accessory is not attached", error)
            }
            if (descriptor != null) return UsbAccessoryLink(descriptor)
            if (attachedAccessory() == null) {
                throw MediumException(MediumException.Reason.AccessoryNotAttached, "the USB accessory is not attached")
            }
            Thread.sleep(OPEN_RETRY_MILLIS)
        }
        throw MediumException(MediumException.Reason.AccessoryBusy, "an earlier link still holds the USB accessory")
    }

    /**
     * Calls [onDetached] on the main thread when a CrownLink accessory is removed. Close the
     * result to stop. Close the link of that accessory from the callback.
     */
    fun watchDetach(onDetached: (UsbAccessory) -> Unit): Closeable {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                val accessory = accessoryExtra(intent)
                if (accessory != null && isCrownLink(accessory)) onDetached(accessory)
            }
        }
        context.registerPrivateReceiver(receiver, IntentFilter(UsbManager.ACTION_USB_ACCESSORY_DETACHED))
        return Closeable { runCatching { context.unregisterReceiver(receiver) } }
    }

    companion object {
        /** The typed `getParcelableExtra` is not reliable on Android 13, so it is used from 14. */
        fun accessoryExtra(intent: Intent): UsbAccessory? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY, UsbAccessory::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY)
            }

        fun isCrownLink(accessory: UsbAccessory): Boolean =
            accessory.manufacturer == MediumContract.ACCESSORY_MANUFACTURER &&
                accessory.model == MediumContract.ACCESSORY_MODEL &&
                accessory.version == MediumContract.ACCESSORY_VERSION
    }
}
