package com.crownos.link.files

import com.crownos.link.llts.LltsEvent
import com.crownos.link.llts.LltsEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FfspEventTest {
    @Test
    fun nativeReceiptAndCancellationKeepTheSameUnsignedTransferId() {
        assertEquals(
            LltsEvent.FileReceiving("ab", 4294967295L, "note.txt", 0, 8),
            LltsEvents.decode("""{"type":"fileReceiving","peer":"ab","transferId":4294967295,"name":"note.txt","delivered":0,"total":8}"""),
        )
        assertEquals(
            LltsEvent.FileFailed("ab", "Transfer cancelled", transferId = 4294967295L),
            LltsEvents.decode("""{"type":"fileFailed","peer":"ab","transferId":4294967295,"reason":"Transfer cancelled"}"""),
        )
    }

    @Test
    fun engineEventsParseIntoTheirKinds() {
        assertEquals(
            FfspEvent.Offered("d", 3, listOf(OfferedFile("report.pdf", 2048))),
            FfspEvent.parse("""{"type":"transferOffered","device":"d","transfer":3,"entries":[{"name":"report.pdf","len":2048}]}"""),
        )
        assertEquals(
            FfspEvent.Progress("d", 512, 2048),
            FfspEvent.parse("""{"type":"transferProgress","device":"d","deliveredBytes":512,"totalBytes":2048,"lanes":[]}"""),
        )
        val finished = FfspEvent.parse("""{"type":"transferFinished","device":"d","outcome":"Completed"}""")
        assertTrue((finished as FfspEvent.Finished).completed)
        assertEquals(FfspEvent.Failed("no route"), FfspEvent.parse("""{"type":"laneFailed","medium":2,"endpoint":"x","reason":"no route"}"""))
        assertNull(FfspEvent.parse("""{"type":"laneOpened","device":"d","lane":1,"medium":2}"""))
        assertNull(FfspEvent.parse("not json"))
    }

    @Test
    fun theRuntimeFileOfferCarriesTheHostToDial() {
        assertEquals(
            LltsEvent.FileOffer("ab", 7, "192.168.1.4"),
            LltsEvents.decode("""{"type":"fileOffer","peer":"ab","transferId":7,"host":"192.168.1.4"}"""),
        )
        assertEquals(LltsEvent.FileOffer("ab", 7, null), LltsEvents.decode("""{"type":"fileOffer","peer":"ab","transferId":7,"host":null}"""))
    }
}
