package com.crownos.link.medium

import java.util.UUID

/**
 * The values that the computer side keeps in `crownlink-linux/src/peer/medium`. A test on that
 * side reads this file and fails when the two differ.
 */
object MediumContract {
    /** The RFCOMM service that the computer publishes. The phone dials it. */
    val COMPUTER_RFCOMM_SERVICE: UUID = UUID.fromString("5f3c8e1a-2b7d-4c9e-8a41-6d2f0b7e9c13")

    /** The RFCOMM service that the phone publishes. The computer dials it. */
    val PHONE_RFCOMM_SERVICE: UUID = UUID.fromString("a8d24f6b-91c3-4e57-b0f8-3c6e2d9a7b45")

    const val RFCOMM_SERVICE_NAME = "CrownLink"

    /** Must match `res/xml/crownlink_accessory_filter.xml`, or Android does not start this app. */
    const val ACCESSORY_MANUFACTURER = "CrownOS"
    const val ACCESSORY_MODEL = "CrownLink"
    const val ACCESSORY_VERSION = "1"

    /**
     * The size of one read or write request of the Android accessory driver (`BULK_BUFFER_SIZE`
     * in `f_accessory.c`). A smaller read loses the rest of the USB transfer.
     */
    const val ACCESSORY_REQUEST_BYTES = 16 * 1024

    /**
     * The size of one write to the accessory. The driver cuts a write into 16 KiB requests, and
     * adds a zero-length packet only after the last one, so a larger write costs the computer
     * fewer empty transfers.
     */
    const val ACCESSORY_WRITE_BYTES = 64 * 1024

    /** The size of one write to an RFCOMM socket. Larger writes take no fewer radio frames. */
    const val RFCOMM_WRITE_BYTES = 16 * 1024
}
