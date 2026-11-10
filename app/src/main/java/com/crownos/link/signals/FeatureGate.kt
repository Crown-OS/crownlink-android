package com.crownos.link.signals

import com.crownos.link.protocol.Feature
import com.crownos.link.runtime.DeviceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Which features each connected peer shares with this phone right now: enabled here and granted there. */
@Singleton
class FeatureGate @Inject constructor(private val devices: DeviceRepository) {
    val shared: Flow<Map<String, Set<Feature>>> = devices.devices
        .map { list -> list.filter { it.connected }.associate { it.id to it.available } }
        .distinctUntilChanged()

    fun allowed(peer: String, feature: Feature): Boolean =
        devices.devices.value.any { it.id == peer && it.connected && feature in it.available }

    fun peersSharing(feature: Feature): List<String> =
        devices.devices.value.filter { it.connected && feature in it.available }.map { it.id }

    fun name(peer: String): String? = devices.devices.value.firstOrNull { it.id == peer }?.name
}
