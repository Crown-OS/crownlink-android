package com.crownos.link.util

import org.junit.Assert.assertEquals
import org.junit.Test

class Utf8Test {
    @Test
    fun truncationNeverSplitsACharacter() {
        assertEquals("abc" to false, "abc".truncateUtf8(3))
        assertEquals("ab" to true, "abc".truncateUtf8(2))
        assertEquals("é" to true, "éé".truncateUtf8(3))
        assertEquals("" to true, "😀".truncateUtf8(3))
        assertEquals("a😀" to true, "a😀b".truncateUtf8(5))
        assertEquals(4, "😀".utf8Length())
    }
}
