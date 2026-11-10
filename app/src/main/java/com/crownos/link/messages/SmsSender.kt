package com.crownos.link.messages

import android.content.Context
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import com.crownos.link.messages.mms.MmsSender
import com.crownos.link.phone.SimSlots
import com.crownos.link.protocol.RequestError
import com.crownos.link.protocol.SendMessage
import com.crownos.link.util.rows
import com.crownos.link.util.long
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import java.util.ArrayList
import javax.inject.Inject
import javax.inject.Singleton

private const val STORED_POLLS = 20
private const val STORED_POLL_MILLIS = 500L
private const val CLOCK_SLACK_MILLIS = 2_000L

sealed interface SendOutcome {
    /** `messageId` names the stored message, or `"pending/<request>"` when the system did not store it. */
    data class Queued(val messageId: String) : SendOutcome

    data class Refused(val error: RequestError, val detail: String) : SendOutcome
}

/**
 * Sends texts as the user's SIM: one recipient as SMS (which the system stores in the provider
 * for a non-default app), several as one group MMS.
 */
@Singleton
class SmsSender @Inject constructor(
    @ApplicationContext private val context: Context,
    private val provider: SmsProvider,
    private val simSlots: SimSlots,
    private val mms: MmsSender,
) {
    suspend fun send(message: SendMessage): SendOutcome {
        if (message.attachments.isNotEmpty()) {
            return SendOutcome.Refused(RequestError.UNSUPPORTED, "this phone cannot receive attachments without the blob lane")
        }
        if (message.text.isEmpty()) return SendOutcome.Refused(RequestError.UNSUPPORTED, "the message is empty")
        val recipients = message.recipients.ifEmpty { message.threadId?.let(provider::threadRecipients).orEmpty() }
        if (recipients.isEmpty()) return SendOutcome.Refused(RequestError.NOT_FOUND, "the conversation has no recipients")
        val subscription = message.simSlot?.let { simSlots.snapshot().subscriptionOfSlot(it) } ?: SubscriptionManager.getDefaultSmsSubscriptionId()
        val manager = smsManager(subscription)
        return if (recipients.size == 1) {
            sendSms(manager, recipients.single(), message)
        } else {
            mms.send(manager, recipients, message)
        }
    }

    private suspend fun sendSms(manager: SmsManager, recipient: String, message: SendMessage): SendOutcome {
        val started = System.currentTimeMillis()
        val parts = manager.divideMessage(message.text)
        val sent = awaitSent(context, parts.size) { intents ->
            manager.sendMultipartTextMessage(recipient, null, parts, ArrayList(intents), null)
        }
        if (!sent) return SendOutcome.Refused(RequestError.FAILED, "the carrier did not accept the message")
        return SendOutcome.Queued(storedSms(message.text, started)?.let { "sms/$it" } ?: "pending/${message.request}")
    }

    private suspend fun storedSms(text: String, since: Long): Long? {
        repeat(STORED_POLLS) {
            val id = context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms._ID),
                "${Telephony.Sms.DATE} >= ? AND ${Telephony.Sms.TYPE} != ${Telephony.Sms.MESSAGE_TYPE_INBOX} AND ${Telephony.Sms.BODY} = ?",
                arrayOf((since - CLOCK_SLACK_MILLIS).toString(), text),
                "${Telephony.Sms.DATE} DESC",
            )?.use { cursor -> cursor.rows { it.long(Telephony.Sms._ID) }.firstOrNull() }
            if (id != null) return id
            delay(STORED_POLL_MILLIS)
        }
        return null
    }

    private fun smsManager(subscription: Int): SmsManager =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java).createForSubscriptionId(subscription)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getSmsManagerForSubscriptionId(subscription)
        }
}
