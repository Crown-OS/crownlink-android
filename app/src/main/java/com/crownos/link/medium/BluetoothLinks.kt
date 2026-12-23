package com.crownos.link.medium

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.Closeable
import java.io.IOException
import java.util.UUID

/**
 * Opens Bluetooth links. Every call checks the runtime permission and throws [MediumException]
 * when it is missing or when Bluetooth is off.
 *
 * `secure = false` (the default) needs no bond and no pairing dialog: llts authenticates and
 * encrypts each lane itself. `secure = true` needs a bond and an encrypted link.
 */
class BluetoothLinks(context: Context) {
    private val context = context.applicationContext

    /** Prepares a dial to the RFCOMM service that the computer publishes over SDP. */
    @SuppressLint("MissingPermission")
    fun dialRfcomm(
        device: BluetoothDevice,
        service: UUID = MediumContract.COMPUTER_RFCOMM_SERVICE,
        secure: Boolean = false,
    ): BluetoothDial {
        requireReady()
        val socket = guarded {
            if (secure) device.createRfcommSocketToServiceRecord(service)
            else device.createInsecureRfcommSocketToServiceRecord(service)
        }
        return BluetoothDial(socket, LinkKind.BluetoothRfcomm, ::stopDiscovery)
    }

    /**
     * Prepares a dial to an LE channel that the computer listens on. [device] must be an LE device,
     * for example from a scan or from `BluetoothAdapter.getRemoteLeDevice`.
     */
    @SuppressLint("MissingPermission")
    fun dialL2cap(device: BluetoothDevice, psm: Int, secure: Boolean = false): BluetoothDial {
        requireReady()
        val socket = guarded {
            if (secure) device.createL2capChannel(psm) else device.createInsecureL2capChannel(psm)
        }
        return BluetoothDial(socket, LinkKind.BluetoothL2cap, ::stopDiscovery)
    }

    /** Publishes [MediumContract.PHONE_RFCOMM_SERVICE] over SDP until the listener closes. */
    @SuppressLint("MissingPermission")
    fun listenRfcomm(secure: Boolean = false): BluetoothListener {
        val adapter = requireReady()
        val server = guarded {
            val name = MediumContract.RFCOMM_SERVICE_NAME
            val service = MediumContract.PHONE_RFCOMM_SERVICE
            if (secure) adapter.listenUsingRfcommWithServiceRecord(name, service)
            else adapter.listenUsingInsecureRfcommWithServiceRecord(name, service)
        }
        return BluetoothListener(server, LinkKind.BluetoothRfcomm) { adapter.isEnabled }
    }

    /** Listens on a free LE PSM. Send [BluetoothListener.psm] to the computer over a lane that is up. */
    @SuppressLint("MissingPermission")
    fun listenL2cap(secure: Boolean = false): BluetoothListener {
        val adapter = requireReady()
        val server = guarded {
            if (secure) adapter.listenUsingL2capChannel() else adapter.listenUsingInsecureL2capChannel()
        }
        return BluetoothListener(server, LinkKind.BluetoothL2cap) { adapter.isEnabled }
    }

    private fun requireReady(): BluetoothAdapter {
        if (!granted(connectPermission)) {
            throw MediumException(MediumException.Reason.PermissionMissing, "$connectPermission is not granted")
        }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) {
            throw MediumException(MediumException.Reason.BluetoothOff, "Bluetooth is off")
        }
        return adapter
    }

    /** A running discovery slows a connect down a lot. Stopping it needs the scan permission. */
    @SuppressLint("MissingPermission")
    private fun stopDiscovery() {
        if (!granted(scanPermission)) return
        runCatching { context.getSystemService(BluetoothManager::class.java)?.adapter?.cancelDiscovery() }
    }

    private fun granted(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private inline fun <T> guarded(open: () -> T): T = try {
        open()
    } catch (error: SecurityException) {
        throw MediumException(MediumException.Reason.PermissionMissing, "Bluetooth refused the request", error)
    }

    private companion object {
        val connectPermission =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else Manifest.permission.BLUETOOTH
        val scanPermission =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_SCAN else Manifest.permission.BLUETOOTH_ADMIN
    }
}

/**
 * A connection that has not opened yet. Close it from another thread to stop [connect]. After
 * [connect] returns, the link owns the socket and [close] does nothing.
 */
class BluetoothDial internal constructor(
    private val socket: BluetoothSocket,
    private val kind: LinkKind,
    private val beforeConnect: () -> Unit,
) : Closeable {
    @Volatile private var handedOver = false

    /** Blocks until the link is open. Throws `IOException` when it fails or when [close] stops it. */
    @SuppressLint("MissingPermission")
    fun connect(): BluetoothSocketLink {
        beforeConnect()
        try {
            socket.connect()
            return BluetoothSocketLink(socket, kind).also { handedOver = true }
        } catch (error: SecurityException) {
            runCatching { socket.close() }
            throw MediumException(MediumException.Reason.PermissionMissing, "Bluetooth refused the connection", error)
        } catch (error: Throwable) {
            runCatching { socket.close() }
            throw error
        }
    }

    override fun close() {
        if (!handedOver) runCatching { socket.close() }
    }
}

/** A Bluetooth server socket. Close it from another thread to stop [accept]. */
class BluetoothListener internal constructor(
    private val server: BluetoothServerSocket,
    private val kind: LinkKind,
    private val isAdapterEnabled: () -> Boolean,
) : Closeable {
    @Volatile private var closed = false

    /** The LE PSM to send to the computer, or `null` for RFCOMM, which the computer finds by UUID. */
    val psm: Int? get() = if (kind == LinkKind.BluetoothL2cap) server.psm else null

    /**
     * Blocks until a device connects, or for [timeoutMillis] when it is positive. Gives `null`
     * when the time runs out. Throws `IOException` when the listener is closed or Bluetooth is
     * off: then make a new listener.
     */
    fun accept(timeoutMillis: Int = -1): BluetoothSocketLink? {
        val started = System.nanoTime()
        val socket = try {
            if (timeoutMillis > 0) server.accept(timeoutMillis) else server.accept()
        } catch (error: IOException) {
            // Android reports a time out and a dead listener with the same exception.
            val waitedMillis = (System.nanoTime() - started) / 1_000_000
            if (timeoutMillis > 0 && waitedMillis >= timeoutMillis / 2 && !closed && isAdapterEnabled()) return null
            if (!isAdapterEnabled()) throw MediumException(MediumException.Reason.BluetoothOff, "Bluetooth is off", error)
            throw error
        }
        return try {
            BluetoothSocketLink(socket, kind)
        } catch (error: Throwable) {
            runCatching { socket.close() }
            throw error
        }
    }

    override fun close() {
        closed = true
        runCatching { server.close() }
    }
}
