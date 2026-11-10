package com.crownos.link.links

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.OpenUri
import com.crownos.link.protocol.Signals
import com.crownos.link.runtime.DeviceRepository
import com.crownos.link.runtime.PeerDevice
import com.crownos.link.runtime.SignalOutcome
import com.crownos.link.settings.AppPreferences
import com.crownos.link.signals.SignalSender
import com.crownos.link.ui.kit.ButtonVariant
import com.crownos.link.ui.kit.CrownButton
import com.crownos.link.ui.kit.CrownCallout
import com.crownos.link.ui.kit.CrownIcons
import com.crownos.link.ui.kit.Tone
import com.crownos.link.ui.layout.SettingRow
import com.crownos.link.ui.layout.SettingsCardTitled
import com.crownos.link.ui.layout.SettingsDivider
import com.crownos.link.ui.theme.CrownTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * "Open on computer" from the share sheet and the text-selection menu: sends a link, a phone
 * number (as `tel:`) or a bare web address to a connected computer that shares Links.
 */
@AndroidEntryPoint
class OpenOnComputerActivity : ComponentActivity() {
    @Inject lateinit var devices: DeviceRepository
    @Inject lateinit var sender: SignalSender
    @Inject lateinit var preferences: AppPreferences

    private sealed interface Status {
        data object Choosing : Status
        data class Sent(val computer: String) : Status
        data class Failed(val message: String) : Status
    }

    private var status by mutableStateOf<Status>(Status.Choosing)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = sharedText(intent)?.let(UriCheck::fromSharedText)
        val computers = devices.devices.value.filter { it.connected && Feature.Links in it.available }
        when {
            uri == null -> status = Status.Failed("This isn't a link, phone number or web address a computer can open.")
            computers.isEmpty() -> status = Status.Failed("No connected computer has Links turned on. Turn it on for your computer in CrownLink.")
            computers.size == 1 -> open(computers.single(), uri)
        }
        setContent {
            val themeMode by preferences.themeMode.collectAsStateWithLifecycle()
            val accent by preferences.accent.collectAsStateWithLifecycle()
            CrownTheme(themeMode, accent) {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Content(uri, computers)
                    }
                }
            }
        }
    }

    @Composable
    private fun Content(uri: String?, computers: List<PeerDevice>) {
        when (val current = status) {
            Status.Choosing -> if (uri != null) {
                SettingsCardTitled("Open on which computer?") {
                    computers.forEachIndexed { index, computer ->
                        SettingRow(computer.name, description = uri, icon = CrownIcons.Laptop, onClick = { open(computer, uri) })
                        if (index < computers.lastIndex) SettingsDivider()
                    }
                }
            }
            is Status.Sent -> CrownCallout("Opening on ${current.computer}", Tone.Success, body = "Confirm on the computer to open it.")
            is Status.Failed -> CrownCallout("Can't open this on a computer", Tone.Warning, body = current.message)
        }
        CrownButton(if (status == Status.Choosing) "Cancel" else "Done", ::finish, variant = ButtonVariant.Secondary)
    }

    private fun open(computer: PeerDevice, uri: String) {
        lifecycleScope.launch {
            status = when (sender.send(computer.id, Signals.OpenUri, OpenUri(uri))) {
                SignalOutcome.Sent -> Status.Sent(computer.name)
                SignalOutcome.QueueFull, SignalOutcome.Refused, SignalOutcome.TooLarge ->
                    Status.Failed("${computer.name} didn't take the link. Check that it is still connected and has Links turned on.")
            }
        }
    }

    private fun sharedText(intent: Intent?): String? = when (intent?.action) {
        Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        else -> null
    }
}
