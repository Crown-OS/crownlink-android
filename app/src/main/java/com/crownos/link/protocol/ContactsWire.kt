package com.crownos.link.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `ContactsContract.CommonDataKinds.Phone.TYPE_*`, verbatim; an unknown one shows its label or "Other". */
@Serializable
@JvmInline
value class PhoneKind(val code: Int) {
    companion object {
        val HOME = PhoneKind(1)
        val MOBILE = PhoneKind(2)
        val WORK = PhoneKind(3)
        val OTHER = PhoneKind(7)
        val MAIN = PhoneKind(12)
    }
}

@Serializable
data class ContactPhone(val number: String, val kind: PhoneKind, val label: String?)

/** `contactKey` is the platform's `LOOKUP_KEY`. */
@Serializable
data class Contact(
    @SerialName("contact_key") val contactKey: String,
    val name: String,
    val starred: Boolean,
    val phones: List<ContactPhone>,
    val emails: List<String>,
    val organization: String?,
    @SerialName("photo_key") val photoKey: String?,
)

@Serializable
data class ListContacts(val request: Long, val page: PageRequest)

@Serializable
data class ContactPage(val request: Long, val items: List<Contact>, val next: String?)
