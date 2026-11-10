package com.crownos.link.signals

import com.crownos.link.protocol.Contact
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PagingTest {
    @Test
    fun aPageStopsAtItsLimitAndKnowsMoreFollow() {
        val page = PageCollector(String.serializer(), 2)
        assertTrue(page.offer("a", "1"))
        assertTrue(page.offer("b", "2"))
        assertFalse(page.offer("c", "3"))
        assertEquals(listOf("1", "2"), page.items.map { it.cursor })
        assertTrue(page.hasMore)
        assertFalse(page.oversized)
    }

    @Test
    fun aPageStopsAtItsByteBudget() {
        val page = PageCollector(String.serializer(), WireLimits.MAX_PAGE_ITEMS)
        val item = "x".repeat(20 * 1024)
        assertTrue(page.offer(item, "1"))
        assertTrue(page.offer(item, "2"))
        assertFalse(page.offer(item, "3"))
        assertEquals(2, page.items.size)
        assertTrue(page.hasMore)
    }

    @Test
    fun aFirstItemLargerThanThePageIsOversized() {
        val page = PageCollector(String.serializer(), 10)
        assertFalse(page.offer("x".repeat(WireLimits.PAGE_BUDGET_BYTES), "1"))
        assertTrue(page.oversized)
        assertTrue(page.items.isEmpty())
    }

    @Test
    fun theEstimateCountsStringsAndListElements() {
        val contact = Contact("k", "Ada", false, emptyList(), listOf("a@b.c"), null, null)
        val estimate = PageCollector.estimatedBytes(com.crownos.link.protocol.ProtocolJson.encodeToJsonElement(Contact.serializer(), contact))
        assertEquals("k".length + "Ada".length + "a@b.c".length + 8, estimate)
    }

    @Test
    fun limitsAreClampedToTheWireCap() {
        val page = PageCollector(String.serializer(), 10_000)
        repeat(WireLimits.MAX_PAGE_ITEMS) { assertTrue(page.offer("", it.toString())) }
        assertFalse(page.offer("", "last"))
    }

    @Test
    fun timeCursorsRoundTripAndOrderNewestFirst() {
        val cursor = TimeCursor(1_700_000_000_000, 41)
        assertEquals(cursor, TimeCursor.parse(cursor.encode()))
        assertTrue(cursor.precedes(1_700_000_000_000, 40))
        assertFalse(cursor.precedes(1_700_000_000_000, 41))
        assertTrue(cursor.precedes(1_699_999_999_999, 99))
        assertNull(TimeCursor.parse("1700000000000"))
        assertNull(TimeCursor.parse("a:b"))
    }

    @Test
    fun sortKeyCursorsSplitAtTheLastColon() {
        assertEquals(SortKeyCursor("lovelace:ada", 31), SortKeyCursor.parse("lovelace:ada:31"))
        assertEquals("lovelace:ada:31", SortKeyCursor("lovelace:ada", 31).encode())
        assertEquals(SortKeyCursor("", 2), SortKeyCursor.parse(":2"))
        assertNull(SortKeyCursor.parse("no-id"))
    }
}
