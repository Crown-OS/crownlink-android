package com.crownos.link.signals

import com.crownos.link.permissions.PermissionChanges
import com.crownos.link.protocol.Feature
import com.crownos.link.service.ServiceFeature
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.EnumMap
import javax.inject.Inject
import javax.inject.Singleton

private const val DEBOUNCE_MILLIS = 300L

/**
 * Pushes each collection's counters to every peer sharing its feature: when they change, and
 * whenever a peer gains the feature (connection, renegotiation, a toggle on either side).
 */
@Singleton
class CountersPublisher @Inject constructor(
    private val gate: FeatureGate,
    private val sender: SignalSender,
    private val permissions: PermissionChanges,
    sources: Set<@JvmSuppressWildcards CounterSource>,
) : ServiceFeature {
    private val sources: Map<Feature, CounterSource> = sources.associateBy { it.feature }
    private val pending = EnumMap<Feature, Job>(Feature::class.java)
    private var scope: CoroutineScope? = null
    private var watchers: List<Job> = emptyList()

    override fun start(scope: CoroutineScope) {
        if (watchers.isNotEmpty()) return
        this.scope = scope
        val sharing = scope.launch {
            var previous = emptyMap<String, Set<Feature>>()
            gate.shared.collect { shared ->
                shared.forEach { (peer, features) ->
                    val gained = features - previous[peer].orEmpty()
                    gained.mapNotNull(sources::get).forEach { source -> launch(Dispatchers.IO) { source.read()?.send(sender, peer) } }
                }
                previous = shared
            }
        }
        val granted = scope.launch { permissions.version.drop(1).collect { this@CountersPublisher.sources.keys.forEach(::changed) } }
        watchers = listOf(sharing, granted)
    }

    override fun stop() {
        watchers.forEach { it.cancel() }
        watchers = emptyList()
        synchronized(pending) {
            pending.values.forEach { it.cancel() }
            pending.clear()
        }
        scope = null
    }

    /** The collection of `feature` changed; its counters go out once changes settle. */
    fun changed(feature: Feature) {
        val running = scope ?: return
        val source = sources[feature] ?: return
        synchronized(pending) {
            pending.remove(feature)?.cancel()
            pending[feature] = running.launch(Dispatchers.IO) {
                delay(DEBOUNCE_MILLIS)
                val peers = gate.peersSharing(feature)
                if (peers.isEmpty()) return@launch
                val counted = source.read() ?: return@launch
                peers.forEach { counted.send(sender, it) }
            }
        }
    }
}
