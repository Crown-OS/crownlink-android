package com.crownos.link.share

import android.app.Application
import android.content.pm.ShortcutManager
import com.crownos.link.protocol.DeviceClass
import com.crownos.link.protocol.Feature
import com.crownos.link.runtime.PeerDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ShareTargetsTest {
    private val legion = PeerDevice(
        "peer-111111", "legion", DeviceClass.Computer, true, setOf(Feature.Files), setOf(Feature.Files), emptySet(),
    )

    @Test
    fun onlyConnectedDevicesWithFilesAreListed() {
        val list = listOf(legion, legion.copy(id = "offline", connected = false), legion.copy(id = "disabled", available = emptySet()))
        val target = shareTargets(list, emptyList()).single()
        assertEquals("Send to Legion", target.label)
        assertEquals(legion.id, target.peer)
        assertNotEquals(legion.id, target.shortcutId)
    }

    @Test
    fun matchingNamesAndChangingOrderCannotRedirectAShare() {
        val second = legion.copy(id = "peer-222222")
        val first = shareTargets(listOf(legion, second), emptyList())
        assertNotEquals(first.first().label, first.last().label)
        val reordered = shareTargets(listOf(second, legion), first)
        assertEquals(first.reversed(), reordered)
        val revoked = shareTargets(listOf(legion.copy(available = emptySet()), second), first)
        assertEquals(first.last().shortcutId, revoked.single().shortcutId)
        val restored = shareTargets(listOf(legion), revoked)
        assertNotEquals(first.first().shortcutId, restored.single().shortcutId)
    }

    @Test
    fun directShareIsCappedAndRemovedWhileThePickerKeepsAllDevices() {
        val context = RuntimeEnvironment.getApplication()
        val manager = requireNotNull(context.getSystemService(ShortcutManager::class.java))
        val limit = manager.maxShortcutCountPerActivity
        val all = shareTargets((0..limit).map { legion.copy(id = "id-$it", name = "Device $it") }, emptyList())
        assertEquals(limit + 1, all.size)
        assertTrue(publishTargets(context, all))
        assertEquals(limit, manager.dynamicShortcuts.size)
        val top = manager.dynamicShortcuts.first { it.rank == 0 }
        assertEquals("Send to Device 0", top.shortLabel)
        assertEquals(setOf("com.crownos.link.category.SEND_TO_DEVICE"), top.categories)
        assertTrue(publishTargets(context, emptyList()))
        assertTrue(manager.dynamicShortcuts.isEmpty())
    }
}
