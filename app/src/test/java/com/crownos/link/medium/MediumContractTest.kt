package com.crownos.link.medium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.File

class MediumContractTest {
    private fun accessoryAttribute(xml: String, name: String): String? {
        val element = Regex("<usb-accessory\\b[^>]*>").find(xml)?.value ?: return null
        return Regex("""\s$name="([^"]*)"""").find(element)?.groupValues?.get(1)
    }

    /** When the filter and the contract differ, Android starts nothing and reports nothing. */
    @Test
    fun theAccessoryFilterMatchesTheContract() {
        val filter = File("src/main/res/xml/crownlink_accessory_filter.xml").readText()
        assertEquals(MediumContract.ACCESSORY_MANUFACTURER, accessoryAttribute(filter, "manufacturer"))
        assertEquals(MediumContract.ACCESSORY_MODEL, accessoryAttribute(filter, "model"))
        assertEquals(MediumContract.ACCESSORY_VERSION, accessoryAttribute(filter, "version"))
    }

    @Test
    fun eachDirectionHasItsOwnRfcommService() {
        assertNotEquals(MediumContract.COMPUTER_RFCOMM_SERVICE, MediumContract.PHONE_RFCOMM_SERVICE)
    }

    @Test
    fun theLinkKindsUseTheMultipathMediumBytes() {
        assertEquals(listOf(4, 6, 7), LinkKind.entries.map { it.mediumByte })
    }
}
