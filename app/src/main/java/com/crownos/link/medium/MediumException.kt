package com.crownos.link.medium

import java.io.IOException

class MediumException(val reason: Reason, message: String, cause: Throwable? = null) : IOException(message, cause) {
    enum class Reason {
        /** A runtime permission is not granted, or the user refused USB access. */
        PermissionMissing,
        BluetoothOff,
        AccessoryNotAttached,

        /** An earlier link still holds the accessory. It is free when its blocked read returns. */
        AccessoryBusy,
    }
}
