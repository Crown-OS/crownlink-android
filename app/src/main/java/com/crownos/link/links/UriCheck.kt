package com.crownos.link.links

import com.crownos.link.signals.WireLimits
import com.crownos.link.util.utf8Length

/**
 * The same rule crownlink-linux applies: at most [WireLimits.MAX_URI_BYTES], one of a few
 * harmless schemes, and `mailto:` keeping only its address and text fields (never `attach=`).
 */
object UriCheck {
    val ALLOWED_SCHEMES = setOf("http", "https", "mailto", "geo", "tel", "sms", "smsto")
    private val MAILTO_FIELDS = setOf("to", "cc", "bcc", "subject", "body")
    private val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]*$")
    private val PHONE_NUMBER = Regex("^\\+?[0-9 ()./-]+$")
    private val WEB_ADDRESS = Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+(:[0-9]{1,5})?([/?#]\\S*)?$")
    private const val MIN_PHONE_DIGITS = 3

    /** The URI as it may be opened, or `null` when it must be refused. */
    fun check(uri: String): String? {
        val scheme = uri.substringBefore(':', missingDelimiterValue = "").takeIf { SCHEME.matches(it) } ?: return null
        val lowered = scheme.lowercase()
        if (lowered !in ALLOWED_SCHEMES) return null
        val checked = if (lowered == "mailto") stripMailto(uri.substring(scheme.length + 1), scheme) else uri
        return checked.takeIf { it.utf8Length() <= WireLimits.MAX_URI_BYTES }
    }

    /** Shared or selected text as a URI to open: itself, a phone number as `tel:`, or a bare web address as `https:`. */
    fun fromSharedText(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        check(trimmed)?.let { return it }
        if (PHONE_NUMBER.matches(trimmed) && trimmed.count(Char::isDigit) >= MIN_PHONE_DIGITS) {
            return check("tel:" + trimmed.filterIndexed { index, char -> char.isDigit() || (char == '+' && index == 0) })
        }
        if (WEB_ADDRESS.matches(trimmed)) return check("https://$trimmed")
        return null
    }

    private fun stripMailto(rest: String, scheme: String): String {
        val address = rest.substringBefore('?')
        val fields = rest.substringAfter('?', missingDelimiterValue = "")
            .split('&')
            .filter { field -> field.substringBefore('=').lowercase() in MAILTO_FIELDS }
        return buildString {
            append(scheme).append(':').append(address)
            if (fields.isNotEmpty()) append('?').append(fields.joinToString("&"))
        }
    }
}
