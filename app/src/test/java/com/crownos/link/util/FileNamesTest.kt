package com.crownos.link.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamesTest {
    @Test
    fun keepsOnlyTheLastSegment() {
        assertEquals("report.pdf", FileNames.basename("../../etc/report.pdf"))
        assertEquals("a b.txt", FileNames.basename("  a b.txt "))
        assertEquals("nul.txt", FileNames.basename("n\u0000ul.txt"))
    }

    @Test
    fun refusesNamesThatAreNotFiles() {
        assertNull(FileNames.basename(""))
        assertNull(FileNames.basename("."))
        assertNull(FileNames.basename(".."))
        assertNull(FileNames.basename("folder/"))
    }

    @Test
    fun longNamesKeepTheirExtension() {
        val name = FileNames.basename("é".repeat(200) + ".jpeg")
        requireNotNull(name)
        assertTrue(name.endsWith(".jpeg"))
        assertTrue(name.utf8Length() <= FileNames.MAX_NAME_BYTES)
        assertEquals(FileNames.MAX_NAME_BYTES, name.utf8Length())
    }
}
