package com.crownos.link.messages.mms

import java.io.ByteArrayOutputStream

/** One body part of an MMS: its MIME type, a file name for `Content-Location`, and its bytes. */
class MmsPart(val mime: String, val name: String, val bytes: ByteArray)

/**
 * Encodes an `m-send-req` (OMA WAP-209 MMS encapsulation, MMS 1.2) carrying a text part and any
 * attachments as `application/vnd.wap.multipart.related`, without SMIL, which every carrier
 * MMSC accepts for plain group texts and attachments.
 */
object MmsPduWriter {
    private const val MESSAGE_TYPE = 0x8C
    private const val SEND_REQUEST = 0x80
    private const val TRANSACTION_ID = 0x98
    private const val MMS_VERSION = 0x8D
    private const val VERSION_1_2 = 0x92
    private const val FROM = 0x89
    private const val INSERT_ADDRESS_TOKEN = 0x81
    private const val TO = 0x97
    private const val CONTENT_TYPE = 0x84
    private const val MULTIPART_RELATED = 0xB3
    private const val TEXT_PLAIN = 0x83
    private const val CHARSET = 0x81
    private const val UTF_8 = 0xEA
    private const val CONTENT_LOCATION = 0x8E
    private const val CONTENT_ID = 0xC0
    private const val QUOTE = 0x22
    private const val QUOTE_TEXT = 0x7F
    private const val SEVEN_BITS = 0x7F
    private const val CONTINUE = 0x80
    private const val PHONE_SUFFIX = "/TYPE=PLMN"
    private const val TEXT_NAME = "text_0.txt"

    fun sendRequest(transactionId: String, recipients: List<String>, text: String, attachments: List<MmsPart>): ByteArray {
        val pdu = ByteArrayOutputStream()
        pdu.write(MESSAGE_TYPE)
        pdu.write(SEND_REQUEST)
        pdu.write(TRANSACTION_ID)
        pdu.textString(transactionId)
        pdu.write(MMS_VERSION)
        pdu.write(VERSION_1_2)
        pdu.write(FROM)
        pdu.write(1)
        pdu.write(INSERT_ADDRESS_TOKEN)
        recipients.forEach { recipient ->
            pdu.write(TO)
            pdu.textString(address(recipient))
        }
        pdu.write(CONTENT_TYPE)
        pdu.write(MULTIPART_RELATED)
        val parts = buildList {
            if (text.isNotEmpty()) add(MmsPart("text/plain", TEXT_NAME, text.toByteArray(Charsets.UTF_8)))
            addAll(attachments)
        }
        pdu.uintVar(parts.size)
        parts.forEachIndexed { index, part -> pdu.part(part, index) }
        return pdu.toByteArray()
    }

    /** Phone numbers keep only their digits and a leading `+`; e-mail addresses go as they are. */
    private fun address(recipient: String): String =
        if ('@' in recipient) recipient else recipient.filterIndexed { index, char -> char.isDigit() || (char == '+' && index == 0) } + PHONE_SUFFIX

    private fun ByteArrayOutputStream.part(part: MmsPart, index: Int) {
        val headers = ByteArrayOutputStream()
        if (part.mime == "text/plain") {
            headers.write(3)
            headers.write(TEXT_PLAIN)
            headers.write(CHARSET)
            headers.write(UTF_8)
        } else {
            headers.textString(part.mime)
        }
        headers.write(CONTENT_LOCATION)
        headers.textString(part.name)
        headers.write(CONTENT_ID)
        headers.write(QUOTE)
        headers.write("<part$index>".toByteArray(Charsets.US_ASCII))
        headers.write(0)
        val encoded = headers.toByteArray()
        uintVar(encoded.size)
        uintVar(part.bytes.size)
        write(encoded)
        write(part.bytes)
    }

    private fun ByteArrayOutputStream.textString(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.isNotEmpty() && bytes[0].toInt() and CONTINUE != 0) write(QUOTE_TEXT)
        write(bytes)
        write(0)
    }

    private fun ByteArrayOutputStream.uintVar(value: Int) {
        val groups = ArrayDeque<Int>()
        var rest = value
        do {
            groups.addFirst(rest and SEVEN_BITS)
            rest = rest ushr 7
        } while (rest != 0)
        groups.forEachIndexed { index, group -> write(if (index < groups.lastIndex) group or CONTINUE else group) }
    }
}
