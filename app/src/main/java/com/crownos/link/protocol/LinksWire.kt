package com.crownos.link.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OpenUri(val uri: String)

@Serializable
data class LiveActivityAction(
    @SerialName("activity_id") val activityId: String,
    @SerialName("action_id") val actionId: String,
)
