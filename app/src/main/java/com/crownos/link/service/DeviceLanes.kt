package com.crownos.link.service

import android.content.Context
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import android.util.Log
import com.crownos.link.discovery.BleDiscovery
import com.crownos.link.medium.BluetoothLinks
import com.crownos.link.medium.MediumLink
import com.crownos.link.medium.UsbAccessoryConnector
import com.crownos.link.protocol.DeviceClass
import com.crownos.link.protocol.Feature
import com.crownos.link.runtime.DeviceRepository
import com.crownos.link.runtime.LltsRuntime
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

@Singleton
class DeviceLanes @Inject constructor(
    @ApplicationContext context: Context,
    private val discovery: BleDiscovery,
    private val devices: DeviceRepository,
    private val runtime: LltsRuntime,
) : ServiceFeature {
    private val usb = UsbLane(UsbAccessoryConnector(context))
    private val bluetooth = BluetoothLinks(context)
    private var job: Job? = null

    override fun start(scope: CoroutineScope) {
        if (job != null) return
        job = scope.launch(Dispatchers.IO) {
            devices.devices.map { peers ->
                peers.singleOrNull {
                    it.connected && it.deviceClass == DeviceClass.Computer && it.allows(Feature.Files)
                }?.id
            }.distinctUntilChanged().collectLatest { peer ->
                if (peer != null) serve(peer)
            }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun serve(peer: String) = coroutineScope {
        launch { usb.serve { link -> pump(peer, link) } }
        for (lowEnergy in listOf(false, true)) launch {
            var lastError: String? = null
            while (currentCoroutineContext().isActive) {
                try {
                    val listener = if (lowEnergy) bluetooth.listenL2cap(false) else bluetooth.listenRfcomm(true)
                    listener.use {
                        lastError = null
                        if (lowEnergy) discovery.setConnectable(true)
                        try {
                            while (currentCoroutineContext().isActive) {
                                listener.psm?.let { runtime.advertiseL2cap(peer, it) }
                                val connection = listener.accept(2000) ?: continue
                                connection.use { link -> pump(peer, link) }
                            }
                        } finally {
                            if (lowEnergy) {
                                runtime.advertiseL2cap(peer, 0)
                                discovery.setConnectable(false)
                            }
                        }
                    }
                } catch (failure: IOException) {
                    if (failure.message != lastError) Log.i(TAG, "Bluetooth lane unavailable", failure)
                    lastError = failure.message
                    delay(5000)
                }
            }
        }
        Unit
    }

    private suspend fun pump(peer: String, link: MediumLink) {
        val descriptor = try {
            runtime.openLane(peer, link.kind.mediumByte)
        } catch (failure: RuntimeException) {
            Log.d(TAG, "File session closed", failure)
            return
        }
        descriptor.use { socket ->
            val incoming = ParcelFileDescriptor.AutoCloseInputStream(socket)
            val outgoing = ParcelFileDescriptor.AutoCloseOutputStream(ParcelFileDescriptor.dup(socket.fileDescriptor))
            suspendCancellableCoroutine { done ->
                fun stopBoth() {
                    runCatching { Os.shutdown(socket.fileDescriptor, OsConstants.SHUT_RDWR) }
                    runCatching { outgoing.close() }
                    link.close()
                }
                done.invokeOnCancellation { stopBoth() }
                fun copy(source: InputStream, destination: OutputStream) {
                    try {
                        val buffer = ByteArray(16 * 1024)
                        while (done.isActive) {
                            val length = source.read(buffer)
                            if (length < 0) break
                            destination.write(buffer, 0, length)
                            destination.flush()
                        }
                    } catch (_: IOException) {
                        // Closing either half wakes the other pump.
                    } finally {
                        stopBoth()
                    }
                }
                thread(name = "llts-device-input", isDaemon = true) { copy(link.input, outgoing) }
                thread(name = "llts-device-output", isDaemon = true) {
                    try {
                        copy(incoming, link.output)
                    } finally {
                        runCatching { incoming.close() }
                        done.resume(Unit)
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "DeviceLanes"
    }
}
