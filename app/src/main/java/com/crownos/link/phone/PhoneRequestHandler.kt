package com.crownos.link.phone

import android.Manifest
import android.content.Context
import com.crownos.link.llts.LltsEvent
import com.crownos.link.protocol.CallLogEntry
import com.crownos.link.protocol.CallLogPage
import com.crownos.link.protocol.Contact
import com.crownos.link.protocol.ContactPage
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.RequestError
import com.crownos.link.protocol.Signals
import com.crownos.link.protocol.Voicemail
import com.crownos.link.protocol.VoicemailPage
import com.crownos.link.signals.FeatureGate
import com.crownos.link.signals.PageCollector
import com.crownos.link.signals.PageResponder
import com.crownos.link.signals.SignalHandler
import com.crownos.link.signals.SignalSender
import com.crownos.link.signals.SortKeyCursor
import com.crownos.link.signals.TimeCursor
import com.crownos.link.signals.boundedLimit
import com.crownos.link.util.Permissions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val FOREIGN_CURSOR = "the page cursor is not one this phone issued"

/** Serves the call log, voicemails and contacts to paired computers, one page per request. */
@Singleton
class PhoneRequestHandler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val callLog: CallLogReader,
    private val voicemails: VoicemailReader,
    private val contacts: ContactsReader,
    private val lookup: ContactLookup,
    private val gate: FeatureGate,
    private val sender: SignalSender,
    private val pages: PageResponder,
) : SignalHandler {
    override val kinds = setOf(Signals.ListCallLog.kind, Signals.ListVoicemail.kind, Signals.ListContacts.kind)

    override fun feature(signal: LltsEvent.Signal) =
        if (signal.kind == Signals.ListContacts.kind) Feature.Contacts else Feature.CallHistory

    override suspend fun handle(signal: LltsEvent.Signal) = withContext(Dispatchers.IO) {
        when (signal.kind) {
            Signals.ListCallLog.kind -> Signals.ListCallLog.decode(signal.body)?.let { request ->
                served(signal.peer, request.request, Manifest.permission.READ_CALL_LOG, request.page.cursor, TimeCursor::parse) { after ->
                    val page = PageCollector(CallLogEntry.serializer(), request.page.boundedLimit)
                    callLog.page(page, after, request.page.boundedLimit, contactKeys(signal.peer))
                    pages.respond(signal.peer, request.request, Signals.CallLogPage, page) { items, next -> CallLogPage(request.request, items, next) }
                }
            }
            Signals.ListVoicemail.kind -> Signals.ListVoicemail.decode(signal.body)?.let { request ->
                served(signal.peer, request.request, Manifest.permission.READ_CALL_LOG, request.page.cursor, TimeCursor::parse) { after ->
                    val page = PageCollector(Voicemail.serializer(), request.page.boundedLimit)
                    voicemails.page(page, after, request.page.boundedLimit, contactKeys(signal.peer))
                    pages.respond(signal.peer, request.request, Signals.VoicemailPage, page) { items, next -> VoicemailPage(request.request, items, next) }
                }
            }
            Signals.ListContacts.kind -> Signals.ListContacts.decode(signal.body)?.let { request ->
                served(signal.peer, request.request, Manifest.permission.READ_CONTACTS, request.page.cursor, SortKeyCursor::parse) { after ->
                    val page = PageCollector(Contact.serializer(), request.page.boundedLimit)
                    contacts.page(page, after, request.page.boundedLimit)
                    pages.respond(signal.peer, request.request, Signals.ContactPage, page) { items, next -> ContactPage(request.request, items, next) }
                }
            }
        }
        Unit
    }

    /** Contact keys go with calls only to a computer that is also allowed this phone's contacts. */
    private fun contactKeys(peer: String) =
        lookup.session().takeIf { gate.allowed(peer, Feature.Contacts) && Permissions.granted(context, Manifest.permission.READ_CONTACTS) }

    private suspend fun <C : Any> served(
        peer: String,
        request: Long,
        permission: String,
        cursor: String?,
        parse: (String) -> C?,
        block: suspend (C?) -> Unit,
    ) {
        if (!Permissions.granted(context, permission)) {
            sender.fail(peer, request, RequestError.PERMISSION_DENIED, "${permission.substringAfterLast('.')} is not granted")
            return
        }
        val after = cursor?.let(parse)
        if (cursor != null && after == null) {
            sender.fail(peer, request, RequestError.NOT_FOUND, FOREIGN_CURSOR)
            return
        }
        block(after)
    }
}
