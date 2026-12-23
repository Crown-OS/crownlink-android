package com.crownos.link.service

import com.crownos.link.commands.PeerCommandHandler
import com.crownos.link.commands.RemoteCommandDispatcher
import com.crownos.link.files.FilePusher
import com.crownos.link.files.FileReceiver
import com.crownos.link.input.InputRouter
import com.crownos.link.links.OpenUriHandler
import com.crownos.link.media.MediaSessionRouter
import com.crownos.link.messages.MessageCounterSource
import com.crownos.link.messages.MessageObserver
import com.crownos.link.messages.MessagesRequestHandler
import com.crownos.link.phone.CallCounterSource
import com.crownos.link.phone.ContactCounterSource
import com.crownos.link.phone.PhoneObservers
import com.crownos.link.phone.PhoneRequestHandler
import com.crownos.link.privileged.PrivilegedWiring
import com.crownos.link.share.ShareTargets
import com.crownos.link.signals.BlobRequestHandler
import com.crownos.link.signals.CounterSource
import com.crownos.link.signals.CountersPublisher
import com.crownos.link.signals.SignalDispatcher
import com.crownos.link.signals.SignalHandler
import com.crownos.link.state.BatteryPublisher
import com.crownos.link.state.CallBridge
import com.crownos.link.state.ClipboardBridge
import com.crownos.link.state.HotspotBridge
import com.crownos.link.state.MediaSessionBridge
import com.crownos.link.state.VolumeBridge
import com.crownos.link.unicursor.CursorHandoff
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class ServiceFeatureBindings {
    @Binds @IntoSet abstract fun battery(feature: BatteryPublisher): ServiceFeature
    @Binds @IntoSet abstract fun volume(feature: VolumeBridge): ServiceFeature
    @Binds @IntoSet abstract fun media(feature: MediaSessionBridge): ServiceFeature
    @Binds @IntoSet abstract fun calls(feature: CallBridge): ServiceFeature
    @Binds @IntoSet abstract fun clipboard(feature: ClipboardBridge): ServiceFeature
    @Binds @IntoSet abstract fun hotspot(feature: HotspotBridge): ServiceFeature
    @Binds @IntoSet abstract fun commands(feature: RemoteCommandDispatcher): ServiceFeature
    @Binds @IntoSet abstract fun input(feature: InputRouter): ServiceFeature
    @Binds @IntoSet abstract fun privileged(feature: PrivilegedWiring): ServiceFeature
    @Binds @IntoSet abstract fun mediaStreams(feature: MediaSessionRouter): ServiceFeature
    @Binds @IntoSet abstract fun files(feature: FileReceiver): ServiceFeature
    @Binds @IntoSet abstract fun shareTargets(feature: ShareTargets): ServiceFeature
    @Binds @IntoSet abstract fun deviceLanes(feature: DeviceLanes): ServiceFeature
    @Binds @IntoSet abstract fun cursorHandoff(feature: CursorHandoff): ServiceFeature
    @Binds @IntoSet abstract fun unicursorCommands(handler: InputRouter): PeerCommandHandler
    @Binds @IntoSet abstract fun fileCommands(handler: FileReceiver): PeerCommandHandler
    @Binds @IntoSet abstract fun signals(feature: SignalDispatcher): ServiceFeature
    @Binds @IntoSet abstract fun counters(feature: CountersPublisher): ServiceFeature
    @Binds @IntoSet abstract fun messageObserver(feature: MessageObserver): ServiceFeature
    @Binds @IntoSet abstract fun phoneObservers(feature: PhoneObservers): ServiceFeature
    @Binds @IntoSet abstract fun messageRequests(handler: MessagesRequestHandler): SignalHandler
    @Binds @IntoSet abstract fun phoneRequests(handler: PhoneRequestHandler): SignalHandler
    @Binds @IntoSet abstract fun links(handler: OpenUriHandler): SignalHandler
    @Binds @IntoSet abstract fun blobRequests(handler: BlobRequestHandler): SignalHandler
    @Binds @IntoSet abstract fun filePushes(handler: FilePusher): SignalHandler
    @Binds @IntoSet abstract fun messageCounters(source: MessageCounterSource): CounterSource
    @Binds @IntoSet abstract fun callCounters(source: CallCounterSource): CounterSource
    @Binds @IntoSet abstract fun contactCounters(source: ContactCounterSource): CounterSource
}
