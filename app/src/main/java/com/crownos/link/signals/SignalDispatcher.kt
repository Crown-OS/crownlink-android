package com.crownos.link.signals

import android.util.Log
import com.crownos.link.llts.LltsEvent
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.RequestError
import com.crownos.link.protocol.Signals
import com.crownos.link.runtime.LltsRuntime
import com.crownos.link.service.ServiceFeature
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SignalDispatcher"
private const val PEER_LOG_CHARS = 8

/** Routes each `signal` event to the [SignalHandler] of its kind, one job per message. */
@Singleton
class SignalDispatcher @Inject constructor(
    private val runtime: LltsRuntime,
    private val gate: FeatureGate,
    private val sender: SignalSender,
    handlers: Set<@JvmSuppressWildcards SignalHandler>,
) : ServiceFeature {
    private data class Running(val peer: String, val request: Long?, val feature: Feature, val job: Job)

    private val byKind: Map<String, SignalHandler> = handlers.flatMap { handler -> handler.kinds.map { it to handler } }.toMap()
    private val running = ConcurrentHashMap<Job, Running>()
    private var jobs: List<Job> = emptyList()

    override fun start(scope: CoroutineScope) {
        if (jobs.isNotEmpty()) return
        jobs = listOf(
            scope.launch { runtime.events.filterIsInstance<LltsEvent.Signal>().collect { dispatch(scope, it) } },
            scope.launch { gate.shared.collect(::cancelUnshared) },
        )
    }

    override fun stop() {
        jobs.forEach { it.cancel() }
        jobs = emptyList()
        running.keys.forEach { it.cancel() }
        running.clear()
    }

    private fun dispatch(scope: CoroutineScope, signal: LltsEvent.Signal) {
        val request = (signal.body as? JsonObject)?.get("request")?.jsonPrimitive?.longOrNull
        if (signal.kind == Signals.RequestCancel.kind) {
            running.values.filter { it.peer == signal.peer && it.request == request }.forEach { it.job.cancel() }
            return
        }
        val handler = byKind[signal.kind]
        val feature = handler?.feature(signal)
        if (handler == null || feature == null) {
            Log.d(TAG, "nothing handles ${signal.kind} from ${signal.peer.take(PEER_LOG_CHARS)}")
            return
        }
        val job = scope.launch(start = CoroutineStart.LAZY) { run(handler, signal, request) }
        running[job] = Running(signal.peer, request, feature, job)
        job.invokeOnCompletion { running.remove(job) }
        job.start()
    }

    private suspend fun run(handler: SignalHandler, signal: LltsEvent.Signal, request: Long?) {
        try {
            handler.handle(signal)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (denied: SecurityException) {
            Log.w(TAG, "${signal.kind} ${request ?: ""} needs a permission this app lacks")
            request?.let { sender.fail(signal.peer, it, RequestError.PERMISSION_DENIED, "a permission the phone needs is not granted") }
        } catch (failure: RuntimeException) {
            Log.w(TAG, "${signal.kind} ${request ?: ""} failed: ${failure::class.simpleName}")
            request?.let { sender.fail(signal.peer, it, RequestError.FAILED, "the phone could not serve the request") }
        }
    }

    private fun cancelUnshared(shared: Map<String, Set<Feature>>) {
        running.values
            .filter { shared[it.peer]?.contains(it.feature) != true }
            .forEach { it.job.cancel() }
    }
}
