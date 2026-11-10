package com.crownos.link.files

import com.crownos.fileshare.ffsp.Ffsp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.concurrent.thread

private const val IDLE_TIMEOUT_MILLIS = 60_000L

/** Dials a computer's ffsp listener with a fresh engine and offers it one file. */
class FfspOffer(private val deviceName: String, private val stateDirectory: File) {
    /** `null` once the computer has the whole file, otherwise why it does not. Blocks while the transfer runs. */
    suspend fun send(address: String, file: File, onProgress: (delivered: Long, total: Long) -> Unit): String? {
        val inbox = File(stateDirectory, "inbox").apply { mkdirs() }
        val handle = Ffsp.nativeStart(deviceName, inbox.absolutePath, stateDirectory.absolutePath)
        if (handle == 0L) return "The file service did not start"
        val events = Channel<FfspEvent>(Channel.UNLIMITED)
        thread(name = "ffsp-offer-events", isDaemon = true) {
            while (true) {
                val text = Ffsp.nativeNextEvent(handle) ?: break
                FfspEvent.parse(text)?.let(events::trySend)
            }
            events.close()
        }
        return try {
            Ffsp.nativeDialLan(handle, address) ?: follow(handle, events, file, onProgress)
        } finally {
            Ffsp.nativeStop(handle)
        }
    }

    private suspend fun follow(handle: Long, events: Channel<FfspEvent>, file: File, onProgress: (Long, Long) -> Unit): String? {
        while (true) {
            val event = withTimeoutOrNull(IDLE_TIMEOUT_MILLIS) { events.receiveCatching().getOrNull() }
                ?: return "The computer stopped answering"
            when (event) {
                is FfspEvent.LinkSettled -> {
                    if (!event.accepted) return "The computer is not trusted for files; pair it again"
                    Ffsp.nativeOffer(handle, event.device, file.absolutePath)?.let { return it }
                }
                is FfspEvent.Offered -> Ffsp.nativeRespond(handle, event.device, event.transfer, false)
                is FfspEvent.Progress -> onProgress(event.deliveredBytes, event.totalBytes)
                is FfspEvent.Finished -> return if (event.completed) null else "The transfer ${event.outcome.lowercase()}"
                is FfspEvent.Failed -> return event.reason
            }
        }
    }
}
