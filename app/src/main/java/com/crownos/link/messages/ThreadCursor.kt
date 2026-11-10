package com.crownos.link.messages

/** Which provider table a message of a thread lives in; SMS sort before MMS at the same instant. */
enum class MessageTable(val tag: Char) {
    Sms('s'),
    Mms('m'),
}

/** A message's position among a thread's SMS and MMS: newest first, then SMS before MMS, then `_id` descending. */
data class ThreadPosition(val dateMillis: Long, val table: MessageTable, val id: Long) : Comparable<ThreadPosition> {
    fun encode() = "$dateMillis:${table.tag}:$id"

    override fun compareTo(other: ThreadPosition): Int = compareValuesBy(
        this,
        other,
        { -it.dateMillis },
        { it.table.ordinal },
        { -it.id },
    )

    companion object {
        fun parse(text: String?): ThreadPosition? {
            val parts = text?.split(':')?.takeIf { it.size == THREAD_CURSOR_PARTS } ?: return null
            val table = MessageTable.entries.firstOrNull { parts[1].singleOrNull() == it.tag } ?: return null
            return ThreadPosition(parts[0].toLongOrNull() ?: return null, table, parts[2].toLongOrNull() ?: return null)
        }

        private const val THREAD_CURSOR_PARTS = 3
    }
}

/** Merges two sequences each already in [ThreadPosition] order into one, keeping only what follows `after`. */
fun <T : Any> mergeThread(
    sms: Sequence<T>,
    mms: Sequence<T>,
    after: ThreadPosition?,
    position: (T) -> ThreadPosition,
): Sequence<T> = sequence {
    val left = sms.filter { after == null || position(it) > after }.iterator()
    val right = mms.filter { after == null || position(it) > after }.iterator()
    var nextLeft = if (left.hasNext()) left.next() else null
    var nextRight = if (right.hasNext()) right.next() else null
    while (true) {
        val smsHead = nextLeft
        val mmsHead = nextRight
        when {
            smsHead != null && (mmsHead == null || position(smsHead) <= position(mmsHead)) -> {
                yield(smsHead)
                nextLeft = if (left.hasNext()) left.next() else null
            }
            mmsHead != null -> {
                yield(mmsHead)
                nextRight = if (right.hasNext()) right.next() else null
            }
            else -> break
        }
    }
}

/**
 * Restores `_id DESC` within each run of equal dates of a date-descending stream, for providers
 * that ignore the requested sort order.
 */
fun <T> sortTies(rows: Sequence<T>, date: (T) -> Long, id: (T) -> Long): Sequence<T> = sequence {
    val run = ArrayList<T>()
    for (row in rows) {
        if (run.isNotEmpty() && date(run.first()) != date(row)) {
            yieldAll(run.sortedByDescending(id))
            run.clear()
        }
        run += row
    }
    yieldAll(run.sortedByDescending(id))
}
