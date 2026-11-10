package com.crownos.link.messages.mms

import org.junit.Assert.assertEquals
import org.junit.Test

class MmsPduWriterTest {
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private fun ascii(text: String) = hex(text.toByteArray(Charsets.US_ASCII))

    @Test
    fun aGroupTextEncodesAsAnMmsSendRequest() {
        val pdu = MmsPduWriter.sendRequest("T1", listOf("+1 555-0100", "+44 20 7946 0958"), "hi", emptyList())
        val expected = "8c80" + "98" + ascii("T1") + "00" + "8d92" + "890181" +
            "97" + ascii("+15550100/TYPE=PLMN") + "00" +
            "97" + ascii("+442079460958/TYPE=PLMN") + "00" +
            "84b3" + "01" +
            "1a" + "02" +
            "038381ea" + "8e" + ascii("text_0.txt") + "00" + "c022" + ascii("<part0>") + "00" +
            ascii("hi")
        assertEquals(expected, hex(pdu))
    }

    @Test
    fun attachmentsFollowTheTextWithTheirOwnTypeAndLongLengthsUseUintvars() {
        val image = ByteArray(200) { 7 }
        val pdu = MmsPduWriter.sendRequest("T", listOf("ada@example.org"), "", listOf(MmsPart("image/png", "a.png", image)))
        val headers = ascii("image/png") + "00" + "8e" + ascii("a.png") + "00" + "c022" + ascii("<part0>") + "00"
        val expected = "8c80" + "98" + ascii("T") + "00" + "8d92" + "890181" +
            "97" + ascii("ada@example.org") + "00" +
            "84b3" + "01" +
            "%02x".format(headers.length / 2) + "8148" +
            headers + hex(image)
        assertEquals(expected, hex(pdu))
    }
}
