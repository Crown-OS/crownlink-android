package com.crownos.link.protocol

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class WifiSecurity(val code: Int) {
    companion object {
        val OPEN = WifiSecurity(0)
        val OWE = WifiSecurity(1)
        val WEP = WifiSecurity(2)
        val WPA_PSK = WifiSecurity(3)
        val WPA3_SAE = WifiSecurity(4)
    }
}

/** `request` answers our own `WifiRequestV1`; `null` is an unsolicited share the user must approve. */
@Serializable
data class WifiCredentials(
    val request: Long?,
    val ssid: String,
    val security: WifiSecurity,
    val passphrase: String,
    val hidden: Boolean,
) {
    override fun toString() =
        "WifiCredentials(request=$request, ssid=$ssid, security=$security, passphrase=<redacted>, hidden=$hidden)"
}

@Serializable
data class WifiRequest(val request: Long, val ssid: String)
