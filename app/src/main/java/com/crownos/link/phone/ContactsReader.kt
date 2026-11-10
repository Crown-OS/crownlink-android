package com.crownos.link.phone

import android.content.Context
import android.database.Cursor
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import com.crownos.link.protocol.Contact
import com.crownos.link.protocol.ContactPhone
import com.crownos.link.protocol.PhoneKind
import com.crownos.link.signals.PageCollector
import com.crownos.link.signals.SortKeyCursor
import com.crownos.link.signals.WireLimits
import com.crownos.link.util.int
import com.crownos.link.util.long
import com.crownos.link.util.placeholders
import com.crownos.link.util.rows
import com.crownos.link.util.stringOrNull
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private data class ContactRow(val id: Long, val lookupKey: String, val name: String, val sortKey: String, val starred: Boolean)

private data class ContactDetails(val phones: List<ContactPhone>, val emails: List<String>, val organization: String?)

/**
 * Reads contacts by display name with a `"<sort_key>:<_id>"` keyset; needs `READ_CONTACTS`.
 * Photos need the blob lane this build lacks, so `photo_key` is always `null`.
 */
@Singleton
class ContactsReader @Inject constructor(@ApplicationContext private val context: Context) {
    fun page(page: PageCollector<Contact>, after: SortKeyCursor?, limit: Int) {
        val rows = contactRows(after, limit + 1)
        val details = details(rows.map { it.id })
        for (row in rows) {
            val detail = details[row.id]
            val contact = Contact(
                contactKey = row.lookupKey,
                name = row.name,
                starred = row.starred,
                phones = detail?.phones.orEmpty(),
                emails = detail?.emails.orEmpty(),
                organization = detail?.organization,
                photoKey = null,
            )
            if (!page.offer(contact, SortKeyCursor(row.sortKey, row.id).encode())) return
        }
    }

    fun count(): Long =
        context.contentResolver.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID), NAMED, null, null)?.use { it.count.toLong() } ?: 0

    private fun contactRows(after: SortKeyCursor?, limit: Int): List<ContactRow> {
        val uri = Contacts.CONTENT_URI.buildUpon().appendQueryParameter(ContactsContract.LIMIT_PARAM_KEY, limit.toString()).build()
        val selection = listOfNotNull(NAMED, after?.let { "(${Contacts.SORT_KEY_PRIMARY} > ? OR (${Contacts.SORT_KEY_PRIMARY} = ? AND ${Contacts._ID} > ?))" })
            .joinToString(" AND ")
        val arguments = after?.let { arrayOf(it.sortKey, it.sortKey, it.id.toString()) }
        return context.contentResolver.query(uri, CONTACT_COLUMNS, selection, arguments, "${Contacts.SORT_KEY_PRIMARY} ASC, ${Contacts._ID} ASC")
            ?.use { cursor -> cursor.rows(::contactRow).take(limit).toList() }
            .orEmpty()
    }

    private fun details(contactIds: List<Long>): Map<Long, ContactDetails> {
        if (contactIds.isEmpty()) return emptyMap()
        val selection = "${Data.CONTACT_ID} IN (${placeholders(contactIds.size)}) AND ${Data.MIMETYPE} IN (?, ?, ?)"
        val arguments = (contactIds.map(Long::toString) + listOf(Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE)).toTypedArray()
        val phones = HashMap<Long, MutableList<ContactPhone>>()
        val emails = HashMap<Long, MutableList<String>>()
        val organizations = HashMap<Long, String>()
        context.contentResolver.query(Data.CONTENT_URI, DATA_COLUMNS, selection, arguments, "${Data.IS_SUPER_PRIMARY} DESC, ${Data.IS_PRIMARY} DESC")?.use { cursor ->
            cursor.rows { it }.forEach { row ->
                val contact = row.long(Data.CONTACT_ID)
                val value = row.stringOrNull(Data.DATA1)?.ifBlank { null } ?: return@forEach
                when (row.stringOrNull(Data.MIMETYPE)) {
                    Phone.CONTENT_ITEM_TYPE -> phones.getOrPut(contact, ::mutableListOf).addCapped(phone(row, value))
                    Email.CONTENT_ITEM_TYPE -> emails.getOrPut(contact, ::mutableListOf).addCapped(value)
                    Organization.CONTENT_ITEM_TYPE -> organizations.putIfAbsent(contact, value)
                }
            }
        }
        return contactIds.associateWith { ContactDetails(phones[it].orEmpty(), emails[it].orEmpty(), organizations[it]) }
    }

    private fun phone(row: Cursor, number: String): ContactPhone {
        val kind = row.int(Phone.TYPE)
        val label = row.stringOrNull(Phone.LABEL)?.takeIf { kind == Phone.TYPE_CUSTOM }
        return ContactPhone(number, PhoneKind(kind), label)
    }

    private fun <T> MutableList<T>.addCapped(value: T) {
        if (size < WireLimits.MAX_CONTACT_FIELDS && value !in this) add(value)
    }

    private companion object {
        val NAMED = "${Contacts.DISPLAY_NAME_PRIMARY} IS NOT NULL"
        val CONTACT_COLUMNS = arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.SORT_KEY_PRIMARY, Contacts.STARRED)
        val DATA_COLUMNS = arrayOf(Data.CONTACT_ID, Data.MIMETYPE, Data.DATA1, Phone.TYPE, Phone.LABEL)

        fun contactRow(cursor: Cursor) = ContactRow(
            id = cursor.long(Contacts._ID),
            lookupKey = cursor.stringOrNull(Contacts.LOOKUP_KEY).orEmpty(),
            name = cursor.stringOrNull(Contacts.DISPLAY_NAME_PRIMARY).orEmpty(),
            sortKey = cursor.stringOrNull(Contacts.SORT_KEY_PRIMARY).orEmpty(),
            starred = cursor.int(Contacts.STARRED) != 0,
        )
    }
}
