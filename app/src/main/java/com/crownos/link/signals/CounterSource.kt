package com.crownos.link.signals

import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.SignalType
import com.crownos.link.runtime.SignalOutcome
import java.util.concurrent.atomic.AtomicLong

/** A counters message ready to send. */
class Counted<T>(private val type: SignalType<T>, private val body: T) {
    suspend fun send(sender: SignalSender, peer: String): SignalOutcome = sender.send(peer, type, body)
}

/** The counters of one feature's collection, which [CountersPublisher] pushes to every peer sharing it. */
interface CounterSource {
    val feature: Feature

    /** `null` while the phone cannot read the collection, such as without its permission. */
    fun read(): Counted<*>?
}

/** A collection revision that only grows, seeded from the clock so it moves on across restarts. */
class Revision {
    private val value = AtomicLong(System.currentTimeMillis())

    val current: Long get() = value.get()

    fun bump(): Long = value.updateAndGet { maxOf(it + 1, System.currentTimeMillis()) }
}
