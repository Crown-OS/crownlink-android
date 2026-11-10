package com.crownos.link.protocol

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** `feature` is a [Feature.bit]; `key` reaches Kotlin parsed, as [BlobKey]. */
@Serializable
data class FetchBlob(val request: Long, val feature: Int, val key: String)

/** A key llts-android parsed and matched to the fetch's feature before Kotlin sees it. */
sealed interface BlobKey {
    val feature: Feature

    data class SmsText(val id: Long, val dateMillis: Long) : BlobKey {
        override val feature get() = Feature.Messages
        override fun toString() = "sms-text/$id/$dateMillis"
    }

    data class MmsPart(val partId: Long, val dateMillis: Long) : BlobKey {
        override val feature get() = Feature.Messages
        override fun toString() = "mms-part/$partId/$dateMillis"
    }

    data class MmsThumb(val partId: Long, val dateMillis: Long, val edge: Int) : BlobKey {
        override val feature get() = Feature.Messages
        override fun toString() = "mms-thumb/$partId/$dateMillis/$edge"
    }

    data class ContactPhoto(val contactId: Long, val photoId: Long) : BlobKey {
        override val feature get() = Feature.Contacts
        override fun toString() = "contact-photo/$contactId/$photoId"
    }

    data class Voicemail(val id: Long, val dateMillis: Long) : BlobKey {
        override val feature get() = Feature.CallHistory
        override fun toString() = "voicemail/$id/$dateMillis"
    }

    data class Drag(val drag: Long, val index: Int) : BlobKey {
        override val feature get() = Feature.DragDrop
        override fun toString() = "drag/$drag/$index"
    }

    companion object {
        const val MAX_THUMB_EDGE = 1024

        /** Reads the `parsed_key` of a `FetchBlobV1` signal event, such as `{"MmsThumb":{"part_id":1,"date_ms":2,"edge":256}}`. */
        fun fromParsed(json: JsonElement?): BlobKey? {
            val body = json?.variantBody() ?: return null
            return when (json.variantName()) {
                "SmsText" -> SmsText(body.long("id") ?: return null, body.long("date_ms") ?: return null)
                "MmsPart" -> MmsPart(body.long("part_id") ?: return null, body.long("date_ms") ?: return null)
                "MmsThumb" -> MmsThumb(
                    body.long("part_id") ?: return null,
                    body.long("date_ms") ?: return null,
                    body["edge"]?.jsonPrimitive?.intOrNull?.takeIf { it in 1..MAX_THUMB_EDGE } ?: return null,
                )
                "ContactPhoto" -> ContactPhoto(body.long("contact_id") ?: return null, body.long("photo_id") ?: return null)
                "Voicemail" -> Voicemail(body.long("id") ?: return null, body.long("date_ms") ?: return null)
                "Drag" -> Drag(body.long("drag") ?: return null, body["index"]?.jsonPrimitive?.intOrNull ?: return null)
                else -> null
            }
        }

        private fun JsonObject.long(key: String): Long? = get(key)?.jsonPrimitive?.longOrNull
    }
}
