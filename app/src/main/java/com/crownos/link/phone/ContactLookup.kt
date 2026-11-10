package com.crownos.link.phone

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import com.crownos.link.util.stringOrNull
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** A phone number's contact: its display name and `LOOKUP_KEY`. */
data class ContactMatch(val name: String?, val lookupKey: String?)

@Singleton
class ContactLookup @Inject constructor(@ApplicationContext private val context: Context) {
    /** A lookup that remembers each number's answer for the life of one page. */
    fun session(): (String) -> ContactMatch? {
        val cache = HashMap<String, ContactMatch?>()
        return { number -> cache.getOrPut(number) { find(number) } }
    }

    private fun find(number: String): ContactMatch? {
        if (number.isBlank()) return null
        val uri = PhoneLookup.CONTENT_FILTER_URI.buildUpon().appendPath(number).build()
        return query(uri)
    }

    private fun query(uri: Uri): ContactMatch? = try {
        context.contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME, PhoneLookup.LOOKUP_KEY), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) ContactMatch(cursor.stringOrNull(PhoneLookup.DISPLAY_NAME), cursor.stringOrNull(PhoneLookup.LOOKUP_KEY)) else null
        }
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
