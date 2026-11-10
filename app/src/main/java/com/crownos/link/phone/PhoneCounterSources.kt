package com.crownos.link.phone

import android.Manifest
import android.content.Context
import android.provider.CallLog.Calls
import com.crownos.link.protocol.CallCapabilities
import com.crownos.link.protocol.CallCounters
import com.crownos.link.protocol.CallKind
import com.crownos.link.protocol.ContactCapabilities
import com.crownos.link.protocol.ContactCounters
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.Signals
import com.crownos.link.signals.CounterSource
import com.crownos.link.signals.Counted
import com.crownos.link.signals.Revision
import com.crownos.link.util.Permissions
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CallCounterSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val callLog: CallLogReader,
    private val voicemails: VoicemailReader,
) : CounterSource {
    override val feature get() = Feature.CallHistory

    val callLogRevision = Revision()
    val voicemailRevision = Revision()

    override fun read(): Counted<CallCounters>? {
        if (!Permissions.granted(context, Manifest.permission.READ_CALL_LOG)) return null
        val capabilities = if (voicemails.transcriptsAvailable) CallCapabilities.VOICEMAIL_TRANSCRIPTS else CallCapabilities.NONE
        val counters = CallCounters(
            callLogRevision = callLogRevision.current,
            voicemailRevision = voicemailRevision.current,
            missed = callLog.count("${Calls.TYPE} = ${CallKind.MISSED.code} AND ${Calls.NEW} = 1"),
            unheardVoicemails = callLog.count("${Calls.TYPE} = ${CallKind.VOICEMAIL.code} AND ${Calls.NEW} = 1"),
            capabilities = capabilities,
        )
        return Counted(Signals.CallCounters, counters)
    }
}

/** Contact photos need the blob lane this build lacks, so `PHOTOS` stays off. */
@Singleton
class ContactCounterSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contacts: ContactsReader,
) : CounterSource {
    override val feature get() = Feature.Contacts

    val revision = Revision()

    override fun read(): Counted<ContactCounters>? {
        if (!Permissions.granted(context, Manifest.permission.READ_CONTACTS)) return null
        return Counted(Signals.ContactCounters, ContactCounters(revision.current, contacts.count(), ContactCapabilities.NONE))
    }
}
