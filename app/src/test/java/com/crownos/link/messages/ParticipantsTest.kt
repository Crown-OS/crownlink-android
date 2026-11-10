package com.crownos.link.messages

import com.crownos.link.phone.ContactMatch
import com.crownos.link.protocol.Participant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParticipantsTest {
    private val book = mapOf("+15550100" to ContactMatch("Ada", "0r1-2B3D"))

    @Test
    fun aComputerAllowedContactsSeesNames() {
        assertEquals(
            listOf(Participant("+15550100", "Ada", "0r1-2B3D"), Participant("+15550111", null, null)),
            SmsProvider.participants(listOf("+15550100", "+15550111"), book::get),
        )
    }

    @Test
    fun aComputerWithoutContactsSeesOnlyAddresses() {
        assertEquals(listOf(Participant("+15550100", null, null)), SmsProvider.participants(listOf("+15550100"), null))
        assertFalse(MessagesRequestHandler.contactsVisibleTo(peerAllowedContacts = false, contactsPermission = true))
        assertFalse(MessagesRequestHandler.contactsVisibleTo(peerAllowedContacts = true, contactsPermission = false))
        assertTrue(MessagesRequestHandler.contactsVisibleTo(peerAllowedContacts = true, contactsPermission = true))
    }

    @Test
    fun participantsAreCappedButCounted() {
        val crowd = List(40) { "+1555${it.toString().padStart(4, '0')}" }
        assertEquals(32, SmsProvider.participants(crowd, null).size)
    }
}
