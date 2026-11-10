package com.crownos.link.signals

/** `"<date_ms>:<_id>"`: the newest-first keyset position of conversations, calls and voicemails. */
data class TimeCursor(val dateMillis: Long, val id: Long) {
    fun encode() = "$dateMillis:$id"

    /** Whether a row comes after this position in `date DESC, _id DESC` order. */
    fun precedes(dateMillis: Long, id: Long) = dateMillis < this.dateMillis || (dateMillis == this.dateMillis && id < this.id)

    companion object {
        fun parse(text: String?): TimeCursor? {
            val (date, id) = text?.split(':')?.takeIf { it.size == 2 } ?: return null
            return TimeCursor(date.toLongOrNull() ?: return null, id.toLongOrNull() ?: return null)
        }
    }
}

/** `"<sort_key>:<_id>"`, split at the last `:` because sort keys may contain one. */
data class SortKeyCursor(val sortKey: String, val id: Long) {
    fun encode() = "$sortKey:$id"

    companion object {
        fun parse(text: String?): SortKeyCursor? {
            val split = text?.lastIndexOf(':')?.takeIf { it >= 0 } ?: return null
            return SortKeyCursor(text.substring(0, split), text.substring(split + 1).toLongOrNull() ?: return null)
        }
    }
}
