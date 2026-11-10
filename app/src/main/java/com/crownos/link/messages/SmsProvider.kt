package com.crownos.link.messages

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.Telephony
import com.crownos.link.phone.ContactMatch
import com.crownos.link.phone.SimSlots
import com.crownos.link.protocol.Attachment
import com.crownos.link.protocol.BlobKey
import com.crownos.link.protocol.Conversation
import com.crownos.link.protocol.DeliveryStatus
import com.crownos.link.protocol.MessageFolder
import com.crownos.link.protocol.MessageItem
import com.crownos.link.protocol.Participant
import com.crownos.link.signals.PageCollector
import com.crownos.link.signals.TimeCursor
import com.crownos.link.signals.WireLimits
import com.crownos.link.util.int
import com.crownos.link.util.intOrNull
import com.crownos.link.util.long
import com.crownos.link.util.placeholders
import com.crownos.link.util.rows
import com.crownos.link.util.stringOrNull
import com.crownos.link.util.truncateUtf8
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private val SIMPLE_THREADS: Uri = Telephony.Threads.CONTENT_URI.buildUpon().appendQueryParameter("simple", "true").build()
private val CANONICAL_ADDRESSES: Uri = Uri.parse("content://mms-sms/canonical-addresses")
private val MMS_PARTS: Uri = Uri.parse("content://mms/part")
private const val MMS_FROM = 137
private const val MMS_SECONDS_TO_MILLIS = 1_000L
private const val SMIL_MIME = "application/smil"
private const val TEXT_MIME = "text/plain"
private const val SMS_PREFIX = "sms/"
private const val MMS_PREFIX = "mms/"

/** A row of the SMS or MMS table, enough to place it in a thread before building the item. */
data class MessageRow(
    val table: MessageTable,
    val id: Long,
    val threadId: Long,
    val dateMillis: Long,
    val box: Int,
    val read: Boolean,
    val smsStatus: Int,
    val address: String?,
    val body: String?,
    val subscriptionId: Int?,
) {
    val position get() = ThreadPosition(dateMillis, table, id)
    val messageId get() = (if (table == MessageTable.Sms) SMS_PREFIX else MMS_PREFIX) + id
}

private data class ThreadRow(val id: Long, val dateMillis: Long, val recipientIds: List<Long>, val snippet: String, val hasAttachments: Boolean)

