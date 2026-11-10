package com.crownos.link.messages.mms

import android.content.Context
import android.provider.Telephony
import android.telephony.SmsManager
import com.crownos.link.messages.MessageObserver
import com.crownos.link.messages.SendOutcome
import com.crownos.link.messages.awaitSent
import com.crownos.link.protocol.DeliveryStatus
import com.crownos.link.protocol.MessageChange
import com.crownos.link.protocol.MessageFolder
import com.crownos.link.protocol.MessageItem
import com.crownos.link.protocol.RequestError
import com.crownos.link.protocol.SendMessage
import com.crownos.link.signals.WireLimits
import com.crownos.link.util.long
import com.crownos.link.util.truncateUtf8
import com.crownos.link.util.utf8Length
import com.crownos.link.util.rows
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val STORED_POLLS = 20
private const val STORED_POLL_MILLIS = 500L
private const val SECONDS = 1_000L
private const val TRANSACTION_ID_CHARS = 12

/**
 * Sends a group text as one MMS. Whether the platform stores an MMS sent by a non-default app is
 * not documented, so when no row appears the message is announced to peers as `pending/<request>`.
 */
@Singleton
class MmsSender @Inject constructor(
    @ApplicationContext private val context: Context,
    private val observer: MessageObserver,
) {
    suspend fun send(manager: SmsManager, recipients: List<String>, message: SendMessage): SendOutcome {
        val started = System.currentTimeMillis()
        val transaction = UUID.randomUUID().toString().replace("-", "").take(TRANSACTION_ID_CHARS)
        val pdu = MmsPduWriter.sendRequest(transaction, recipients, message.text, emptyList())
        val file = File(MmsPduProvider.directory(context), "${UUID.randomUUID()}.pdu")
        withContext(Dispatchers.IO) { file.writeBytes(pdu) }
        try {
            val sent = awaitSent(context, 1) { intents ->
                manager.sendMultimediaMessage(context, MmsPduProvider.uri(file), null, null, intents.single())
            }
            if (!sent) return SendOutcome.Refused(RequestError.FAILED, "the carrier did not accept the message")
        } finally {
            file.delete()
        }
        storedMms(started)?.let { return SendOutcome.Queued("mms/$it") }
        val pending = "pending/${message.request}"
        val threadId = message.threadId ?: runCatching { Telephony.Threads.getOrCreateThreadId(context, recipients.toSet()) }.getOrNull()
        if (threadId != null) observer.announce(MessageChange.Added(pendingItem(threadId, pending, message, started)))
        return SendOutcome.Queued(pending)
    }

    private suspend fun storedMms(since: Long): Long? {
        repeat(STORED_POLLS) {
            val id = context.contentResolver.query(
                Telephony.Mms.CONTENT_URI,
                arrayOf(Telephony.Mms._ID),
                "${Telephony.Mms.DATE} >= ? AND ${Telephony.Mms.MESSAGE_BOX} IN (${Telephony.Mms.MESSAGE_BOX_SENT}, ${Telephony.Mms.MESSAGE_BOX_OUTBOX})",
                arrayOf((since / SECONDS - 1).toString()),
                "${Telephony.Mms.DATE} DESC",
            )?.use { cursor -> cursor.rows { it.long(Telephony.Mms._ID) }.firstOrNull() }
            if (id != null) return id
            delay(STORED_POLL_MILLIS)
        }
        return null
    }

    private fun pendingItem(threadId: Long, messageId: String, message: SendMessage, sentAt: Long) = MessageItem(
        threadId = threadId,
        messageId = messageId,
        folder = MessageFolder.SENT,
        sender = null,
        unixMillis = sentAt,
        text = message.text.truncateUtf8(WireLimits.MAX_INLINE_TEXT_BYTES).first,
        textTruncated = message.text.utf8Length() > WireLimits.MAX_INLINE_TEXT_BYTES,
        read = true,
        status = DeliveryStatus.SENT,
        attachments = emptyList(),
        attachmentsOmitted = 0,
        simSlot = message.simSlot,
    )
}
