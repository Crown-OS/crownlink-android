package com.crownos.link.ui.screens.device

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crownos.link.files.FilePusher
import com.crownos.link.files.FileReceiver
import com.crownos.link.files.IncomingTransfer
import com.crownos.link.files.OutgoingTransfer
import com.crownos.link.files.ReceivedFile
import com.crownos.link.media.CodecProbe
import com.crownos.link.media.MediaStream
import com.crownos.link.media.MediaStreams
import com.crownos.link.media.RemoteDisplayActivity
import com.crownos.link.media.StreamLimits
import com.crownos.link.permissions.PermissionChanges
import com.crownos.link.protocol.BatteryDocument
import com.crownos.link.protocol.Direction
import com.crownos.link.protocol.Edge
import com.crownos.link.protocol.Feature
import com.crownos.link.protocol.FeatureRequest
import com.crownos.link.protocol.HotspotDocument
import com.crownos.link.protocol.MediaSessionDocument
import com.crownos.link.protocol.PeerCommand
import com.crownos.link.protocol.VolumeDocument
import com.crownos.link.protocol.Topic
import com.crownos.link.protocol.decodeDocument
import com.crownos.link.runtime.DeviceRepository
import com.crownos.link.runtime.FeatureFailure
import com.crownos.link.runtime.LltsRuntime
import com.crownos.link.runtime.PeerDevice
import com.crownos.link.settings.AppPreferences
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import com.crownos.link.util.ScreenGeometry
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.JsonElement

private const val STOP_TIMEOUT_MILLIS = 5_000L

@HiltViewModel(assistedFactory = DeviceViewModel.Factory::class)
class DeviceViewModel @AssistedInject constructor(
    @Assisted val deviceId: String,
    @ApplicationContext private val context: Context,
    private val repository: DeviceRepository,
    private val runtime: LltsRuntime,
    private val screen: ScreenGeometry,
    private val files: FileReceiver,
    private val pusher: FilePusher,
    private val preferences: AppPreferences,
    private val permissionChanges: PermissionChanges,
    mediaStreams: MediaStreams,
) : ViewModel() {
    val computerEdge: StateFlow<Edge?> = preferences.computerEdges
        .map { it[deviceId] }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), preferences.computerEdges.value[deviceId])

    fun setComputerEdge(edge: Edge) = preferences.setComputerEdge(deviceId, edge)

    val transfer: StateFlow<IncomingTransfer?> = files.current
        .map { it?.takeIf { transfer -> transfer.peer == deviceId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val receiving = files.receiving
        .map { all -> all.values.filter { it.peer == deviceId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun cancelReceipt(transfer: IncomingTransfer) = files.cancel(transfer)
    fun cancelSend(transfer: OutgoingTransfer) = pusher.cancel(transfer)

    val receivedFiles: StateFlow<List<ReceivedFile>> = files.recent
        .map { all -> all.filter { it.peer == deviceId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun dismissTransferFailure() = files.dismissFailure()

    val outgoing: StateFlow<OutgoingTransfer?> = pusher.current
        .map { it?.takeIf { transfer -> transfer.peer == deviceId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    fun sendDocuments(documents: List<Uri>) {
        pusher.sendDocuments(deviceId, documents)
    }

    fun dismissSendFailure() = pusher.dismissFailure()

    val streams: StateFlow<List<MediaStream>> = mediaStreams.streams
        .map { all -> all.values.filter { it.peer == deviceId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), mediaStreams.forPeer(deviceId))

    fun shareScreen(allowControl: Boolean) = runtime.startFeature(
        deviceId,
        FeatureRequest.Mirror(Direction.ToPeer, StreamLimits.forScreen(screen.size, CodecProbe::encodesSize), allowControl),
    )

    fun viewScreen() = runtime.startFeature(deviceId, FeatureRequest.Mirror(Direction.FromPeer, StreamLimits.forViewing, remoteInput = true))

    fun listen() = runtime.startFeature(deviceId, FeatureRequest.Mic)

    fun open(stream: MediaStream) = context.startActivity(RemoteDisplayActivity.intent(context, stream).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    val device: StateFlow<PeerDevice?> = repository.device(deviceId).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        repository.devices.value.firstOrNull { it.id == deviceId },
    )

    val states: StateFlow<Map<Topic, JsonElement>> = repository.remoteStates
        .map { it[deviceId].orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val failures: Flow<FeatureFailure> = repository.featureFailures.filter { it.peer == deviceId }

    fun battery(states: Map<Topic, JsonElement>): BatteryDocument? =
        BatteryDocument.serializer().decodeDocument(states[Topic.Battery])

    fun media(states: Map<Topic, JsonElement>): MediaSessionDocument? =
        MediaSessionDocument.serializer().decodeDocument(states[Topic.MediaSession])

    fun volume(states: Map<Topic, JsonElement>): VolumeDocument? =
        VolumeDocument.serializer().decodeDocument(states[Topic.Volume])

    fun hotspot(states: Map<Topic, JsonElement>): HotspotDocument? =
        HotspotDocument.serializer().decodeDocument(states[Topic.Hotspot])

    fun send(command: PeerCommand) = runtime.sendCommand(deviceId, command.toJson())

    fun setFeature(feature: Feature, enabled: Boolean) = runtime.setFeature(deviceId, feature, enabled)

    fun permissionsChanged() = permissionChanges.changed()

    fun startFeature(request: FeatureRequest) = runtime.startFeature(deviceId, request)

    fun stopFeature(feature: Feature) = runtime.stopFeature(deviceId, feature)

    fun forget() {
        runtime.forget(deviceId)
        preferences.forgetComputer(deviceId)
    }

    @AssistedFactory
    interface Factory {
        fun create(deviceId: String): DeviceViewModel
    }
}
