package com.crownos.link.protocol

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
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
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

@Serializable
data class BatteryDocument(
    val percent: Int,
    val charging: Boolean,
    @SerialName("time_to_empty_min") val timeToEmptyMinutes: Int? = null,
)

@Serializable
data class VolumeDocument(val percent: Int, val muted: Boolean)

@Serializable
data class MediaSessionDocument(
    val app: String,
    val title: String,
    val artist: String,
    @SerialName("position_ms") val positionMillis: Long,
    @SerialName("duration_ms") val durationMillis: Long,
    val playing: Boolean,
)

@Serializable
data class HotspotDocument(val enabled: Boolean, val ssid: String? = null)

@Serializable
enum class CallStatus { Ringing, Dialing, Active, Held, Ended }

@Serializable
data class CallInfo(
    @SerialName("call_id") val callId: String,
    val number: String,
    @SerialName("contact_name") val contactName: String? = null,
    val status: CallStatus,
    @SerialName("answered_unix_ms") val answeredUnixMillis: Long? = null,
)

@Serializable
data class CallStateDocument(val calls: List<CallInfo>)

@Serializable
data class NotificationAction(
    val id: String,
    val label: String,
    @SerialName("accepts_text") val acceptsText: Boolean,
)

@Serializable
data class NotificationEntry(
    val id: String,
    val app: String,
    val title: String,
    val body: String,
    val actions: List<NotificationAction>,
)

@Serializable
data class NotificationsDocument(val active: List<NotificationEntry>)

data class ClipboardDocument(val mime: String, val text: String?) {
    fun toJson(): JsonObject = buildJsonObject {
        put("mime", mime)
        put("content", buildJsonObject { put("Inline", text.orEmpty()) })
    }

    companion object {
        const val MAX_INLINE_BYTES = 60 * 1024

        fun parse(json: JsonElement?): ClipboardDocument? {
            val fields = (json as? JsonObject) ?: return null
            val content = fields["content"] ?: return null
            val text = if (content.variantName() == "Inline") {
                (content.jsonObject["Inline"] as? JsonPrimitive)?.content
            } else {
                null
            }
            return ClipboardDocument(fields.string("mime") ?: "text/plain", text)
        }
    }
}

@Serializable
data class HybridTimestamp(@SerialName("wall_ms") val wallMillis: Long, val counter: Long)

/** A frozen enum on the wire: `"Off"`, `"DoNotDisturb"` or `{"Named":"Work"}`. */
@Serializable(with = FocusModeSerializer::class)
sealed interface FocusMode {
    data object Off : FocusMode
    data object DoNotDisturb : FocusMode
    data class Named(val name: String) : FocusMode
}

private object FocusModeSerializer : KSerializer<FocusMode> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun serialize(encoder: Encoder, value: FocusMode) {
        val json = (encoder as? JsonEncoder) ?: throw SerializationException("FocusMode is JSON only")
        json.encodeJsonElement(
            when (value) {
                FocusMode.Off -> JsonPrimitive("Off")
                FocusMode.DoNotDisturb -> JsonPrimitive("DoNotDisturb")
                is FocusMode.Named -> buildJsonObject { put("Named", value.name) }
            },
        )
    }

    override fun deserialize(decoder: Decoder): FocusMode {
        val json = (decoder as? JsonDecoder) ?: throw SerializationException("FocusMode is JSON only")
        val element = json.decodeJsonElement()
        return when (element.variantName()) {
            "Off" -> FocusMode.Off
            "DoNotDisturb" -> FocusMode.DoNotDisturb
            "Named" -> FocusMode.Named(
                ((element as? JsonObject)?.get("Named") as? JsonPrimitive)?.content
                    ?: throw SerializationException("Named needs a name"),
            )
            else -> throw SerializationException("unknown focus mode")
        }
    }
}

/**
 * `stamp` is left out for a change made on this phone, which llts stamps on its own clock, and
 * set to the peer's stamp when republishing a mode adopted from that peer.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class FocusDocument(
    val mode: FocusMode,
    @SerialName("until_unix_ms") val untilUnixMillis: Long? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val stamp: HybridTimestamp? = null,
)

@Serializable
data class LiveProgress(val value: Long, val max: Long, val indeterminate: Boolean)

@Serializable
data class Chronometer(@SerialName("base_unix_ms") val baseUnixMillis: Long, @SerialName("counts_down") val countsDown: Boolean)

@Serializable
data class LiveActivity(
    val id: String,
    @SerialName("package") val packageName: String,
    val app: String,
    val title: String,
    val text: String,
    @SerialName("short_text") val shortText: String?,
    val category: String?,
    val progress: LiveProgress?,
    val chronometer: Chronometer?,
    val promoted: Boolean,
    @SerialName("color_argb") val colorArgb: Long?,
    val actions: List<NotificationAction>,
)

@Serializable
data class LiveActivitiesDocument(val activities: List<LiveActivity>)

/** `address` is an uppercase `AA:BB:CC:DD:EE:FF` Bluetooth address. */
@Serializable
data class Headset(val address: String, val name: String, val connected: Boolean)

@Serializable
data class AudioRoutesDocument(val headsets: List<Headset>)

fun <T> KSerializer<T>.encodeDocument(value: T): JsonElement = ProtocolJson.encodeToJsonElement(this, value)

fun <T> KSerializer<T>.decodeDocument(json: JsonElement?): T? {
    if (json == null || json is JsonNull) return null
    return try {
        ProtocolJson.decodeFromJsonElement(this, json)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
