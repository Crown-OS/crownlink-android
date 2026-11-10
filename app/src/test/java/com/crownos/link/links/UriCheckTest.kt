package com.crownos.link.links

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UriCheckTest {
    @Test
    fun onlyAllowedSchemesPass() {
        assertEquals("tel:+15550100", UriCheck.check("tel:+15550100"))
        assertEquals("HTTPS://crownos.org", UriCheck.check("HTTPS://crownos.org"))
        assertEquals("geo:51.5,-0.12", UriCheck.check("geo:51.5,-0.12"))
        assertNull(UriCheck.check("javascript:alert(1)"))
        assertNull(UriCheck.check("intent://scan#Intent;end"))
        assertNull(UriCheck.check("file:///sdcard/a"))
        assertNull(UriCheck.check("no scheme"))
    }

    @Test
    fun longUrisAreRefused() {
        val base = "https://crownos.org/"
        assertEquals(2048, UriCheck.check(base + "a".repeat(2048 - base.length))?.length)
        assertNull(UriCheck.check(base + "a".repeat(2049 - base.length)))
        assertNull(UriCheck.check(base + "é".repeat(1100)))
    }

    @Test
    fun mailtoKeepsOnlyAddressAndTextFields() {
        assertEquals(
            "mailto:ada@example.org?subject=Hi&Body=see%20you",
            UriCheck.check("mailto:ada@example.org?subject=Hi&attach=/etc/passwd&Body=see%20you&attachment=x"),
        )
        assertEquals("mailto:ada@example.org", UriCheck.check("mailto:ada@example.org?attach=x"))
    }

    @Test
    fun sharedTextBecomesALinkWhenItIsOne() {
        assertEquals("https://crownos.org/a", UriCheck.fromSharedText("  https://crownos.org/a "))
        assertEquals("tel:+15550100", UriCheck.fromSharedText("+1 (555) 010-0"))
        assertEquals("https://crownos.org/docs?x=1", UriCheck.fromSharedText("crownos.org/docs?x=1"))
        assertEquals("https://example.com:8080", UriCheck.fromSharedText("example.com:8080"))
        assertNull(UriCheck.fromSharedText("12"))
        assertNull(UriCheck.fromSharedText("just some words"))
        assertNull(UriCheck.fromSharedText("javascript:alert(1)"))
    }
}
