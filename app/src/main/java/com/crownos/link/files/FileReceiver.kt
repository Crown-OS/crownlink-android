package com.crownos.link.files

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Immutable
import com.crownos.link.commands.PeerCommandHandler
import com.crownos.link.llts.LltsEvent
import com.crownos.link.protocol.PeerCommand
import com.crownos.link.runtime.DeviceRepository
import com.crownos.link.runtime.LltsRuntime
import com.crownos.link.service.ServiceFeature
import com.crownos.link.settings.AppPreferences
import com.crownos.fileshare.ffsp.Ffsp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.thread

private const val TAG = "FileReceiver"
private const val FFSP_PORT = 7423
private const val OFFER_TIMEOUT_MILLIS = 30_000L
private const val RECENT_LIMIT = 20

@Immutable
data class IncomingTransfer(
    val peer: String,
    val peerName: String,
    val fileName: String?,
    val deliveredBytes: Long,
    val totalBytes: Long,
    val failure: String? = null,
    val transferId: Long = 0,
) {
    val fraction: Float get() = if (totalBytes > 0) deliveredBytes.toFloat() / totalBytes else 0f
}

@Immutable
data class ReceivedFile(val peer: String, val name: String, val uri: Uri, val bytes: Long)

@Singleton
class FileReceiver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val runtime: LltsRuntime,
    private val devices: DeviceRepository,
    private val preferences: AppPreferences,
    private val notifications: TransferNotifications,
    private val slot: FfspSlot,
) : ServiceFeature, PeerCommandHandler {
    private val currentState = MutableStateFlow<IncomingTransfer?>(null)
    val current: StateFlow<IncomingTransfer?> = currentState.asStateFlow()

    private val laneState = MutableStateFlow<Map<Long, IncomingTransfer>>(emptyMap())
    val receiving = laneState.asStateFlow()

    fun cancel(transfer: IncomingTransfer) {
        if (transfer.transferId != 0L) runtime.cancelFile(transfer.peer, transfer.transferId)
    }

    private val recentState = MutableStateFlow<List<ReceivedFile>>(emptyList())
    val recent: StateFlow<List<ReceivedFile>> = recentState.asStateFlow()

    private val verifiedInbox = File(context.filesDir, "llts/received")
    private val publishing = Mutex()
    private val stateDirectory = File(context.filesDir, "ffsp")
    private val inbox = File(stateDirectory, "inbox")
    private var scope: CoroutineScope? = null
    private var offers: Job? = null
    private var watchdog: Job? = null
    @Volatile
    private var handle = 0L
    @Volatile
    private var holdsSlot = false
    @Volatile
    private var offered: List<OfferedFile> = emptyList()

    override fun start(scope: CoroutineScope) {
        if (offers != null) return
        this.scope = scope
        offers = scope.launch {
            launch(Dispatchers.IO) {
                verifiedInbox.listFiles()?.filter { it.isFile && !it.isHidden }?.forEach { file ->
                    publishVerified(LltsEvent.FileReceived("", file.absolutePath))
                }
            }
            runtime.events.collect { event ->
                when (event) {
                    is LltsEvent.FileOffer -> receive(event)
                    is LltsEvent.FileReceiving -> {
                        val name = devices.devices.value.firstOrNull { it.id == event.peer }?.name ?: "Your computer"
                        val transfer = IncomingTransfer(event.peer, name, event.name, event.delivered, event.total, transferId = event.transferId)
                        laneState.update { it + (event.transferId to transfer) }
                    }
                    is LltsEvent.FileFailed -> if (event.source == null && event.transferId != 0L) {
                        laneState.update { it - event.transferId }
                        notifications.failed(event.reason)
                    }
                    is LltsEvent.FileReceived -> {
                        laneState.update { it - event.transferId }
                        launch(Dispatchers.IO) { publishVerified(event) }
                    }
                    else -> Unit
                }
            }
        }
    }

    override fun handle(peer: String, command: PeerCommand): Boolean = command is PeerCommand.FileOffer

    fun dismissFailure() = currentState.update { it?.takeIf { transfer -> transfer.failure == null } }

    override fun stop() {
        offers?.cancel()
        offers = null
        laneState.value = emptyMap()
        finish()
    }

    private suspend fun publishVerified(event: LltsEvent.FileReceived) = publishing.withLock {
        val source = runCatching { File(event.path).canonicalFile }.getOrNull() ?: return@withLock
        val folder = runCatching { verifiedInbox.canonicalFile }.getOrNull() ?: return@withLock
        if (source.parentFile != folder || !source.isFile || source.isHidden) return@withLock
        val length = source.length()
        val uri = runCatching { DownloadsPublisher.publish(context, source, source.name) }.getOrNull()
        if (uri == null) {
            notifications.failed("Could not save the file to Downloads")
            return@withLock
        }
        val received = ReceivedFile(event.peer, source.name, uri, length)
        recentState.update { (listOf(received) + it).take(RECENT_LIMIT) }
        val name = devices.devices.value.firstOrNull { it.id == event.peer }?.name ?: "Your computer"
        notifications.received(name, received)
    }

    private fun receive(offer: LltsEvent.FileOffer) {
        if (currentState.value?.failure == null && currentState.value != null) return
        val name = devices.devices.value.firstOrNull { it.id == offer.peer }?.name ?: "Your computer"
        currentState.value = IncomingTransfer(offer.peer, name, null, 0, 0)
        val host = offer.host ?: return fail("$name did not say where to fetch the file from")
        scope?.launch(Dispatchers.IO) { connect(host) }
    }

    private fun connect(host: String) {
        if (!slot.tryAcquire()) return fail("The phone is busy sending a file; send this one again when it is done")
        holdsSlot = true
        inbox.mkdirs()
        val started = Ffsp.nativeStart(preferences.deviceName.value, inbox.absolutePath, stateDirectory.absolutePath)
        if (started == 0L) return fail("The file service did not start")
        handle = started
        thread(name = "ffsp-events", isDaemon = true) {
            while (true) {
                val text = Ffsp.nativeNextEvent(started) ?: break
                FfspEvent.parse(text)?.let(::onEvent)
            }
        }
        val endpoint = if (host.contains(':')) "[$host]:$FFSP_PORT" else "$host:$FFSP_PORT"
        Ffsp.nativeDialLan(started, endpoint)?.let { return fail(it) }
        watchdog = scope?.launch {
            delay(OFFER_TIMEOUT_MILLIS)
            if (offered.isEmpty()) fail("The computer never sent the file")
        }
    }

    private fun onEvent(event: FfspEvent) {
        when (event) {
            is FfspEvent.LinkSettled -> if (!event.accepted) fail("The computer is not trusted for files; pair it again")
            is FfspEvent.Offered -> {
                offered = event.files
                Ffsp.nativeRespond(handle, event.device, event.transfer, true)?.let { return fail(it) }
                currentState.update { it?.copy(fileName = event.files.firstOrNull()?.name, totalBytes = event.files.sumOf(OfferedFile::length)) }
                currentState.value?.let(notifications::progress)
            }
            is FfspEvent.Progress -> {
                currentState.update { it?.copy(deliveredBytes = event.deliveredBytes, totalBytes = event.totalBytes) }
                currentState.value?.let(notifications::progress)
            }
            is FfspEvent.Finished -> if (event.completed) publish() else fail("The transfer ${event.outcome.lowercase()}")
            is FfspEvent.Failed -> fail(event.reason)
        }
    }

    private fun publish() {
        val transfer = currentState.value ?: return
        val saved = offered.mapNotNull { file ->
            val source = File(inbox, file.name).takeIf(File::isFile) ?: return@mapNotNull null
            DownloadsPublisher.publish(context, source, file.name)?.let { ReceivedFile(transfer.peer, file.name, it, file.length) }
        }
        recentState.update { (saved + it).take(RECENT_LIMIT) }
        saved.forEach { notifications.received(transfer.peerName, it) }
        currentState.value = null
        notifications.clearProgress()
        finish()
    }

    private fun fail(reason: String) {
        Log.w(TAG, reason)
        currentState.update { it?.copy(failure = reason) }
        notifications.failed(reason)
        finish()
    }

    private fun finish() {
        watchdog?.cancel()
        watchdog = null
        offered = emptyList()
        val running = handle
        handle = 0L
        if (running != 0L) Ffsp.nativeStop(running)
        if (holdsSlot) {
            holdsSlot = false
            slot.release()
        }
    }
}
