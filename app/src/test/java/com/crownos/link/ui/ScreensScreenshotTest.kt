package com.crownos.link.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.crownos.link.protocol.BatteryDocument
import com.crownos.link.protocol.DeviceClass
import com.crownos.link.media.MediaStream
import com.crownos.link.protocol.CameraLens
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.FeatureRequest
import com.crownos.link.protocol.MediaRole
import com.crownos.link.protocol.VideoLimits
import com.crownos.link.ui.screens.device.StreamingCard
import com.crownos.link.protocol.HotspotDocument
import com.crownos.link.protocol.MediaSessionDocument
import com.crownos.link.protocol.VolumeDocument
import com.crownos.link.ui.kit.CrownIcons
import com.crownos.link.ui.layout.SettingsPage
import com.crownos.link.ui.screens.device.LaptopControlsCard
import com.crownos.link.ui.screens.device.NowPlayingCard
import com.crownos.link.runtime.PairingCodeRequest
import com.crownos.link.runtime.PeerDevice
import com.crownos.link.ui.glass.LocalRootBackdrop
import com.crownos.link.ui.glass.glassSource
import com.crownos.link.ui.glass.rememberGlassBackdrop
import com.crownos.link.ui.layout.LayoutClassProvider
import com.crownos.link.ui.layout.crownWindowBackground
import com.crownos.link.ui.screens.home.HomeScreen
import com.crownos.link.ui.screens.pairing.PairingCodeSheet
import com.crownos.link.ui.theme.CrownAccent
import com.crownos.link.ui.theme.CrownTheme
import com.crownos.link.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w411dp-h1100dp-xxhdpi")
class ScreensScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val devices = listOf(
        PeerDevice("a".repeat(64), "CrownBook", DeviceClass.Computer, true, Feature.entries.toSet(), Feature.entries.toSet(), setOf(Feature.Camera)),
        PeerDevice("b".repeat(64), "Workstation", DeviceClass.Computer, false, Feature.entries.toSet(), emptySet(), emptySet()),
    )

    private fun capture(name: String, mode: ThemeMode, request: PairingCodeRequest?) {
        compose.setContent {
            CrownTheme(mode, CrownAccent.Purple) {
                val backdrop = rememberGlassBackdrop()
                CompositionLocalProvider(LocalRootBackdrop provides backdrop) {
                    LayoutClassProvider {
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize().glassSource(backdrop).crownWindowBackground()) {
                                HomeScreen(devices, { if (it == devices[0].id) BatteryDocument(72, true) else null }) {}
                            }
                            PairingCodeSheet(request) {}
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test
    fun deviceControlsDark() {
        compose.setContent {
            CrownTheme(ThemeMode.Dark, CrownAccent.Purple) {
                LayoutClassProvider {
                    Box(Modifier.fillMaxSize().crownWindowBackground()) {
                        SettingsPage("CrownBook", CrownIcons.Laptop) {
                            StreamingCard(
                                devices[0],
                                listOf(
                                    MediaStream(devices[0].id, Feature.Camera, MediaRole.Encoder, 2, true, 1280, 720, 30, FeatureRequest.Camera(CameraLens.Front, VideoLimits(1280, 720, 30))),
                                    MediaStream(devices[0].id, Feature.Monitor, MediaRole.Decoder, 3, true, 2560, 1600, 60, null),
                                ),
                                {}, {}, {}, {}, {},
                            )
                            NowPlayingCard(MediaSessionDocument("Music", "Midnight City", "M83", 95_000, 243_000, true)) {}
                            LaptopControlsCard("CrownBook", VolumeDocument(40, false), HotspotDocument(true, "Crown 5G"), true) {}
                        }
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/device_controls_dark.png")
    }

    @Test
    fun homeDark() = capture("home_dark", ThemeMode.Dark, null)

    @Test
    fun pairingSheetLight() = capture("pairing_light", ThemeMode.Light, PairingCodeRequest("c".repeat(64), "CrownBook", "042917"))
}
