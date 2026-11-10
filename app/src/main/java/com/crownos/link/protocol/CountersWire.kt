package com.crownos.link.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class MessageCapabilities(val bits: Long) {
    operator fun contains(other: MessageCapabilities) = bits and other.bits == other.bits
    operator fun plus(other: MessageCapabilities) = MessageCapabilities(bits or other.bits)

    companion object {
        val NONE = MessageCapabilities(0)
        val SEND_SMS = MessageCapabilities(1L shl 0)
        val SEND_MMS = MessageCapabilities(1L shl 1)
        val MARK_READ = MessageCapabilities(1L shl 2)
    }
}

@Serializable
@JvmInline
value class CallCapabilities(val bits: Long) {
    operator fun contains(other: CallCapabilities) = bits and other.bits == other.bits
    operator fun plus(other: CallCapabilities) = CallCapabilities(bits or other.bits)

    companion object {
        val NONE = CallCapabilities(0)
        val VOICEMAIL_AUDIO = CallCapabilities(1L shl 0)
        val VOICEMAIL_TRANSCRIPTS = CallCapabilities(1L shl 1)
    }
}

@Serializable
@JvmInline
value class ContactCapabilities(val bits: Long) {
    operator fun contains(other: ContactCapabilities) = bits and other.bits == other.bits

    companion object {
        val NONE = ContactCapabilities(0)
        val PHOTOS = ContactCapabilities(1L shl 0)
    }
}

/** `mmsMaxBytes` is the carrier's MMS size limit, `0` when unknown. */
@Serializable
data class MessageCounters(
    val revision: Long,
    val unread: Long,
    val capabilities: MessageCapabilities,
    @SerialName("mms_max_bytes") val mmsMaxBytes: Long,
)

@Serializable
data class CallCounters(
    @SerialName("call_log_revision") val callLogRevision: Long,
    @SerialName("voicemail_revision") val voicemailRevision: Long,
    val missed: Long,
    @SerialName("unheard_voicemails") val unheardVoicemails: Long,
    val capabilities: CallCapabilities,
)

@Serializable
data class ContactCounters(val revision: Long, val count: Long, val capabilities: ContactCapabilities)
