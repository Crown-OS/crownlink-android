package com.crownos.link.messages

import android.app.Notification
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.Telephony
import android.service.notification.StatusBarNotification
import android.telephony.PhoneNumberUtils
import androidx.core.app.NotificationCompat
import com.crownos.link.protocol.RequestError
import com.crownos.link.state.NotificationBridge
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private const val TEL_SCHEME = "tel:"

sealed interface MarkReadOutcome {
    data object Done : MarkReadOutcome

    data class Refused(val error: RequestError, val detail: String) : MarkReadOutcome
}

/**
 * Marks a conversation read. Only the default SMS app may write the provider, so otherwise the
 * SMS app's own "Mark as read" notification action is used, and only when exactly one of its
 * conversations names exactly this thread's recipients.
 */
@Singleton
class MarkReadAction @Inject constructor(
    @ApplicationContext private val context: Context,
    private val provider: SmsProvider,
    private val notifications: NotificationBridge,
) {
    fun markRead(threadId: Long): MarkReadOutcome {
        if (context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true) {
            writeRead(threadId)
            return MarkReadOutcome.Done
        }
        val smsApp = Telephony.Sms.getDefaultSmsPackage(context) ?: return unsupported()
        val recipients = provider.threadRecipients(threadId)
        if (recipients.isEmpty()) return MarkReadOutcome.Refused(RequestError.NOT_FOUND, "the conversation has no recipients")
        val matches = notifications.activeFrom(smsApp).filter { sameParticipants(numbersOf(it), recipients) }
        val action = matches.singleOrNull()?.notification?.actions?.firstOrNull {
            it.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ
        } ?: return unsupported()
        return if (notifications.fire(action)) MarkReadOutcome.Done else unsupported()
    }

    private fun unsupported() = MarkReadOutcome.Refused(RequestError.UNSUPPORTED, "Mark as read needs the default SMS app")

    private fun writeRead(threadId: Long) {
        val read = ContentValues().apply {
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
        }
        val selection = "thread_id = ? AND read = 0"
        val arguments = arrayOf(threadId.toString())
        context.contentResolver.update(Telephony.Sms.CONTENT_URI, read, selection, arguments)
        context.contentResolver.update(Telephony.Mms.CONTENT_URI, read, selection, arguments)
    }

    private fun numbersOf(notification: StatusBarNotification): Set<String> {
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification.notification) ?: return emptySet()
        return style.messages.mapNotNull { it.person?.uri?.takeIf { uri -> uri.startsWith(TEL_SCHEME) }?.removePrefix(TEL_SCHEME) }.toSet()
    }

    private fun sameParticipants(numbers: Set<String>, recipients: List<String>): Boolean =
        numbers.isNotEmpty() &&
            recipients.all { recipient -> numbers.any { samePhoneNumber(it, recipient) } } &&
            numbers.all { number -> recipients.any { samePhoneNumber(number, it) } }

    private fun samePhoneNumber(first: String, second: String): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PhoneNumberUtils.areSamePhoneNumber(first, second, Locale.getDefault().country.lowercase(Locale.ROOT))
        } else {
            @Suppress("DEPRECATION")
            PhoneNumberUtils.compare(first, second)
        }
}
