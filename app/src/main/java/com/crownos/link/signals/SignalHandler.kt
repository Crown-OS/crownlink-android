package com.crownos.link.signals

import com.crownos.link.llts.LltsEvent
import com.crownos.link.protocol.Feature

/** Answers some application messages a peer sends this phone. */
interface SignalHandler {
    /** The message kinds this handler takes, such as `"ListConversationsV1"`. */
    val kinds: Set<String>

    /** The feature `signal` serves; its job is cancelled once the peer stops sharing it. */
    fun feature(signal: LltsEvent.Signal): Feature?

    /** Runs in its own job. A [SecurityException] is answered as a missing permission. */
    suspend fun handle(signal: LltsEvent.Signal)
}
