package com.crownos.link.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `CallLog.Calls.TYPE`, verbatim; an unknown one is shown as "Other". */
@Serializable
@JvmInline
value class CallKind(val code: Int) {
    companion object {
        val INCOMING = CallKind(1)
        val OUTGOING = CallKind(2)
        val MISSED = CallKind(3)
        val VOICEMAIL = CallKind(4)
        val REJECTED = CallKind(5)
        val BLOCKED = CallKind(6)
        val ANSWERED_EXTERNALLY = CallKind(7)
    }
}

/** `contactKey` is only filled for a peer that is also allowed the phone's contacts. */
@Serializable
data class CallLogEntry(
    @SerialName("entry_id") val entryId: String,
    val number: String,
    val name: String?,
    @SerialName("contact_key") val contactKey: String?,
    val kind: CallKind,
    @SerialName("start_unix_ms") val startUnixMillis: Long,
    @SerialName("duration_s") val durationSeconds: Long,
    @SerialName("is_new") val isNew: Boolean,
    @SerialName("sim_slot") val simSlot: Int?,
)

@Serializable
data class Voicemail(
    @SerialName("voicemail_id") val voicemailId: String,
    val number: String,
    val name: String?,
    @SerialName("received_unix_ms") val receivedUnixMillis: Long,
    @SerialName("duration_s") val durationSeconds: Long,
    val heard: Boolean,
    val transcript: String?,
    @SerialName("transcript_truncated") val transcriptTruncated: Boolean,
    @SerialName("audio_key") val audioKey: String?,
)

@Serializable
data class ListCallLog(val request: Long, val page: PageRequest)

@Serializable
data class CallLogPage(val request: Long, val items: List<CallLogEntry>, val next: String?)

@Serializable
data class ListVoicemail(val request: Long, val page: PageRequest)

@Serializable
data class VoicemailPage(val request: Long, val items: List<Voicemail>, val next: String?)
