package com.crownos.link.phone

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.os.Bundle
import android.provider.CallLog.Calls
import com.crownos.link.protocol.CallKind
import com.crownos.link.protocol.CallLogEntry
import com.crownos.link.signals.PageCollector
import com.crownos.link.signals.TimeCursor
import com.crownos.link.util.int
import com.crownos.link.util.intOrNull
import com.crownos.link.util.long
import com.crownos.link.util.rows
import com.crownos.link.util.stringOrNull
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** One call-log row, before the per-peer contact rule applies. */
data class CallRow(
    val id: Long,
    val number: String,
    val cachedName: String?,
    val kind: Int,
    val dateMillis: Long,
    val durationSeconds: Long,
    val isNew: Boolean,
    val isRead: Boolean,
    val phoneAccount: String?,
)

/** Reads `CallLog.Calls` newest first with a `"<date_ms>:<_id>"` keyset; needs `READ_CALL_LOG`. */
@Singleton
class CallLogReader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val simSlots: SimSlots,
) {
    /** `contact` resolves contact keys only for a peer also allowed this phone's contacts. */
    fun page(page: PageCollector<CallLogEntry>, after: TimeCursor?, limit: Int, contact: ((String) -> ContactMatch?)?) {
        val slots = simSlots.snapshot()
        rows(after, limit + 1, onlyKind = null) { calls ->
            for (call in calls) {
                val entry = CallLogEntry(
                    entryId = call.id.toString(),
                    number = call.number,
                    name = call.cachedName,
                    contactKey = contact?.invoke(call.number)?.lookupKey,
                    kind = CallKind(call.kind),
                    startUnixMillis = call.dateMillis,
                    durationSeconds = call.durationSeconds,
                    isNew = call.isNew,
                    simSlot = slots.ofPhoneAccount(call.phoneAccount),
                )
                if (!page.offer(entry, TimeCursor(call.dateMillis, call.id).encode())) return@rows
            }
        }
    }

    /** Calls newest first after `after`, at most `limit` (a hint the provider may ignore). */
    fun <R> rows(after: TimeCursor?, limit: Int, onlyKind: CallKind?, read: (Sequence<CallRow>) -> R): R? {
        val conditions = listOfNotNull(
            after?.let { "(${Calls.DATE} < ? OR (${Calls.DATE} = ? AND ${Calls._ID} < ?))" },
            onlyKind?.let { "${Calls.TYPE} = ${it.code}" },
        )
        val arguments = after?.let { arrayOf(it.dateMillis.toString(), it.dateMillis.toString(), it.id.toString()) }
        val query = Bundle().apply {
            if (conditions.isNotEmpty()) putString(ContentResolver.QUERY_ARG_SQL_SELECTION, conditions.joinToString(" AND "))
            arguments?.let { putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, it) }
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${Calls.DATE} DESC, ${Calls._ID} DESC")
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
        }
        return context.contentResolver.query(Calls.CONTENT_URI, COLUMNS, query, null)?.use { read(it.rows(::callRow)) }
    }

    fun count(selection: String): Long =
        context.contentResolver.query(Calls.CONTENT_URI, arrayOf(Calls._ID), selection, null, null)?.use { it.count.toLong() } ?: 0

    private companion object {
        val COLUMNS = arrayOf(
            Calls._ID,
            Calls.NUMBER,
            Calls.CACHED_NAME,
            Calls.TYPE,
            Calls.DATE,
            Calls.DURATION,
            Calls.NEW,
            Calls.IS_READ,
            Calls.PHONE_ACCOUNT_ID,
        )

        fun callRow(cursor: Cursor) = CallRow(
            id = cursor.long(Calls._ID),
            number = cursor.stringOrNull(Calls.NUMBER).orEmpty(),
            cachedName = cursor.stringOrNull(Calls.CACHED_NAME)?.ifBlank { null },
            kind = cursor.int(Calls.TYPE),
            dateMillis = cursor.long(Calls.DATE),
            durationSeconds = cursor.long(Calls.DURATION),
            isNew = cursor.int(Calls.NEW) != 0,
            isRead = (cursor.intOrNull(Calls.IS_READ) ?: 0) != 0,
            phoneAccount = cursor.stringOrNull(Calls.PHONE_ACCOUNT_ID),
        )
    }
}
