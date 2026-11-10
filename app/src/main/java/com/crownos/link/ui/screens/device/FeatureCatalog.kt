package com.crownos.link.ui.screens.device

import com.crownos.link.protocol.Feature
import com.crownos.link.ui.kit.CrownIcons

data class FeatureInfo(val title: String, val description: String, val icon: Int)

val Feature.info: FeatureInfo
    get() = when (this) {
        Feature.Mirror -> FeatureInfo("Screen sharing", "Show either screen on the other device", CrownIcons.ScreenShare)
        Feature.Camera -> FeatureInfo("Webcam", "Use this phone's camera as a webcam", CrownIcons.Webcam)
        Feature.Mic -> FeatureInfo("Microphone", "Use this phone as a microphone", CrownIcons.Mic)
        Feature.Monitor -> FeatureInfo("Second display", "Extend the computer's desktop onto this screen", CrownIcons.Monitor)
        Feature.Unicursor -> FeatureInfo("Shared cursor", "One pointer and keyboard across both screens", CrownIcons.MousePointer2)
        Feature.Calls -> FeatureInfo("Calls", "Answer and place phone calls from the computer", CrownIcons.Phone)
        Feature.Clipboard -> FeatureInfo("Clipboard", "Copy on one device, paste on the other", CrownIcons.Clipboard)
        Feature.Notifications -> FeatureInfo("Notifications", "Show and reply to this phone's notifications", CrownIcons.Bell)
        Feature.Battery -> FeatureInfo("Battery", "Share battery levels both ways", CrownIcons.BatteryFull)
        Feature.Hotspot -> FeatureInfo("Hotspot", "Turn the hotspot on and off remotely", CrownIcons.RadioTower)
        Feature.Files -> FeatureInfo("Files", "Receive files sent from the computer", CrownIcons.FileDown)
        Feature.Messages -> FeatureInfo("Messages", "Read and send this phone's text messages on the computer", CrownIcons.MessageSquareText)
        Feature.CallHistory -> FeatureInfo("Call history", "Show recent calls and voicemail on the computer", CrownIcons.History)
        Feature.Contacts -> FeatureInfo("Contacts", "Use this phone's contacts on the computer", CrownIcons.Contact)
        Feature.Capture -> FeatureInfo("Insert from phone", "Take photos, scans and sketches for the computer", CrownIcons.Camera)
        Feature.DragDrop -> FeatureInfo("Drag and drop", "Drag files and text across the shared cursor", CrownIcons.HandGrab)
        Feature.Cast -> FeatureInfo("Cast an app", "Show one app of this phone on the computer", CrownIcons.Cast)
        Feature.AudioHandoff -> FeatureInfo("Audio handoff", "Move audio and earbuds between the devices", CrownIcons.Headphones)
        Feature.Focus -> FeatureInfo("Focus", "Keep Do Not Disturb the same on both devices", CrownIcons.MoonStar)
        Feature.LiveActivities -> FeatureInfo("Live activities", "Show timers, rides and progress on the computer", CrownIcons.Activity)
        Feature.WifiSharing -> FeatureInfo("Wi-Fi sharing", "Share saved Wi-Fi passwords both ways", CrownIcons.Wifi)
        Feature.FindMy -> FeatureInfo("Find my", "Ring and locate the devices from each other", CrownIcons.MapPin)
        Feature.Links -> FeatureInfo("Links", "Open phone numbers and links on the other device", CrownIcons.ExternalLink)
    }
