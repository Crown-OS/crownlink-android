package com.crownos.link.share

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.util.Log
import com.crownos.link.MainActivity
import com.crownos.link.R
import com.crownos.link.di.ApplicationScope
import com.crownos.link.protocol.DeviceClass
import com.crownos.link.protocol.Feature
import com.crownos.link.runtime.DeviceRepository
import com.crownos.link.runtime.PeerDevice
import com.crownos.link.service.ServiceFeature
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val PREFIX = "send-device-"
private const val CATEGORY = "com.crownos.link.category.SEND_TO_DEVICE"

data class ShareTarget(val peer: String, val name: String, val deviceClass: DeviceClass, val shortcutId: String) {
    val label get() = "Send to $name"
}

// Only an opaque ID issued for a live connection can skip the picker in the exported activity.
internal fun shareTargets(devices: List<PeerDevice>, previous: List<ShareTarget>): List<ShareTarget> {
    val eligible = devices.filter { it.connected && it.allows(Feature.Files) }
    val names = eligible.associate { device ->
        device.id to device.name.filterNot(Char::isISOControl).trim().ifEmpty { device.deviceClass.name }
            .replaceFirstChar { it.titlecase() }
    }
    return eligible.map { device ->
        val name = names.getValue(device.id)
        val label = if (names.values.count { it == name } > 1) "$name (${device.id.takeLast(6)})" else name
        val id = previous.firstOrNull { it.peer == device.id }?.shortcutId ?: PREFIX + UUID.randomUUID()
        ShareTarget(device.id, label, device.deviceClass, id)
    }
}

@Singleton
class ShareTargets @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val devices: DeviceRepository,
    @ApplicationScope applicationScope: CoroutineScope,
) : ServiceFeature {
    private val current = MutableStateFlow<List<ShareTarget>>(emptyList())
    val targets = current.asStateFlow()
    private var observer: Job? = null

    init {
        applicationScope.launch(Dispatchers.IO) {
            current.collectLatest { list ->
                try {
                    while (!publishTargets(context, list)) delay(60_000)
                } catch (error: RuntimeException) {
                    Log.w("ShareTargets", "Could not update Direct Share", error)
                }
            }
        }
    }

    override fun start(scope: CoroutineScope) {
        observer?.cancel()
        observer = scope.launch {
            devices.devices.collect { current.value = shareTargets(it, current.value) }
        }
    }

    override fun stop() {
        observer?.cancel()
        current.value = emptyList()
    }
}

internal fun publishTargets(context: Context, targets: List<ShareTarget>): Boolean {
    val manager = context.getSystemService(ShortcutManager::class.java) ?: return true
    val shortcuts = targets.take(manager.maxShortcutCountPerActivity).mapIndexed { rank, target ->
        ShortcutInfo.Builder(context, target.shortcutId)
            .setActivity(ComponentName(context, MainActivity::class.java))
            .setIntent(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
            .setShortLabel(target.label)
            .setIcon(Icon.createWithResource(context, R.drawable.ic_share_device))
            .setCategories(setOf(CATEGORY))
            .setRank(rank)
            .build()
    }
    val stale = manager.dynamicShortcuts.map { it.id }.filter { id ->
        id.startsWith(PREFIX) && shortcuts.none { it.id == id }
    }
    if (stale.isNotEmpty()) manager.removeDynamicShortcuts(stale)
    return shortcuts.isEmpty() || manager.addDynamicShortcuts(shortcuts)
}
