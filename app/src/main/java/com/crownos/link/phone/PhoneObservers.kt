package com.crownos.link.phone

import android.Manifest
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import com.crownos.link.permissions.PermissionChanges
import com.crownos.link.protocol.Feature
import com.crownos.link.service.ServiceFeature
import com.crownos.link.signals.CountersPublisher
import com.crownos.link.signals.FeatureGate
import com.crownos.link.util.Permissions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Watches the call log and contacts while a peer shares them, so revisions move on and fresh
 * counters reach every such peer.
 */
@Singleton
class PhoneObservers @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gate: FeatureGate,
    private val counters: CountersPublisher,
    private val calls: CallCounterSource,
    private val contacts: ContactCounterSource,
    private val permissions: PermissionChanges,
) : ServiceFeature {
    private inner class Watch(val feature: Feature, val uri: Uri, val permission: String, val onChange: () -> Unit) {
        var observer: ContentObserver? = null

        fun update(wanted: Boolean) {
            val active = observer
            when {
                wanted && active == null && Permissions.granted(context, permission) -> {
                    val created = object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            onChange()
                            counters.changed(feature)
                        }
                    }
                    context.contentResolver.registerContentObserver(uri, true, created)
                    observer = created
                }
                !wanted && active != null -> {
                    context.contentResolver.unregisterContentObserver(active)
                    observer = null
                }
            }
        }
    }

    private val watches = listOf(
        Watch(Feature.CallHistory, CallLog.Calls.CONTENT_URI, Manifest.permission.READ_CALL_LOG) {
            calls.callLogRevision.bump()
            calls.voicemailRevision.bump()
        },
        Watch(Feature.Contacts, ContactsContract.Contacts.CONTENT_URI, Manifest.permission.READ_CONTACTS) {
            contacts.revision.bump()
        },
    )
    private var job: Job? = null

    override fun start(scope: CoroutineScope) {
        if (job != null) return
        job = scope.launch {
            val wanted = gate.shared.map { shared -> watches.map { watch -> shared.values.any { watch.feature in it } } }.distinctUntilChanged()
            combine(wanted, permissions.version) { shared, _ -> shared }
                .collect { wanted -> watches.zip(wanted).forEach { (watch, on) -> watch.update(on) } }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
        watches.forEach { it.update(false) }
    }
}