/** Reads conversations and messages from the platform SMS/MMS providers; needs `READ_SMS`. */
@Singleton
class SmsProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val simSlots: SimSlots,
) {
    private val resolver: ContentResolver get() = context.contentResolver

    /** Newest first from after `after`; `contact` resolves names only for a peer allowed contacts. */
    fun conversations(page: PageCollector<Conversation>, after: TimeCursor?, limit: Int, contact: ((String) -> ContactMatch?)?) {
        val threads = threadRows(after).take(limit + 1).toList()
        val addresses = canonicalAddresses(threads.flatMap { it.recipientIds }.distinct())
        val unread = unreadByThread(threads.map { it.id })
        for (thread in threads) {
            val recipients = thread.recipientIds.mapNotNull(addresses::get)
            val conversation = Conversation(
                threadId = thread.id,
                participants = participants(recipients, contact),
                participantCount = recipients.size,
                snippet = thread.snippet.truncateUtf8(WireLimits.MAX_SNIPPET_BYTES).first,
                lastUnixMillis = thread.dateMillis,
                unread = unread[thread.id] ?: 0,
                hasAttachments = thread.hasAttachments,
            )
            if (!page.offer(conversation, TimeCursor(thread.dateMillis, thread.id).encode())) return
        }
    }

    /** One thread's SMS and MMS merged newest first, from after `after`. */
    fun threadMessages(threadId: Long, page: PageCollector<MessageItem>, after: ThreadPosition?) {
        val slots = simSlots.snapshot()
        val bound = after?.dateMillis
        query(Telephony.Sms.CONTENT_URI, SMS_COLUMNS, threadSelection(bound), threadArguments(threadId, bound, inSeconds = false))?.use { sms ->
            query(Telephony.Mms.CONTENT_URI, MMS_COLUMNS, threadSelection(bound), threadArguments(threadId, bound, inSeconds = true))?.use { mms ->
                val merged = mergeThread(
                    sortTies(sms.rows(::smsRow), MessageRow::dateMillis, MessageRow::id),
                    sortTies(mms.rows(::mmsRow), MessageRow::dateMillis, MessageRow::id),
                    after,
                    MessageRow::position,
                )
                for (row in merged) {
                    if (!page.offer(item(row, slots), row.position.encode())) return
                }
            }
        }
    }

    /** The message a `"sms/<id>"` or `"mms/<id>"` names, or `null` once it is gone. */
    fun message(messageId: String): MessageItem? {
        val (table, id) = parseMessageId(messageId) ?: return null
        val row = when (table) {
            MessageTable.Sms -> query(Telephony.Sms.CONTENT_URI, SMS_COLUMNS, "${Telephony.Sms._ID} = ?", arrayOf(id.toString()))?.use { it.rows(::smsRow).firstOrNull() }
            MessageTable.Mms -> query(Telephony.Mms.CONTENT_URI, MMS_COLUMNS, "${Telephony.Mms._ID} = ?", arrayOf(id.toString()))?.use { it.rows(::mmsRow).firstOrNull() }
        } ?: return null
        return item(row, simSlots.snapshot())
    }

    /** The newest `limit` rows of both tables, newest first. */
    fun newest(limit: Int): List<MessageRow> {
        val hint = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "date DESC, _id DESC")
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
        }
        val sms = resolver.query(Telephony.Sms.CONTENT_URI, SMS_COLUMNS, hint, null)?.use { it.rows(::smsRow).take(limit).toList() }.orEmpty()
        val mms = resolver.query(Telephony.Mms.CONTENT_URI, MMS_COLUMNS, hint, null)?.use { it.rows(::mmsRow).take(limit).toList() }.orEmpty()
        return (sms + mms).sortedBy(MessageRow::position).take(limit)
    }

    fun unreadCount(): Long =
        count(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.READ} = 0 AND ${Telephony.Sms.TYPE} = ${Telephony.Sms.MESSAGE_TYPE_INBOX}") +
            count(Telephony.Mms.CONTENT_URI, "${Telephony.Mms.READ} = 0 AND ${Telephony.Mms.MESSAGE_BOX} = ${Telephony.Mms.MESSAGE_BOX_INBOX}")

    /** The addresses of a thread's recipients, as the provider recorded them. */
    fun threadRecipients(threadId: Long): List<String> {
        val ids = query(SIMPLE_THREADS, arrayOf(Telephony.Threads._ID, Telephony.Threads.RECIPIENT_IDS), "${Telephony.Threads._ID} = ?", arrayOf(threadId.toString()))
            ?.use { cursor -> cursor.rows { recipientIds(it.stringOrNull(Telephony.Threads.RECIPIENT_IDS)) }.firstOrNull() }
            .orEmpty()
        val addresses = canonicalAddresses(ids)
        return ids.mapNotNull(addresses::get)
    }

    private fun threadRows(after: TimeCursor?): Sequence<ThreadRow> = sequence {
        val selection = after?.let { "${Telephony.Threads.DATE} <= ?" }
        val arguments = after?.let { arrayOf(it.dateMillis.toString()) }
        query(SIMPLE_THREADS, THREAD_COLUMNS, selection, arguments, "${Telephony.Threads.DATE} DESC, ${Telephony.Threads._ID} DESC")?.use { cursor ->
            val rows = cursor.rows { row ->
                ThreadRow(
                    id = row.long(Telephony.Threads._ID),
                    dateMillis = row.long(Telephony.Threads.DATE),
                    recipientIds = recipientIds(row.stringOrNull(Telephony.Threads.RECIPIENT_IDS)),
                    snippet = row.stringOrNull(Telephony.Threads.SNIPPET).orEmpty(),
                    hasAttachments = row.int(Telephony.Threads.HAS_ATTACHMENT) != 0,
                ) to row.int(Telephony.Threads.MESSAGE_COUNT)
            }
            yieldAll(
                sortTies(rows, { it.first.dateMillis }, { it.first.id })
                    .filter { (thread, count) -> count > 0 && (after == null || after.precedes(thread.dateMillis, thread.id)) }
                    .map { it.first },
            )
        }
    }

    private fun canonicalAddresses(ids: List<Long>): Map<Long, String> {
        if (ids.isEmpty()) return emptyMap()
        return query(CANONICAL_ADDRESSES, arrayOf("_id", "address"), "_id IN (${placeholders(ids.size)})", ids.map(Long::toString).toTypedArray())
            ?.use { cursor -> cursor.rows { it.long("_id") to it.stringOrNull("address").orEmpty() }.filter { it.second.isNotEmpty() }.toMap() }
            .orEmpty()
    }

    private fun unreadByThread(threadIds: List<Long>): Map<Long, Long> {
        if (threadIds.isEmpty()) return emptyMap()
        val inThreads = "thread_id IN (${placeholders(threadIds.size)})"
        val arguments = threadIds.map(Long::toString).toTypedArray()
        val unread = HashMap<Long, Long>()
        fun tally(uri: Uri, unreadInbox: String) {
            query(uri, arrayOf("thread_id"), "$unreadInbox AND $inThreads", arguments)?.use { cursor ->
                cursor.rows { it.long("thread_id") }.forEach { unread.merge(it, 1, Long::plus) }
            }
        }
        tally(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.READ} = 0 AND ${Telephony.Sms.TYPE} = ${Telephony.Sms.MESSAGE_TYPE_INBOX}")
        tally(Telephony.Mms.CONTENT_URI, "${Telephony.Mms.READ} = 0 AND ${Telephony.Mms.MESSAGE_BOX} = ${Telephony.Mms.MESSAGE_BOX_INBOX}")
        return unread
    }

    private fun item(row: MessageRow, slots: SimSlots.Snapshot): MessageItem = when (row.table) {
        MessageTable.Sms -> smsItem(row, slots)
        MessageTable.Mms -> mmsItem(row, slots)
    }

    private fun smsItem(row: MessageRow, slots: SimSlots.Snapshot): MessageItem {
        val (text, truncated) = row.body.orEmpty().truncateUtf8(WireLimits.MAX_INLINE_TEXT_BYTES)
        return MessageItem(
            threadId = row.threadId,
            messageId = row.messageId,
            folder = MessageFolder(row.box),
            sender = row.address.takeIf { row.box == Telephony.Sms.MESSAGE_TYPE_INBOX },
            unixMillis = row.dateMillis,
            text = text,
            textTruncated = truncated,
            read = row.read,
            status = smsStatus(row.box, row.smsStatus),
            attachments = emptyList(),
            attachmentsOmitted = 0,
            simSlot = slots.ofSubscription(row.subscriptionId),
        )
    }

    private fun mmsItem(row: MessageRow, slots: SimSlots.Snapshot): MessageItem {
        val parts = query(MMS_PARTS, PART_COLUMNS, "${Telephony.Mms.Part.MSG_ID} = ?", arrayOf(row.id.toString()))?.use { cursor ->
            cursor.rows { part ->
                MmsPartRow(
                    id = part.long(Telephony.Mms.Part._ID),
                    mime = part.stringOrNull(Telephony.Mms.Part.CONTENT_TYPE).orEmpty().lowercase(),
                    name = part.stringOrNull(Telephony.Mms.Part.CONTENT_LOCATION) ?: part.stringOrNull(Telephony.Mms.Part.NAME),
                    text = part.stringOrNull(Telephony.Mms.Part.TEXT),
                )
            }.toList()
        }.orEmpty()
        val (text, truncated) = parts.filter { it.mime == TEXT_MIME }.mapNotNull { it.text }.joinToString("\n").truncateUtf8(WireLimits.MAX_INLINE_TEXT_BYTES)
        val files = parts.filter { it.mime != TEXT_MIME && it.mime != SMIL_MIME && it.mime.isNotEmpty() }
        return MessageItem(
            threadId = row.threadId,
            messageId = row.messageId,
            folder = MessageFolder(row.box),
            sender = if (row.box == Telephony.Mms.MESSAGE_BOX_INBOX) mmsSender(row.id) else null,
            unixMillis = row.dateMillis,
            text = text.ifEmpty { null },
            textTruncated = truncated,
            read = row.read,
            status = mmsStatus(row.box),
            attachments = files.take(WireLimits.MAX_ATTACHMENTS_PER_ITEM).map { attachment(it, row.dateMillis) },
            attachmentsOmitted = (files.size - WireLimits.MAX_ATTACHMENTS_PER_ITEM).coerceAtLeast(0),
            simSlot = slots.ofSubscription(row.subscriptionId),
        )
    }

    private data class MmsPartRow(val id: Long, val mime: String, val name: String?, val text: String?)

    private fun attachment(part: MmsPartRow, dateMillis: Long) = Attachment(
        key = BlobKey.MmsPart(part.id, dateMillis).toString(),
        mime = part.mime.take(WireLimits.MAX_MIME_BYTES),
        name = part.name?.substringAfterLast('/')?.truncateUtf8(WireLimits.MAX_NAME_BYTES)?.first?.ifEmpty { null },
        len = partLength(part.id),
        thumbnailKey = null,
        width = 0,
        height = 0,
    )

    private fun partLength(partId: Long): Long = try {
        resolver.openFileDescriptor(ContentUris.withAppendedId(MMS_PARTS, partId), "r")?.use { it.statSize.coerceAtLeast(0) } ?: 0
    } catch (_: java.io.IOException) {
        0
    } catch (_: SecurityException) {
        0
    }

    private fun mmsSender(mmsId: Long): String? =
        query(Uri.parse("content://mms/$mmsId/addr"), arrayOf(Telephony.Mms.Addr.ADDRESS), "${Telephony.Mms.Addr.TYPE} = $MMS_FROM", null)
            ?.use { cursor -> cursor.rows { it.stringOrNull(Telephony.Mms.Addr.ADDRESS) }.firstOrNull() }

    private fun count(uri: Uri, selection: String): Long =
        query(uri, arrayOf("_id"), selection, null)?.use { it.count.toLong() } ?: 0

    private fun query(uri: Uri, projection: Array<String>, selection: String?, arguments: Array<String>?, sort: String? = null): Cursor? =
        resolver.query(uri, projection, selection, arguments, sort)

    private fun threadSelection(bound: Long?): String =
        if (bound == null) "thread_id = ?" else "thread_id = ? AND date <= ?"

    private fun threadArguments(threadId: Long, bound: Long?, inSeconds: Boolean): Array<String> {
        val date = bound?.let { if (inSeconds) it / MMS_SECONDS_TO_MILLIS else it }
        return listOfNotNull(threadId.toString(), date?.toString()).toTypedArray()
    }

    companion object {
        private val THREAD_COLUMNS = arrayOf(
            Telephony.Threads._ID,
            Telephony.Threads.DATE,
            Telephony.Threads.MESSAGE_COUNT,
            Telephony.Threads.RECIPIENT_IDS,
            Telephony.Threads.SNIPPET,
            Telephony.Threads.HAS_ATTACHMENT,
        )
        private val SMS_COLUMNS = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.DATE,
            Telephony.Sms.BODY,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ,
            Telephony.Sms.STATUS,
            Telephony.Sms.SUBSCRIPTION_ID,
        )
        private val MMS_COLUMNS = arrayOf(
            Telephony.Mms._ID,
            Telephony.Mms.THREAD_ID,
            Telephony.Mms.DATE,
            Telephony.Mms.MESSAGE_BOX,
            Telephony.Mms.READ,
            Telephony.Mms.SUBSCRIPTION_ID,
        )
        private val PART_COLUMNS = arrayOf(
            Telephony.Mms.Part._ID,
            Telephony.Mms.Part.CONTENT_TYPE,
            Telephony.Mms.Part.CONTENT_LOCATION,
            Telephony.Mms.Part.NAME,
            Telephony.Mms.Part.TEXT,
        )

        /** At most [WireLimits.MAX_PARTICIPANTS]; names and contact keys only when `contact` is given. */
        fun participants(recipients: List<String>, contact: ((String) -> ContactMatch?)?): List<Participant> =
            recipients.take(WireLimits.MAX_PARTICIPANTS).map { address ->
                val match = contact?.invoke(address)
                Participant(address, match?.name, match?.lookupKey)
            }

        private fun recipientIds(text: String?): List<Long> = text.orEmpty().split(' ').mapNotNull(String::toLongOrNull)

        private fun smsRow(cursor: Cursor) = MessageRow(
            table = MessageTable.Sms,
            id = cursor.long(Telephony.Sms._ID),
            threadId = cursor.long(Telephony.Sms.THREAD_ID),
            dateMillis = cursor.long(Telephony.Sms.DATE),
            box = cursor.int(Telephony.Sms.TYPE),
            read = cursor.int(Telephony.Sms.READ) != 0,
            smsStatus = cursor.intOrNull(Telephony.Sms.STATUS) ?: Telephony.Sms.STATUS_NONE,
            address = cursor.stringOrNull(Telephony.Sms.ADDRESS),
            body = cursor.stringOrNull(Telephony.Sms.BODY),
            subscriptionId = cursor.intOrNull(Telephony.Sms.SUBSCRIPTION_ID),
        )

        private fun mmsRow(cursor: Cursor) = MessageRow(
            table = MessageTable.Mms,
            id = cursor.long(Telephony.Mms._ID),
            threadId = cursor.long(Telephony.Mms.THREAD_ID),
            dateMillis = cursor.long(Telephony.Mms.DATE) * MMS_SECONDS_TO_MILLIS,
            box = cursor.int(Telephony.Mms.MESSAGE_BOX),
            read = cursor.int(Telephony.Mms.READ) != 0,
            smsStatus = Telephony.Sms.STATUS_NONE,
            address = null,
            body = null,
            subscriptionId = cursor.intOrNull(Telephony.Mms.SUBSCRIPTION_ID),
        )

        private fun smsStatus(type: Int, status: Int): DeliveryStatus = when {
            type == Telephony.Sms.MESSAGE_TYPE_FAILED || status == Telephony.Sms.STATUS_FAILED -> DeliveryStatus.FAILED
            type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || type == Telephony.Sms.MESSAGE_TYPE_QUEUED || status == Telephony.Sms.STATUS_PENDING -> DeliveryStatus.PENDING
            status == Telephony.Sms.STATUS_COMPLETE -> DeliveryStatus.DELIVERED
            type == Telephony.Sms.MESSAGE_TYPE_SENT -> DeliveryStatus.SENT
            else -> DeliveryStatus.NONE
        }

        private fun mmsStatus(box: Int): DeliveryStatus = when (box) {
            Telephony.Mms.MESSAGE_BOX_OUTBOX -> DeliveryStatus.PENDING
            Telephony.Mms.MESSAGE_BOX_FAILED -> DeliveryStatus.FAILED
            Telephony.Mms.MESSAGE_BOX_SENT -> DeliveryStatus.SENT
            else -> DeliveryStatus.NONE
        }

        private fun parseMessageId(messageId: String): Pair<MessageTable, Long>? = when {
            messageId.startsWith(SMS_PREFIX) -> messageId.removePrefix(SMS_PREFIX).toLongOrNull()?.let { MessageTable.Sms to it }
            messageId.startsWith(MMS_PREFIX) -> messageId.removePrefix(MMS_PREFIX).toLongOrNull()?.let { MessageTable.Mms to it }
            else -> null
        }
    }
}
