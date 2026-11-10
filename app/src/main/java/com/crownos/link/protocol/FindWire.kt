package com.crownos.link.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class RingAction { Start, Stop }

@Serializable
data class Ring(val action: RingAction)

@Serializable
data class Locate(val request: Long)

@Serializable
data class Location(
    val request: Long,
    @SerialName("latitude_e7") val latitudeE7: Int,
    @SerialName("longitude_e7") val longitudeE7: Int,
    @SerialName("accuracy_m") val accuracyMeters: Long,
    @SerialName("altitude_m") val altitudeMeters: Int?,
    @SerialName("fix_unix_ms") val fixUnixMillis: Long,
)
