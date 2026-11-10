package com.crownos.link.signals

import com.crownos.link.protocol.RequestError
import com.crownos.link.protocol.SignalType
import com.crownos.link.runtime.SignalOutcome
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PageResponder @Inject constructor(private val sender: SignalSender) {
    /**
     * Sends `page`, halving it whenever llts finds it too large for one message, down to a single
     * item; a page that cannot shrink further is answered `TOO_LARGE`.
     */
    suspend fun <T, P> respond(
        peer: String,
        request: Long,
        type: SignalType<P>,
        page: PageCollector<T>,
        build: (items: List<T>, next: String?) -> P,
    ) {
        if (page.oversized) {
            sender.fail(peer, request, RequestError.TOO_LARGE, "one item is larger than a page")
            return
        }
        var items = page.items
        var truncated = false
        while (true) {
            val next = if (truncated || page.hasMore) items.lastOrNull()?.cursor else null
            when (sender.send(peer, type, build(items.map { it.item }, next))) {
                SignalOutcome.TooLarge -> if (items.size > 1) {
                    items = items.subList(0, items.size / 2)
                    truncated = true
                } else {
                    sender.fail(peer, request, RequestError.TOO_LARGE, "one item is larger than a message")
                    return
                }
                SignalOutcome.Refused, SignalOutcome.QueueFull -> {
                    sender.fail(peer, request, RequestError.FAILED, "the phone could not send the page")
                    return
                }
                SignalOutcome.Sent -> return
            }
        }
    }
}
