package com.crownos.link.links

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import com.crownos.link.llts.LltsEvent
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.Signals
import com.crownos.link.service.ServiceNotifications
import com.crownos.link.signals.FeatureGate
import com.crownos.link.signals.SignalHandler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "OpenUriHandler"
private const val FIRST_LINK_NOTIFICATION_ID = 1_000
private const val LINK_NOTIFICATION_IDS = 64

/** A computer asked to open a link here: the user opens it from a notification, never automatically. */
@Singleton
class OpenUriHandler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gate: FeatureGate,
) : SignalHandler {
    private val next = AtomicInteger()

    override val kinds = setOf(Signals.OpenUri.kind)

    override fun feature(signal: LltsEvent.Signal) = Feature.Links

    override suspend fun handle(signal: LltsEvent.Signal) {
        val uri = Signals.OpenUri.decode(signal.body)?.uri?.let(UriCheck::check)
        if (uri == null) {
            Log.w(TAG, "refused a link that is not allowed")
            return
        }
        val id = FIRST_LINK_NOTIFICATION_ID + next.getAndIncrement() % LINK_NOTIFICATION_IDS
        val open = PendingIntent.getActivity(
            context,
            id,
            Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val computer = gate.name(signal.peer) ?: "your computer"
        val notification = NotificationCompat.Builder(context, ServiceNotifications.ALERT_CHANNEL)
            .setSmallIcon(ServiceNotifications.smallIcon)
            .setContentTitle("Open a link from $computer?")
            .setContentText(uri)
            .setStyle(NotificationCompat.BigTextStyle().bigText(uri))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Open", open)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
    }
}
