package com.crownos.link.protocol

enum class Feature {
    Mirror, Camera, Mic, Monitor, Unicursor, Calls, Clipboard, Notifications, Battery, Hotspot, Files,
    Messages, CallHistory, Contacts, Capture, DragDrop, Cast, AudioHandoff, Focus, LiveActivities, WifiSharing, FindMy, Links;

    /** The bit index messages such as `FetchBlobV1` name a feature by. */
    val bit: Int get() = ordinal

    companion object {
        fun fromBit(bit: Int): Feature? = entries.getOrNull(bit)
    }
}

object FeatureSets {
    /** Features that expose personal data, credentials or location; never on by default. */
    val PERSONAL: Set<Feature> = setOf(Feature.Messages, Feature.CallHistory, Feature.Contacts, Feature.WifiSharing, Feature.FindMy, Feature.Links)
}

enum class DeviceClass { Phone, Tablet, Watch, Computer }

enum class Topic { DeviceInfo, Battery, MediaSession, CallState, Notifications, Clipboard, Volume, Hotspot, Focus, LiveActivities, AudioRoutes }

enum class Direction { ToPeer, FromPeer }

enum class Edge {
    Left, Right, Top, Bottom;

    val facing: Edge
        get() = when (this) {
            Left -> Right
            Right -> Left
            Top -> Bottom
            Bottom -> Top
        }
}

enum class CameraLens { Back, Front }

enum class VideoCodec(val mime: String) {
    Hevc("video/hevc"),
    H264("video/avc"),
    Av1("video/av01"),
}

enum class FeatureState { Disabled, Enabled, Active }

enum class MediaRole { Encoder, Decoder }

inline fun <reified E : Enum<E>> enumByName(name: String?): E? = enumValues<E>().firstOrNull { it.name == name }
