package com.crownos.link.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `address` is `"<ip>:<port>"` exactly as the computer's ffsp listener bound it. */
@Serializable
data class FileListening(@SerialName("ffsp_transfer_id") val ffspTransferId: Long, val address: String)

/** `name` is a basename. */
@Serializable
data class FilePush(@SerialName("ffsp_transfer_id") val ffspTransferId: Long, val name: String, val len: Long)

/** `address` is an uppercase `AA:BB:CC:DD:EE:FF` Bluetooth address. */
@Serializable
data class TakeHeadset(val address: String)

@Serializable
data class ReleaseHeadset(val address: String)
