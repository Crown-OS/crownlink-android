package com.crownos.link.files

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Immutable
import com.crownos.link.di.ApplicationScope
import com.crownos.link.llts.LltsEvent
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.FilePush
import com.crownos.link.protocol.Signals
import com.crownos.link.runtime.SignalOutcome
import com.crownos.link.settings.AppPreferences
import com.crownos.link.signals.FeatureGate
import com.crownos.link.signals.SignalHandler
import com.crownos.link.signals.SignalSender
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

private const val TAG = "FilePusher"
private const val ACCEPT_TIMEOUT_MILLIS = 90_000L
private const val FFSP_TRANSFER_IDS = 1L shl 32

@Immutable
data class OutgoingTransfer(
    val peer: String,
    val peerName: String,
    val fileName: String,
    val deliveredBytes: Long,
    val totalBytes: Long,
    val waiting: Boolean,
    val failure: String? = null,
) {
    val fraction: Float get() = if (totalBytes > 0) deliveredBytes.toFloat() / totalBytes else 0f
}

/**
 * Sends files to a computer: announces each with `FilePushV1`, and once the computer answers
 * `FileListeningV1` with the address its ffsp receiver bound, dials it and offers the file.
 * Files go one at a time, in the order they were handed over.
 */
@Singleton
class FilePusher @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val scope: CoroutineScope,
    private val sender: SignalSender,
    private val gate: FeatureGate,
    private val preferences: AppPreferences,
    private val slot: FfspSlot,
    private val notifications: TransferNotifications,
) : SignalHandler {
    private data class Announcement(val peer: String, val transferId: Long)

    private val listeners = ConcurrentHashMap<Announcement, CompletableDeferred<String>>()
    private val queue = Mutex()
    private val currentState = MutableStateFlow<OutgoingTransfer?>(null)
    val current: StateFlow<OutgoingTransfer?> = currentState.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) { queue.withLock { OutgoingFiles.purge(context) } }
    }

    override val kinds = setOf(Signals.FileListening.kind)

    override fun feature(signal: LltsEvent.Signal) = Feature.Files

    override suspend fun handle(signal: LltsEvent.Signal) {
        val listening = Signals.FileListening.decode(signal.body) ?: return
        listeners[Announcement(signal.peer, listening.ffspTransferId)]?.complete(listening.address)
    }

    fun sendDocuments(peer: String, documents: List<Uri>): Job = scope.launch(Dispatchers.IO) {
        queue.withLock {
            documents.forEach { uri ->
                val outgoing = OutgoingFiles.copy(context, uri)
                if (outgoing == null) report(transferOf(peer, "A file", 0), "The phone could not read this file") else push(peer, outgoing)
            }
        }
    }

    fun sendFiles(peer: String, files: List<OutgoingFile>): Job = scope.launch(Dispatchers.IO) {
        queue.withLock { files.forEach { push(peer, it) } }
    }

    fun dismissFailure() = currentState.update { it?.takeIf { transfer -> transfer.failure == null } }

    private suspend fun push(peer: String, outgoing: OutgoingFile) {
        val transfer = transferOf(peer, outgoing.name, outgoing.file.length())
        currentState.value = transfer
        notifications.sending(transfer)
        val failure = try {
            deliver(transfer, outgoing.file)
        } finally {
            outgoing.delete()
        }
        if (failure == null) {
            currentState.value = null
            notifications.sent(transfer)
        } else {
            report(transfer, failure)
        }
    }

    private suspend fun deliver(transfer: OutgoingTransfer, file: File): String? {
        if (!gate.allowed(transfer.peer, Feature.Files)) return "${transfer.peerName} does not take files from this phone"
        val announcement = Announcement(transfer.peer, Random.nextLong(1, FFSP_TRANSFER_IDS))
        val listener = CompletableDeferred<String>()
        listeners[announcement] = listener
        try {
            val push = FilePush(announcement.transferId, transfer.fileName, transfer.totalBytes)
            if (sender.send(transfer.peer, Signals.FilePush, push) != SignalOutcome.Sent) return "${transfer.peerName} is not reachable"
            val address = withTimeoutOrNull(ACCEPT_TIMEOUT_MILLIS) { listener.await() } ?: return "The computer did not accept the file"
            currentState.update { it?.copy(waiting = false) }
            slot.acquire()
            try {
                val offer = FfspOffer(preferences.deviceName.value, File(context.filesDir, "ffsp"))
                return withContext(Dispatchers.IO) { offer.send(address, file, ::progress) }
            } finally {
                slot.release()
            }
        } finally {
            listeners.remove(announcement)
        }
    }

    private fun progress(delivered: Long, total: Long) {
        currentState.update { it?.copy(deliveredBytes = delivered, totalBytes = total) }
        currentState.value?.let(notifications::sending)
    }

    private fun transferOf(peer: String, fileName: String, length: Long) =
        OutgoingTransfer(peer, gate.name(peer) ?: "Your computer", fileName, 0, length, waiting = true)

    private fun report(transfer: OutgoingTransfer, failure: String) {
        Log.w(TAG, failure)
        currentState.value = transfer.copy(waiting = false, failure = failure)
        notifications.sendFailed(transfer, failure)
    }
}
