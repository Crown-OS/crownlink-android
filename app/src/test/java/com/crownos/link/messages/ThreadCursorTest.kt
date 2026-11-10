package com.crownos.link.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThreadCursorTest {
    private fun sms(date: Long, id: Long) = ThreadPosition(date, MessageTable.Sms, id)

    private fun mms(date: Long, id: Long) = ThreadPosition(date, MessageTable.Mms, id)

    private fun merge(smsRows: List<ThreadPosition>, mmsRows: List<ThreadPosition>, after: ThreadPosition?) =
        mergeThread(smsRows.asSequence(), mmsRows.asSequence(), after) { it }.toList()

    @Test
    fun positionsRoundTrip() {
        assertEquals(sms(1_700_000_000_000, 41), ThreadPosition.parse("1700000000000:s:41"))
        assertEquals("1700000000000:m:7", mms(1_700_000_000_000, 7).encode())
        assertNull(ThreadPosition.parse("1700000000000:x:41"))
        assertNull(ThreadPosition.parse("1700000000000:41"))
    }

    @Test
    fun aThreadMergesNewestFirstWithSmsBeforeMmsAtTheSameMillisecond() {
        val smsRows = listOf(sms(3_000, 9), sms(2_000, 8), sms(2_000, 5))
        val mmsRows = listOf(mms(3_000, 4), mms(2_000, 6), mms(1_000, 1))
        assertEquals(
            listOf(sms(3_000, 9), mms(3_000, 4), sms(2_000, 8), sms(2_000, 5), mms(2_000, 6), mms(1_000, 1)),
            merge(smsRows, mmsRows, null),
        )
    }

    @Test
    fun aCursorResumesExactlyAfterItsPositionAcrossTies() {
        val smsRows = listOf(sms(2_000, 8), sms(2_000, 5), sms(1_500, 2))
        val mmsRows = listOf(mms(2_000, 6), mms(2_000, 3), mms(1_000, 1))
        assertEquals(listOf(sms(2_000, 5), mms(2_000, 6), mms(2_000, 3), sms(1_500, 2), mms(1_000, 1)), merge(smsRows, mmsRows, sms(2_000, 8)))
        assertEquals(listOf(mms(2_000, 3), sms(1_500, 2), mms(1_000, 1)), merge(smsRows, mmsRows, mms(2_000, 6)))
    }

    @Test
    fun mmsInTheSameSecondAsAnSmsMillisecondStayOrdered() {
        val smsRows = listOf(sms(5_999, 3), sms(5_001, 2))
        val mmsRows = listOf(mms(5_000, 7))
        assertEquals(listOf(sms(5_999, 3), sms(5_001, 2), mms(5_000, 7)), merge(smsRows, mmsRows, null))
        assertEquals(listOf(mms(5_000, 7)), merge(smsRows, mmsRows, sms(5_001, 2)))
    }

    @Test
    fun tiesAreSortedByIdWhenAProviderIgnoresTheOrder() {
        val rows = listOf(3_000L to 1L, 3_000L to 4L, 2_000L to 2L, 2_000L to 9L)
        assertEquals(listOf(3_000L to 4L, 3_000L to 1L, 2_000L to 9L, 2_000L to 2L), sortTies(rows.asSequence(), { it.first }, { it.second }).toList())
    }
}
