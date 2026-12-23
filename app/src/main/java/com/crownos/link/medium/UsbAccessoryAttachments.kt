package com.crownos.link.medium

import android.hardware.usb.UsbAccessory
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Accessories that Android gave to [UsbAccessoryActivity]. Android grants access to an accessory
 * that it starts this app for, so a listener can call [UsbAccessoryConnector.open] at once.
 */
object UsbAccessoryAttachments {
    fun interface Listener {
        fun onAttached(accessory: UsbAccessory)
    }

    private val listeners = CopyOnWriteArraySet<Listener>()

    /** The listener runs on the main thread. Open the link on another thread. */
    fun addListener(listener: Listener) {
        listeners += listener
    }

    fun removeListener(listener: Listener) {
        listeners -= listener
    }

    internal fun attached(accessory: UsbAccessory) {
        listeners.forEach { it.onAttached(accessory) }
    }
}
