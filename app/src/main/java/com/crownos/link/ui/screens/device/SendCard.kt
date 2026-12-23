package com.crownos.link.ui.screens.device

import android.content.Context
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.crownos.link.files.OutgoingTransfer
import com.crownos.link.ui.kit.ButtonSize
import com.crownos.link.ui.kit.CrownButton
import com.crownos.link.ui.kit.CrownCallout
import com.crownos.link.ui.kit.CrownIcons
import com.crownos.link.ui.kit.CrownProgressBar
import com.crownos.link.ui.kit.Tone
import com.crownos.link.ui.layout.SettingRow
import com.crownos.link.ui.layout.SettingRowContent
import com.crownos.link.ui.layout.SettingsCardTitled
import com.crownos.link.ui.layout.SettingsDivider

private const val ANY_DOCUMENT = "*/*"

@Composable
fun SendCard(peerName: String, outgoing: OutgoingTransfer?, onSendDocuments: (List<Uri>) -> Unit, onDismissFailure: () -> Unit, onCancel: (OutgoingTransfer) -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onSendDocuments(uris)
    }
    outgoing?.failure?.let {
        CrownCallout("${outgoing.fileName} was not sent", Tone.Warning, body = it)
    }
    SettingsCardTitled("Send to $peerName") {
        if (outgoing != null && outgoing.failure == null) {
            SettingRowContent {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingRow("Sending ${outgoing.fileName}", description = progressText(context, outgoing), icon = CrownIcons.FileUp)
                    CrownProgressBar(outgoing.fraction, Modifier.fillMaxWidth())
                    if (outgoing.transferId != 0L) {
                        CrownButton("Cancel", { onCancel(outgoing) }, size = ButtonSize.Small)
                    }
                }
            }
            SettingsDivider()
        }
        if (outgoing?.failure != null) {
            SettingRow("Clear the error", icon = CrownIcons.X) {
                CrownButton("Dismiss", onDismissFailure, size = ButtonSize.Small)
            }
            SettingsDivider()
        }
        SettingRow("Files", description = "Saved to Downloads on $peerName once it accepts them", icon = CrownIcons.FileUp) {
            CrownButton("Choose", { picker.launch(arrayOf(ANY_DOCUMENT)) }, size = ButtonSize.Small)
        }
    }
}

private fun progressText(context: Context, outgoing: OutgoingTransfer): String {
    if (outgoing.waiting) return "Waiting for ${outgoing.peerName} to accept…"
    if (outgoing.totalBytes <= 0) return "Connecting to ${outgoing.peerName}…"
    val delivered = Formatter.formatShortFileSize(context, outgoing.deliveredBytes)
    val total = Formatter.formatShortFileSize(context, outgoing.totalBytes)
    return "$delivered of $total to ${outgoing.peerName}"
}
