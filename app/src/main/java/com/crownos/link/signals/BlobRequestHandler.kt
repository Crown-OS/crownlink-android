package com.crownos.link.signals

import com.crownos.link.llts.LltsEvent
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.RequestError
import com.crownos.link.protocol.Signals
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Answers `FetchBlobV1`. This build's llts library has no blob lane to stream bytes on, so every
 * fetch is refused as unsupported, which is also what the counters' capabilities announce.
 */
@Singleton
class BlobRequestHandler @Inject constructor(private val sender: SignalSender) : SignalHandler {
    override val kinds = setOf(Signals.FetchBlob.kind)

    override fun feature(signal: LltsEvent.Signal): Feature? =
        (signal.body as? JsonObject)?.get("feature")?.jsonPrimitive?.intOrNull?.let(Feature::fromBit)

    override suspend fun handle(signal: LltsEvent.Signal) {
        val fetch = Signals.FetchBlob.decode(signal.body) ?: return
        sender.fail(signal.peer, fetch.request, RequestError.UNSUPPORTED, "this phone cannot stream blobs yet")
    }
}
