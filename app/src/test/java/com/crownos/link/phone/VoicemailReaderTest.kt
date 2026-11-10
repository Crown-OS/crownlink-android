package com.crownos.link.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoicemailReaderTest {
    @Test
    fun contentQueryRowsParseEvenWithCommasAndBreaksInTranscripts() {
        val output = """
            Row: 0 _id=12, number=+15550100, date=1700000000000, duration=31, is_read=0, transcription=call me back, please,
            it's about the keys, number=5
            Row: 1 _id=11, number=+15550111, date=1690000000000, duration=4, is_read=1, transcription=NULL
        """.trimIndent() + "\n"
        assertEquals(
            listOf(
                VoicemailRow(12, "+15550100", 1_700_000_000_000, 31, false, "call me back, please,\nit's about the keys, number=5"),
                VoicemailRow(11, "+15550111", 1_690_000_000_000, 4, true, null),
            ),
            VoicemailReader.parseContentQuery(output),
        )
    }

    @Test
    fun anEmptyAnswerIsNoVoicemailAndAnythingElseIsAFailure() {
        assertEquals(emptyList<VoicemailRow>(), VoicemailReader.parseContentQuery("No result found.\n"))
        assertNull(VoicemailReader.parseContentQuery("Error while accessing provider:com.android.voicemail"))
        assertNull(VoicemailReader.parseContentQuery("Row: 0 _id=x, number=1, date=2, duration=3, is_read=0, transcription=NULL"))
    }
}
