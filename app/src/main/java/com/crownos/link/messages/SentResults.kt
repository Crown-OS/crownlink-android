package com.crownos.link.messages

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

private const val SENT_TIMEOUT_MILLIS = 60_000L

/**
 * Waits for the `sentIntent` results of one send: `true` once every part reported
 * `RESULT_OK`, `false` on the first failure or when the radio never answers.
 */
suspend fun awaitSent(context: Context, parts: Int, send: (List<PendingIntent>) -> Unit): Boolean {
    val action = "${context.packageName}.SENT.${UUID.randomUUID()}"
    val outcome = CompletableDeferred<Boolean>()
    var remaining = parts
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (resultCode != Activity.RESULT_OK) {
                outcome.complete(false)
            } else if (--remaining == 0) {
                outcome.complete(true)
            }
        }
    }
    ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
    return try {
        val intents = List(parts) { index ->
            PendingIntent.getBroadcast(context, index, Intent(action).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
        }
        send(intents)
        withTimeoutOrNull(SENT_TIMEOUT_MILLIS) { outcome.await() } ?: false
    } finally {
        context.unregisterReceiver(receiver)
    }
}
