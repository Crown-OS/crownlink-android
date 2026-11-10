package com.crownos.link.files

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.crownos.link.service.ServiceNotifications
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private const val CHANNEL = "transfers"
private const val PROGRESS_ID = 6
private const val SEND_PROGRESS_ID = 8
private const val SEND_RESULT_ID = 9
private const val PROGRESS_INTERVAL_MILLIS = 500L
private const val PROGRESS_SCALE = 1000

@Singleton
class TransferNotifications @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private var lastProgress = 0L
    private var lastSendProgress = 0L

    init {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Files", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Files moving between this phone and your computers"
            },
        )
    }

    fun progress(transfer: IncomingTransfer) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastProgress < PROGRESS_INTERVAL_MILLIS && transfer.deliveredBytes < transfer.totalBytes) return
        lastProgress = now
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(ServiceNotifications.smallIcon)
            .setContentTitle("Receiving ${transfer.fileName ?: "a file"}")
            .setContentText("From ${transfer.peerName}")
            .setProgress(PROGRESS_SCALE, (transfer.fraction * PROGRESS_SCALE).toInt(), transfer.totalBytes <= 0)
            .setOngoing(true)
            .setSilent(true)
            .build()
        manager.notify(PROGRESS_ID, notification)
    }

    fun clearProgress() = manager.cancel(PROGRESS_ID)

    fun received(peerName: String, file: ReceivedFile) {
        val open = Intent(Intent.ACTION_VIEW)
            .setDataAndType(file.uri, DownloadsPublisher.mimeOf(file.name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val pending = PendingIntent.getActivity(context, file.uri.hashCode(), open, PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(ServiceNotifications.smallIcon)
            .setContentTitle(file.name)
            .setContentText("Received from $peerName · saved to Downloads")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        manager.notify(file.uri.hashCode(), notification)
    }

    fun failed(reason: String) {
        clearProgress()
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(ServiceNotifications.smallIcon)
            .setContentTitle("A file did not arrive")
            .setContentText(reason)
            .setAutoCancel(true)
            .build()
        manager.notify(PROGRESS_ID + 1, notification)
    }

    fun sending(transfer: OutgoingTransfer) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSendProgress < PROGRESS_INTERVAL_MILLIS && transfer.deliveredBytes < transfer.totalBytes) return
        lastSendProgress = now
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(ServiceNotifications.smallIcon)
            .setContentTitle("Sending ${transfer.fileName}")
            .setContentText(if (transfer.waiting) "Waiting for ${transfer.peerName} to accept" else "To ${transfer.peerName}")
            .setProgress(PROGRESS_SCALE, (transfer.fraction * PROGRESS_SCALE).toInt(), transfer.waiting)
            .setOngoing(true)
            .setSilent(true)
            .build()
        manager.notify(SEND_PROGRESS_ID, notification)
    }

    fun sent(transfer: OutgoingTransfer) = result(transfer.fileName, "Sent to ${transfer.peerName}")

    fun sendFailed(transfer: OutgoingTransfer, reason: String) = result("${transfer.fileName} was not sent", reason)

    private fun result(title: String, text: String) {
        manager.cancel(SEND_PROGRESS_ID)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(ServiceNotifications.smallIcon)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        manager.notify(SEND_RESULT_ID, notification)
    }
}
