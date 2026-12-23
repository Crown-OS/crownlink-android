package com.crownos.link.share

import android.content.pm.ShortcutManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crownos.link.protocol.DeviceClass
import com.crownos.link.service.ConnectionService
import com.crownos.link.settings.AppPreferences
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
import javax.inject.Inject

@AndroidEntryPoint
class SendToDeviceActivity : ComponentActivity() {
    @Inject lateinit var preferences: AppPreferences
    private val model by viewModels<SendToDeviceViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model.receive(intent, allowDirect = savedInstanceState == null)
        ConnectionService.appOpened(this)
        setContent {
            val themeMode by preferences.themeMode.collectAsStateWithLifecycle()
            val accent by preferences.accent.collectAsStateWithLifecycle()
            CrownTheme(themeMode, accent) {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when (val status = model.status) {
                            ShareStatus.Choosing -> DevicePicker()
                            is ShareStatus.Preparing -> CrownCallout("Preparing to send to ${status.name}…", Tone.Accent)
                            is ShareStatus.Failed -> CrownCallout("Couldn’t send", Tone.Warning, body = status.message)
                            is ShareStatus.Queued -> LaunchedEffect(status) {
                                runCatching { getSystemService(ShortcutManager::class.java)?.reportShortcutUsed(status.target.shortcutId) }
                                Toast.makeText(this@SendToDeviceActivity, "Sending to ${status.target.name}", Toast.LENGTH_SHORT).show()
                                finish()
                            }
                        }
                        if (model.status !is ShareStatus.Queued) {
                            CrownButton(if (model.status is ShareStatus.Failed) "Done" else "Cancel", ::finish, variant = ButtonVariant.Secondary)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun DevicePicker() {
        val targets by model.targets.collectAsStateWithLifecycle()
        if (targets.isEmpty()) {
            CrownCallout("No devices available", Tone.Neutral, body = "Connect a device and turn on Files in CrownLink.")
        } else {
            SettingsCardTitled("Connected devices") {
                targets.forEachIndexed { index, target ->
                    if (index > 0) SettingsDivider()
                    SettingRow(
                        target.label,
                        icon = if (target.deviceClass == DeviceClass.Computer) CrownIcons.Laptop else CrownIcons.TabletSmartphone,
                        onClick = { model.send(target) },
                        showChevron = false,
                    )
                }
            }
        }
    }
}
