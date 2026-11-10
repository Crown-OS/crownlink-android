package com.crownos.link.ui.screens.device

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.crownos.link.permissions.AppPermission
import com.crownos.link.protocol.Feature
import com.crownos.link.ui.kit.ButtonSize
import com.crownos.link.ui.kit.CrownButton
import com.crownos.link.ui.kit.CrownCallout
import com.crownos.link.ui.kit.Tone
import com.crownos.link.ui.layout.SettingRow
import com.crownos.link.ui.layout.SettingsCard
import com.crownos.link.util.Permissions

private const val RESTRICTED_SETTINGS_HINT =
    "Allow it in App info. If Android says the setting is restricted, open App info, tap ⋮, choose " +
        "\"Allow restricted settings\", then allow the permission."

/** Turns features on and off, asking for the runtime permissions a personal feature needs as it is turned on. */
class FeatureToggle(val toggle: (Feature, Boolean) -> Unit, val blocked: Feature?, val dismiss: () -> Unit)

@Composable
fun rememberFeatureToggle(onToggle: (Feature, Boolean) -> Unit, onPermissionsAnswered: () -> Unit): FeatureToggle {
    val context = LocalContext.current
    var requested by remember { mutableStateOf<Feature?>(null) }
    var blocked by remember { mutableStateOf<Feature?>(null) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.any { !it }) blocked = requested
        requested = null
        onPermissionsAnswered()
    }
    return FeatureToggle(
        toggle = { feature, enabled ->
            onToggle(feature, enabled)
            val missing = AppPermission.neededBy(feature).filterNot { Permissions.granted(context, it) }
            if (enabled && missing.isNotEmpty()) {
                requested = feature
                request.launch(missing.toTypedArray())
            }
            if (!enabled && blocked == feature) blocked = null
        },
        blocked = blocked,
        dismiss = { blocked = null },
    )
}

@Composable
fun FeaturePermissionHint(feature: Feature, onDismiss: () -> Unit) {
    val context = LocalContext.current
    CrownCallout("${feature.info.title} needs a permission", Tone.Warning, body = RESTRICTED_SETTINGS_HINT)
    SettingsCard {
        SettingRow("App info", description = "Allow the permission for CrownLink", icon = feature.info.icon) {
            CrownButton("Open", { openAppInfo(context); onDismiss() }, size = ButtonSize.Small)
        }
    }
}

private fun openAppInfo(context: Context) = context.startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
)
