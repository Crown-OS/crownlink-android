package com.crownos.link.protocol

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement

/** One application message kind, by the `MessageType` name llts-android knows it as, with its body's shape. */
class SignalType<T>(val kind: String, val serializer: KSerializer<T>) {
    fun encode(body: T): JsonElement = ProtocolJson.encodeToJsonElement(serializer, body)

    /** `null` when `body` is not this kind's shape. */
    fun decode(body: JsonElement): T? = try {
        ProtocolJson.decodeFromJsonElement(serializer, body)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    override fun toString() = kind
}

/** Every application message that crosses the JSON bridge; blob transfer messages stay in Rust. */
object Signals {
    val OpenUri = SignalType("OpenUriV1", com.crownos.link.protocol.OpenUri.serializer())
    val LiveActivityAction = SignalType("LiveActivityActionV1", com.crownos.link.protocol.LiveActivityAction.serializer())
    val Ring = SignalType("RingV1", com.crownos.link.protocol.Ring.serializer())
    val WifiCredentials = SignalType("WifiCredentialsV1", com.crownos.link.protocol.WifiCredentials.serializer())
    val TakeHeadset = SignalType("TakeHeadsetV1", com.crownos.link.protocol.TakeHeadset.serializer())
    val ReleaseHeadset = SignalType("ReleaseHeadsetV1", com.crownos.link.protocol.ReleaseHeadset.serializer())
    val FileListening = SignalType("FileListeningV1", com.crownos.link.protocol.FileListening.serializer())
    val FilePush = SignalType("FilePushV1", com.crownos.link.protocol.FilePush.serializer())
    val DragEnter = SignalType("DragEnterV1", com.crownos.link.protocol.DragEnter.serializer())
    val DragDrop = SignalType("DragDropV1", com.crownos.link.protocol.DragDrop.serializer())
    val DragCancel = SignalType("DragCancelV1", com.crownos.link.protocol.DragCancel.serializer())
    val RequestFailed = SignalType("RequestFailedV1", com.crownos.link.protocol.RequestFailed.serializer())
    val RequestDone = SignalType("RequestDoneV1", com.crownos.link.protocol.RequestDone.serializer())
    val ListConversations = SignalType("ListConversationsV1", com.crownos.link.protocol.ListConversations.serializer())
    val ConversationPage = SignalType("ConversationPageV1", com.crownos.link.protocol.ConversationPage.serializer())
    val ListMessages = SignalType("ListMessagesV1", com.crownos.link.protocol.ListMessages.serializer())
    val MessagePage = SignalType("MessagePageV1", com.crownos.link.protocol.MessagePage.serializer())
    val SendMessage = SignalType("SendMessageV1", com.crownos.link.protocol.SendMessage.serializer())
    val MarkRead = SignalType("MarkReadV1", com.crownos.link.protocol.MarkRead.serializer())
    val ListCallLog = SignalType("ListCallLogV1", com.crownos.link.protocol.ListCallLog.serializer())
    val CallLogPage = SignalType("CallLogPageV1", com.crownos.link.protocol.CallLogPage.serializer())
    val ListVoicemail = SignalType("ListVoicemailV1", com.crownos.link.protocol.ListVoicemail.serializer())
    val VoicemailPage = SignalType("VoicemailPageV1", com.crownos.link.protocol.VoicemailPage.serializer())
    val ListContacts = SignalType("ListContactsV1", com.crownos.link.protocol.ListContacts.serializer())
    val ContactPage = SignalType("ContactPageV1", com.crownos.link.protocol.ContactPage.serializer())
    val FetchBlob = SignalType("FetchBlobV1", com.crownos.link.protocol.FetchBlob.serializer())
    val Capture = SignalType("CaptureV1", com.crownos.link.protocol.Capture.serializer())
    val Locate = SignalType("LocateV1", com.crownos.link.protocol.Locate.serializer())
    val Location = SignalType("LocationV1", com.crownos.link.protocol.Location.serializer())
    val WifiRequest = SignalType("WifiRequestV1", com.crownos.link.protocol.WifiRequest.serializer())
    val RequestCancel = SignalType("RequestCancelV1", com.crownos.link.protocol.RequestCancel.serializer())
    val MessageEvent = SignalType("MessageEventV1", com.crownos.link.protocol.MessageEvent.serializer())
    val MessageCounters = SignalType("MessageCountersV1", com.crownos.link.protocol.MessageCounters.serializer())
    val CallCounters = SignalType("CallCountersV1", com.crownos.link.protocol.CallCounters.serializer())
    val ContactCounters = SignalType("ContactCountersV1", com.crownos.link.protocol.ContactCounters.serializer())

    val ALL: List<SignalType<*>> = listOf(
        OpenUri, LiveActivityAction, Ring, WifiCredentials, TakeHeadset, ReleaseHeadset, FileListening, FilePush,
        DragEnter, DragDrop, DragCancel, RequestFailed, RequestDone, ListConversations, ConversationPage, ListMessages,
        MessagePage, SendMessage, MarkRead, ListCallLog, CallLogPage, ListVoicemail, VoicemailPage, ListContacts,
        ContactPage, FetchBlob, Capture, Locate, Location, WifiRequest, RequestCancel, MessageEvent, MessageCounters,
        CallCounters, ContactCounters,
    )
}
