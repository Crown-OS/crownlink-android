package com.crownos.link.messages

import android.Manifest
import android.content.Context
import com.crownos.link.llts.LltsEvent
import com.crownos.link.phone.ContactLookup
import com.crownos.link.phone.ContactMatch
import com.crownos.link.protocol.Conversation
import com.crownos.link.protocol.ConversationPage
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.MessageItem
import com.crownos.link.protocol.MessagePage
import com.crownos.link.protocol.RequestError
import com.crownos.link.protocol.Signals
import com.crownos.link.signals.FeatureGate
import com.crownos.link.signals.PageCollector
import com.crownos.link.signals.PageResponder
import com.crownos.link.signals.SignalHandler
import com.crownos.link.signals.SignalSender
import com.crownos.link.signals.TimeCursor
import com.crownos.link.signals.boundedLimit
import com.crownos.link.util.Permissions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val FOREIGN_CURSOR = "the page cursor is not one this phone issued"

/** Serves conversations and messages, sends texts and marks conversations read for paired computers. */
@Singleton
class MessagesRequestHandler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val provider: SmsProvider,
    private val contacts: ContactLookup,
    private val smsSender: SmsSender,
    private val markRead: MarkReadAction,
    private val gate: FeatureGate,
    private val sender: SignalSender,
    private val pages: PageResponder,
    private val counters: MessageCounterSource,
) : SignalHandler {
    override val kinds = setOf(Signals.ListConversations.kind, Signals.ListMessages.kind, Signals.SendMessage.kind, Signals.MarkRead.kind)

    override fun feature(signal: LltsEvent.Signal) = Feature.Messages

    override suspend fun handle(signal: LltsEvent.Signal) = withContext(Dispatchers.IO) {
        when (signal.kind) {
            Signals.ListConversations.kind -> Signals.ListConversations.decode(signal.body)?.let { request ->
                withPermission(signal.peer, request.request, Manifest.permission.READ_SMS) {
                    val after = request.page.cursor?.let { TimeCursor.parse(it) ?: return@withPermission foreignCursor(signal.peer, request.request) }
                    val page = PageCollector(Conversation.serializer(), request.page.boundedLimit)
                    provider.conversations(page, after, request.page.boundedLimit, contactResolver(signal.peer))
                    pages.respond(signal.peer, request.request, Signals.ConversationPage, page) { items, next ->
                        ConversationPage(request.request, items, next)
                    }
                }
            }
            Signals.ListMessages.kind -> Signals.ListMessages.decode(signal.body)?.let { request ->
                withPermission(signal.peer, request.request, Manifest.permission.READ_SMS) {
                    val after = request.page.cursor?.let { ThreadPosition.parse(it) ?: return@withPermission foreignCursor(signal.peer, request.request) }
                    val page = PageCollector(MessageItem.serializer(), request.page.boundedLimit)
                    provider.threadMessages(request.threadId, page, after)
                    pages.respond(signal.peer, request.request, Signals.MessagePage, page) { items, next ->
                        MessagePage(request.request, request.threadId, items, next)
                    }
                }
            }
            Signals.SendMessage.kind -> Signals.SendMessage.decode(signal.body)?.let { request ->
                withPermission(signal.peer, request.request, Manifest.permission.SEND_SMS) {
                    when (val outcome = smsSender.send(request)) {
                        is SendOutcome.Queued -> sender.done(signal.peer, request.request, outcome.messageId)
                        is SendOutcome.Refused -> sender.fail(signal.peer, request.request, outcome.error, outcome.detail)
                    }
                }
            }
            Signals.MarkRead.kind -> Signals.MarkRead.decode(signal.body)?.let { request ->
                withPermission(signal.peer, request.request, Manifest.permission.READ_SMS) {
                    when (val outcome = markRead.markRead(request.threadId)) {
                        MarkReadOutcome.Done -> {
                            counters.revision.bump()
                            sender.done(signal.peer, request.request, null)
                        }
                        is MarkReadOutcome.Refused -> sender.fail(signal.peer, request.request, outcome.error, outcome.detail)
                    }
                }
            }
        }
        Unit
    }

    /** Names come with conversations only for a computer that is also allowed this phone's contacts. */
    private fun contactResolver(peer: String): ((String) -> ContactMatch?)? =
        contacts.session().takeIf { contactsVisibleTo(gate.allowed(peer, Feature.Contacts), Permissions.granted(context, Manifest.permission.READ_CONTACTS)) }

    private suspend fun foreignCursor(peer: String, request: Long) {
        sender.fail(peer, request, RequestError.NOT_FOUND, FOREIGN_CURSOR)
    }

    private suspend fun withPermission(peer: String, request: Long, permission: String, block: suspend () -> Unit) {
        if (Permissions.granted(context, permission)) {
            block()
        } else {
            sender.fail(peer, request, RequestError.PERMISSION_DENIED, "${permission.substringAfterLast('.')} is not granted")
        }
    }

    companion object {
        fun contactsVisibleTo(peerAllowedContacts: Boolean, contactsPermission: Boolean) = peerAllowedContacts && contactsPermission
    }
}
