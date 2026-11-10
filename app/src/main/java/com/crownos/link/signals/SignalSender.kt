package com.crownos.link.signals

import com.crownos.link.llts.LltsEvent
import com.crownos.link.protocol.RequestDone
import com.crownos.link.protocol.RequestError
import com.crownos.link.protocol.RequestFailed
import com.crownos.link.protocol.SignalType
import com.crownos.link.protocol.Signals
import com.crownos.link.runtime.LltsRuntime
import com.crownos.link.runtime.SignalOutcome
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

private const val WRITABLE_WAIT_MILLIS = 15_000L

@Singleton
class SignalSender @Inject constructor(private val runtime: LltsRuntime) {
    /** Sends `body`, waiting for the peer's queue to drain whenever it is full. */
    suspend fun <T> send(peer: String, type: SignalType<T>, body: T): SignalOutcome {
        val json = type.encode(body).toString()
        while (true) {
            val outcome = coroutineScope {
                val writable = async(start = CoroutineStart.UNDISPATCHED) {
                    runtime.events.filterIsInstance<LltsEvent.Writable>().first { it.peer == peer }
                }
                val outcome = runtime.sendSignal(peer, type.kind, json)
                val drained = outcome == SignalOutcome.QueueFull && withTimeoutOrNull(WRITABLE_WAIT_MILLIS) { writable.await() } != null
                writable.cancel()
                if (outcome == SignalOutcome.QueueFull && !drained) SignalOutcome.Refused else outcome
            }
            if (outcome != SignalOutcome.QueueFull) return outcome
        }
    }

    suspend fun fail(peer: String, request: Long, error: RequestError, detail: String): SignalOutcome =
        send(peer, Signals.RequestFailed, RequestFailed(request, error, detail))

    suspend fun done(peer: String, request: Long, reference: String?): SignalOutcome =
        send(peer, Signals.RequestDone, RequestDone(request, reference))
}
