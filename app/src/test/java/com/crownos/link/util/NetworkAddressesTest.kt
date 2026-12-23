package com.crownos.link.util

import java.net.InetAddress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkAddressesTest {
    @Test
    fun onlyUnicastPeerAddressesUsableByTheAndroidSocketAreAnnounced() {
        assertTrue(InetAddress.getByName("192.168.0.42").isLltsEndpoint())
        for (host in listOf("fe80::1", "fd00::1", "127.0.0.1", "224.0.0.1", "0.0.0.0")) {
            assertFalse(host, InetAddress.getByName(host).isLltsEndpoint())
        }
    }
}
