package com.crownos.link.signals

import com.crownos.link.protocol.PageRequest

/** The caps of llts-signaling's `message/limits.rs`, which llts-android enforces on every send. */
object WireLimits {
    const val PAGE_BUDGET_BYTES = 48 * 1024
    const val MAX_PAGE_ITEMS = 200
    const val MAX_INLINE_TEXT_BYTES = 8 * 1024
    const val MAX_CURSOR_BYTES = 256
    const val MAX_SNIPPET_BYTES = 512
    const val MAX_PARTICIPANTS = 32
    const val MAX_CONTACT_FIELDS = 16
    const val MAX_ATTACHMENTS_PER_ITEM = 16
    const val MAX_SEND_TEXT_BYTES = 32 * 1024
    const val MAX_URI_BYTES = 2048
    const val MAX_NAME_BYTES = 255
    const val MAX_MIME_BYTES = 255
    const val MAX_DETAIL_BYTES = 256
}

/** The requested page length within what one page may hold. */
val PageRequest.boundedLimit: Int get() = limit.coerceIn(1, WireLimits.MAX_PAGE_ITEMS)
