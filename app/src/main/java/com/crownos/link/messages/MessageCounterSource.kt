package com.crownos.link.messages

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.MessageCapabilities
import com.crownos.link.protocol.MessageCounters
import com.crownos.link.protocol.Signals
import com.crownos.link.signals.CounterSource
import com.crownos.link.signals.Counted
import com.crownos.link.signals.Revision
import com.crownos.link.util.Permissions
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MessageCounterSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val provider: SmsProvider,
) : CounterSource {
    override val feature get() = Feature.Messages

    val revision = Revision()

    override fun read(): Counted<MessageCounters>? {
        if (!Permissions.granted(context, Manifest.permission.READ_SMS)) return null
        val counters = MessageCounters(revision.current, provider.unreadCount(), capabilities(), mmsMaxBytes())
        return Counted(Signals.MessageCounters, counters)
    }

    /**
     * MMS attachments need the blob lane, which this build does not have, so `SEND_MMS` stays
     * off; marking read is only reliable for the default SMS app.
     */
    private fun capabilities(): MessageCapabilities {
        var capabilities = MessageCapabilities.NONE
        val telephony = context.packageManager.hasSystemFeature(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) PackageManager.FEATURE_TELEPHONY_MESSAGING else PackageManager.FEATURE_TELEPHONY,
        )
        if (telephony && Permissions.granted(context, Manifest.permission.SEND_SMS)) capabilities += MessageCapabilities.SEND_SMS
        if (context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true) capabilities += MessageCapabilities.MARK_READ
        return capabilities
    }

    private fun mmsMaxBytes(): Long = runCatching {
        context.getSystemService(SmsManager::class.java)?.carrierConfigValues?.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE)?.toLong()
    }.getOrNull()?.coerceAtLeast(0) ?: 0
}
