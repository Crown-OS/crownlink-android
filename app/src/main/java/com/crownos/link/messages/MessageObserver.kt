package com.crownos.link.messages

import android.Manifest
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.crownos.link.permissions.PermissionChanges
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.MessageChange
import com.crownos.link.protocol.MessageEvent
import com.crownos.link.protocol.Signals
import com.crownos.link.service.ServiceFeature
import com.crownos.link.signals.CountersPublisher
import com.crownos.link.signals.FeatureGate
import com.crownos.link.signals.SignalSender
import com.crownos.link.util.Permissions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "MessageObserver"
private const val DEBOUNCE_MILLIS = 300L
private const val WATCHED_ROWS = 200
private val MMS_SMS: Uri = Uri.parse("content://mms-sms/")

/** What of a message decides whether a peer must hear it changed. */
private data class Fingerprint(val threadId: Long, val dateMillis: Long, val read: Boolean, val box: Int, val status: Int)

/**
 * Turns provider changes into `MessageEventV1`s for every peer sharing Messages, by comparing the
 * newest rows of both tables before and after each settled change.
 */
@Singleton
class MessageObserver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val provider: SmsProvider,
    private val gate: FeatureGate,
    private val sender: SignalSender,
    private val counters: CountersPublisher,
    private val counterSource: MessageCounterSource,
    private val permissions: PermissionChanges,
) : ServiceFeature {
    private val scanning = Mutex()
    private var known: Map<String, Fingerprint>? = null
    private var watching: Job? = null
    private var pending: Job? = null
    private var observer: ContentObserver? = null

    override fun start(scope: CoroutineScope) {
        if (watching != null) return
        watching = scope.launch {
            val wanted = gate.shared.map { shared -> shared.values.any { Feature.Messages in it } }.distinctUntilChanged()
            combine(wanted, permissions.version) { messagesShared, _ -> messagesShared }
                .collect { messagesShared -> if (messagesShared) observe(scope) else unobserve() }
        }
    }

    override fun stop() {
        watching?.cancel()
        watching = null
        unobserve()
    }

    /** Sends a change no provider row stands for yet, such as an MMS the system did not store. */
    suspend fun announce(change: MessageChange) {
        gate.peersSharing(Feature.Messages).forEach { sender.send(it, Signals.MessageEvent, MessageEvent(change)) }
    }

    private fun observe(scope: CoroutineScope) {
        if (observer != null || !Permissions.granted(context, Manifest.permission.READ_SMS)) return
        val watcher = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                pending?.cancel()
                pending = scope.launch(Dispatchers.IO) {
                    delay(DEBOUNCE_MILLIS)
                    rescan()
                }
            }
        }
        observer = watcher
        context.contentResolver.registerContentObserver(MMS_SMS, true, watcher)
        scope.launch(Dispatchers.IO) { rescan() }
    }

    private fun unobserve() {
        observer?.let(context.contentResolver::unregisterContentObserver)
        observer = null
        pending?.cancel()
        known = null
    }

    private suspend fun rescan() = scanning.withLock {
        val rows = try {
            provider.newest(WATCHED_ROWS)
        } catch (denied: SecurityException) {
            Log.w(TAG, "READ_SMS was revoked", denied)
            return@withLock
        }
        val current = rows.associate { it.messageId to Fingerprint(it.threadId, it.dateMillis, it.read, it.box, it.smsStatus) }
        val previous = known
        known = current
        if (previous == null) return@withLock
        changes(previous, current).forEach { announce(it) }
        counterSource.revision.bump()
        counters.changed(Feature.Messages)
    }

    private fun changes(previous: Map<String, Fingerprint>, current: Map<String, Fingerprint>): List<MessageChange> {
        val previousFloor = floor(previous)
        val currentFloor = floor(current)
        val added = current.filter { (id, print) -> id !in previous && print.dateMillis >= previousFloor }
            .keys.mapNotNull { provider.message(it)?.let(MessageChange::Added) }
        val updated = current.filter { (id, print) -> previous[id]?.let { it != print } == true }
            .keys.mapNotNull { provider.message(it)?.let(MessageChange::Updated) }
        val deleted = previous.filter { (id, print) -> id !in current && print.dateMillis >= currentFloor }
            .map { (id, print) -> MessageChange.Deleted(print.threadId, id) }
        return added + updated + deleted
    }

    /** The oldest date a full window still covers; below it, absence means "fell out", not "deleted". */
    private fun floor(window: Map<String, Fingerprint>): Long =
        if (window.size < WATCHED_ROWS) Long.MIN_VALUE else window.values.minOf { it.dateMillis }
}
