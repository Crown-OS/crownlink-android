package com.crownos.link.medium

import android.app.Activity
import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Bundle

/**
 * Android starts this activity when a computer switches the phone to CrownLink accessory mode.
 * Only an activity gets the attach intent, and the intent also grants access to the accessory.
 * It gives the accessory to [UsbAccessoryAttachments] and closes at once.
 */
class UsbAccessoryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        forward(intent)
        finish()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        forward(intent)
    }

    private fun forward(intent: Intent?) {
        if (intent?.action != UsbManager.ACTION_USB_ACCESSORY_ATTACHED) return
        val accessory = UsbAccessoryConnector.accessoryExtra(intent) ?: return
        // The activity is exported, so the extra is checked against what is attached.
        if (!UsbAccessoryConnector.isCrownLink(accessory)) return
        val connector = UsbAccessoryConnector(this)
        val attached = connector.attachedAccessory() ?: return
        if (connector.hasPermission(attached)) UsbAccessoryAttachments.attached(attached)
    }
}
