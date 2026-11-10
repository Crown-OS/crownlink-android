package com.crownos.link.signals

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.crownos.link.protocol.ProtocolJson

/** One page item and the cursor that resumes right after it. */
data class Keyed<T>(val item: T, val cursor: String)

/**
 * Fills one page while it stays within [WireLimits.PAGE_BUDGET_BYTES] and the requested count,
 * so a reader stops iterating its provider cursor as soon as [offer] returns `false`.
 */
class PageCollector<T>(private val serializer: KSerializer<T>, requestedLimit: Int) {
    private val limit = requestedLimit.coerceIn(1, WireLimits.MAX_PAGE_ITEMS)
    private val collected = ArrayList<Keyed<T>>()
    private var bytes = 0

    val items: List<Keyed<T>> get() = collected

    /** Whether items remain after this page. */
    var hasMore = false
        private set

    /** The first item alone breaks the budget: the request is answered `TOO_LARGE`. */
    var oversized = false
        private set

    fun offer(item: T, cursor: String): Boolean {
        if (collected.size >= limit) {
            hasMore = true
            return false
        }
        val size = estimatedBytes(ProtocolJson.encodeToJsonElement(serializer, item)) + ITEM_OVERHEAD_BYTES
        if (bytes + size > WireLimits.PAGE_BUDGET_BYTES) {
            oversized = collected.isEmpty()
            hasMore = true
            return false
        }
        collected += Keyed(item, cursor)
        bytes += size
        return true
    }

    companion object {
        private const val ITEM_OVERHEAD_BYTES = 24
        private const val LIST_ELEMENT_BYTES = 8

        /** UTF-8 bytes of every string, plus a few bytes per list element. */
        fun estimatedBytes(element: JsonElement): Int = when (element) {
            is JsonPrimitive -> if (element.isString) element.content.toByteArray(Charsets.UTF_8).size else 0
            is JsonArray -> element.sumOf { estimatedBytes(it) + LIST_ELEMENT_BYTES }
            is JsonObject -> element.values.sumOf(::estimatedBytes)
        }
    }
}
