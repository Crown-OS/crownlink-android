package com.crownos.link.protocol

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.long
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
data class Participant(
    val address: String,
    val name: String?,
    @SerialName("contact_key") val contactKey: String?,
)

@Serializable
data class Conversation(
    @SerialName("thread_id") val threadId: Long,
    val participants: List<Participant>,
    @SerialName("participant_count") val participantCount: Int,
    val snippet: String,
    @SerialName("last_unix_ms") val lastUnixMillis: Long,
    val unread: Long,
    @SerialName("has_attachments") val hasAttachments: Boolean,
)

/** `Telephony.TextBasedSmsColumns.TYPE_*`, verbatim. */
@Serializable
@JvmInline
value class MessageFolder(val code: Int) {
    companion object {
        val INBOX = MessageFolder(1)
        val SENT = MessageFolder(2)
        val DRAFT = MessageFolder(3)
        val OUTBOX = MessageFolder(4)
        val FAILED = MessageFolder(5)
        val QUEUED = MessageFolder(6)
    }
}

@Serializable
@JvmInline
value class DeliveryStatus(val code: Int) {
    companion object {
        val NONE = DeliveryStatus(0)
        val PENDING = DeliveryStatus(1)
        val SENT = DeliveryStatus(2)
        val DELIVERED = DeliveryStatus(3)
        val FAILED = DeliveryStatus(4)
    }
}

/** `width`/`height` are `0` when unknown. */
@Serializable
data class Attachment(
    val key: String,
    val mime: String,
    val name: String?,
    val len: Long,
    @SerialName("thumbnail_key") val thumbnailKey: String?,
    val width: Int,
    val height: Int,
)

@Serializable
data class AttachmentSpec(val blob: Long, val len: Long, val mime: String)

/** `sender` is `null` for a message this phone sent. */
@Serializable
data class MessageItem(
    @SerialName("thread_id") val threadId: Long,
    @SerialName("message_id") val messageId: String,
    val folder: MessageFolder,
    val sender: String?,
    @SerialName("unix_ms") val unixMillis: Long,
    val text: String?,
    @SerialName("text_truncated") val textTruncated: Boolean,
    val read: Boolean,
    val status: DeliveryStatus,
    val attachments: List<Attachment>,
    @SerialName("attachments_omitted") val attachmentsOmitted: Int,
    @SerialName("sim_slot") val simSlot: Int?,
)

/** A frozen, externally tagged enum on the wire: `{"Added":{…}}`, `{"Updated":{…}}`, `{"Deleted":{…}}`. */
@Serializable(with = MessageChangeSerializer::class)
sealed interface MessageChange {
    data class Added(val item: MessageItem) : MessageChange
    data class Updated(val item: MessageItem) : MessageChange
    data class Deleted(val threadId: Long, val messageId: String) : MessageChange
}

private object MessageChangeSerializer : KSerializer<MessageChange> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun serialize(encoder: Encoder, value: MessageChange) {
        val json = (encoder as? JsonEncoder) ?: throw SerializationException("MessageChange is JSON only")
        val item = MessageItem.serializer()
        json.encodeJsonElement(
            buildJsonObject {
                when (value) {
                    is MessageChange.Added -> put("Added", json.json.encodeToJsonElement(item, value.item))
                    is MessageChange.Updated -> put("Updated", json.json.encodeToJsonElement(item, value.item))
                    is MessageChange.Deleted -> put("Deleted", buildJsonObject {
                        put("thread_id", value.threadId)
                        put("message_id", value.messageId)
                    })
                }
            },
        )
    }

    override fun deserialize(decoder: Decoder): MessageChange {
        val json = (decoder as? JsonDecoder) ?: throw SerializationException("MessageChange is JSON only")
        val element = json.decodeJsonElement()
        val body = element.variantBody() ?: throw SerializationException("MessageChange needs a body")
        val item = MessageItem.serializer()
        return when (element.variantName()) {
            "Added" -> MessageChange.Added(json.json.decodeFromJsonElement(item, body))
            "Updated" -> MessageChange.Updated(json.json.decodeFromJsonElement(item, body))
            "Deleted" -> MessageChange.Deleted(
                body["thread_id"]?.jsonPrimitive?.long ?: throw SerializationException("Deleted needs thread_id"),
                body.string("message_id") ?: throw SerializationException("Deleted needs message_id"),
            )
            else -> throw SerializationException("unknown MessageChange")
        }
    }
}

@Serializable
data class ListConversations(val request: Long, val page: PageRequest)

@Serializable
data class ConversationPage(val request: Long, val items: List<Conversation>, val next: String?)

@Serializable
data class ListMessages(val request: Long, @SerialName("thread_id") val threadId: Long, val page: PageRequest)

@Serializable
data class MessagePage(
    val request: Long,
    @SerialName("thread_id") val threadId: Long,
    val items: List<MessageItem>,
    val next: String?,
)

@Serializable
data class SendMessage(
    val request: Long,
    @SerialName("thread_id") val threadId: Long?,
    val recipients: List<String>,
    val text: String,
    val attachments: List<AttachmentSpec>,
    @SerialName("sim_slot") val simSlot: Int?,
)

@Serializable
data class MarkRead(val request: Long, @SerialName("thread_id") val threadId: Long)

@Serializable
data class MessageEvent(val change: MessageChange)
