package com.crownos.link.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalsTest {
    private fun json(text: String): JsonElement = Json.parseToJsonElement(text)

    private val messageItem = """{"thread_id":7,"message_id":"mms/12","folder":1,"sender":"+15550100","unix_ms":1700000000000,"text":"see you at 8","text_truncated":false,"read":false,"status":0,"attachments":[{"key":"mms-part/3/1700000000000","mime":"image/jpeg","name":"IMG_0001.jpg","len":1048576,"thumbnail_key":"mms-thumb/3/1700000000000/256","width":4032,"height":3024}],"attachments_omitted":0,"sim_slot":1}"""

    /** The fixtures of llts-android's `signal_json.rs`, the JSON both sides write and read. */
    private val fixtures: List<Pair<String, String>> = listOf(
        "OpenUriV1" to """{"uri":"https://crownos.org/?q=1"}""",
        "LiveActivityActionV1" to """{"activity_id":"0|com.timer|1|null|10123","action_id":"pause"}""",
        "RingV1" to """{"action":"Start"}""",
        "WifiCredentialsV1" to """{"request":4294967295,"ssid":"Crown \"5G\"","security":4,"passphrase":"correct horse","hidden":false}""",
        "TakeHeadsetV1" to """{"address":"AA:BB:CC:DD:EE:FF"}""",
        "ReleaseHeadsetV1" to """{"address":"00:11:22:33:44:55"}""",
        "FileListeningV1" to """{"ffsp_transfer_id":9,"address":"192.168.1.4:47471"}""",
        "FilePushV1" to """{"ffsp_transfer_id":10,"name":"report.pdf","len":123456}""",
        "DragEnterV1" to """{"drag":3,"edge":"Right","position":16384,"items":[{"kind":0,"mime":"text/plain","name":null,"len":12},{"kind":2,"mime":"application/pdf","name":"slides.pdf","len":9000000}]}""",
        "DragDropV1" to """{"drag":3}""",
        "DragCancelV1" to """{"drag":4}""",
        "RequestFailedV1" to """{"request":7,"error":1,"detail":"READ_SMS is not granted"}""",
        "RequestDoneV1" to """{"request":1,"reference":"sms/88"}""",
        "ListConversationsV1" to """{"request":2,"page":{"cursor":null,"limit":50}}""",
        "ConversationPageV1" to """{"request":2,"items":[{"thread_id":7,"participants":[{"address":"+15550100","name":"Ada","contact_key":"0r1-2B3D"}],"participant_count":1,"snippet":"see you at 8","last_unix_ms":1700000000000,"unread":2,"has_attachments":true}],"next":"1700000000000:7"}""",
        "ListMessagesV1" to """{"request":3,"thread_id":7,"page":{"cursor":"1700000000000:s:41","limit":200}}""",
        "SendMessageV1" to """{"request":4,"thread_id":null,"recipients":["+15550100"],"text":"running late","attachments":[{"blob":1,"len":2048,"mime":"image/png"}],"sim_slot":null}""",
        "MarkReadV1" to """{"request":5,"thread_id":7}""",
        "ListCallLogV1" to """{"request":6,"page":{"cursor":null,"limit":100}}""",
        "CallLogPageV1" to """{"request":6,"items":[{"entry_id":"441","number":"+15550100","name":"Ada","contact_key":null,"kind":3,"start_unix_ms":1700000000000,"duration_s":0,"is_new":true,"sim_slot":0}],"next":"1700000000000:441"}""",
        "ListVoicemailV1" to """{"request":7,"page":{"cursor":null,"limit":20}}""",
        "VoicemailPageV1" to """{"request":7,"items":[{"voicemail_id":"12","number":"+15550100","name":null,"received_unix_ms":1700000000000,"duration_s":31,"heard":false,"transcript":"call me back","transcript_truncated":false,"audio_key":"voicemail/12/1700000000000"}],"next":null}""",
        "ListContactsV1" to """{"request":8,"page":{"cursor":"lovelace:ada:31","limit":100}}""",
        "ContactPageV1" to """{"request":8,"items":[{"contact_key":"0r1-2B3D","name":"Ada Lovelace","starred":true,"phones":[{"number":"+15550100","kind":2,"label":null}],"emails":["ada@example.org"],"organization":null,"photo_key":"contact-photo/31/77"}],"next":null}""",
        "FetchBlobV1" to """{"request":9,"feature":11,"key":"mms-thumb/3/1700000000000/256"}""",
        "CaptureV1" to """{"request":10,"kind":1,"max_edge":0}""",
        "LocateV1" to """{"request":11}""",
        "LocationV1" to """{"request":11,"latitude_e7":515007000,"longitude_e7":-1246000,"accuracy_m":12,"altitude_m":null,"fix_unix_ms":1700000000000}""",
        "WifiRequestV1" to """{"request":12,"ssid":"Crown"}""",
        "RequestCancelV1" to """{"request":10}""",
        "MessageEventV1" to """{"change":{"Deleted":{"thread_id":7,"message_id":"sms/3"}}}""",
        "MessageCountersV1" to """{"revision":41,"unread":3,"capabilities":3,"mms_max_bytes":1048576}""",
        "CallCountersV1" to """{"call_log_revision":5,"voicemail_revision":2,"missed":1,"unheard_voicemails":1,"capabilities":0}""",
        "ContactCountersV1" to """{"revision":9,"count":412,"capabilities":1}""",
        "MessagePageV1" to """{"request":3,"thread_id":7,"items":[$messageItem],"next":null}""",
        "MessageEventV1" to """{"change":{"Added":$messageItem}}""",
    )

    private fun <T> roundTrip(type: SignalType<T>, body: JsonElement): JsonElement? = type.decode(body)?.let(type::encode)

    @Test
    fun everyRustFixtureCrossesBothWaysUnchanged() {
        fixtures.forEach { (kind, body) ->
            val type = Signals.ALL.single { it.kind == kind }
            assertEquals(kind, json(body), roundTrip(type, json(body)))
        }
    }

    @Test
    fun theRegistryNamesExactlyTheKindsLltsAndroidCarries() {
        assertEquals(fixtures.map { it.first }.toSet(), Signals.ALL.map { it.kind }.toSet())
        assertEquals(Signals.ALL.size, Signals.ALL.map { it.kind }.toSet().size)
    }

    @Test
    fun tolerantValuesKeepNumbersThisBuildDoesNotKnow() {
        val failed = Signals.RequestFailed.decode(json("""{"request":1,"error":42,"detail":"x"}"""))
        assertEquals(RequestError(42), failed?.error)
        assertEquals(RequestError.FAILED, failed?.error?.known)
        val entry = Signals.CallLogPage.decode(json("""{"request":6,"items":[{"entry_id":"1","number":"1","name":null,"contact_key":null,"kind":99,"start_unix_ms":1,"duration_s":0,"is_new":false,"sim_slot":null}],"next":null}"""))
        assertEquals(CallKind(99), entry?.items?.single()?.kind)
    }

    @Test
    fun idsAboveTheSignedIntRangeStayExact() {
        assertEquals(4_294_967_295L, Signals.WifiCredentials.decode(json(fixtures[3].second))?.request)
    }

    @Test
    fun wifiCredentialsNeverPrintTheirPassphrase() {
        val credentials = WifiCredentials(null, "Crown", WifiSecurity.WPA_PSK, "correct horse", false)
        assertFalse(credentials.toString().contains("correct horse"))
        assertTrue(credentials.toString().contains("<redacted>"))
    }

    @Test
    fun parsedBlobKeysReadEveryNamespace() {
        assertEquals(BlobKey.MmsThumb(3, 1_700_000_000_000, 256), BlobKey.fromParsed(json("""{"MmsThumb":{"part_id":3,"date_ms":1700000000000,"edge":256}}""")))
        assertEquals(BlobKey.ContactPhoto(31, 77), BlobKey.fromParsed(json("""{"ContactPhoto":{"contact_id":31,"photo_id":77}}""")))
        assertEquals(BlobKey.Drag(3, 1), BlobKey.fromParsed(json("""{"Drag":{"drag":3,"index":1}}""")))
        assertEquals("voicemail/12/5", BlobKey.fromParsed(json("""{"Voicemail":{"id":12,"date_ms":5}}""")).toString())
        assertEquals(Feature.CallHistory, BlobKey.Voicemail(1, 2).feature)
        assertNull(BlobKey.fromParsed(json("""{"MmsThumb":{"part_id":3,"date_ms":1,"edge":4096}}""")))
        assertNull(BlobKey.fromParsed(json(""""Unknown"""")))
    }

    @Test
    fun theFeatureVocabularyKeepsTheWireBits() {
        assertEquals(
            listOf(
                "Mirror", "Camera", "Mic", "Monitor", "Unicursor", "Calls", "Clipboard", "Notifications", "Battery", "Hotspot", "Files",
                "Messages", "CallHistory", "Contacts", "Capture", "DragDrop", "Cast", "AudioHandoff", "Focus", "LiveActivities",
                "WifiSharing", "FindMy", "Links",
            ),
            Feature.entries.map { it.name },
        )
        assertEquals(11, Feature.Messages.bit)
        assertEquals(Feature.Links, Feature.fromBit(22))
        assertNull(Feature.fromBit(23))
        assertEquals(listOf("Focus", "LiveActivities", "AudioRoutes"), Topic.entries.drop(8).map { it.name })
        assertEquals(
            setOf(Feature.Messages, Feature.CallHistory, Feature.Contacts, Feature.WifiSharing, Feature.FindMy, Feature.Links),
            FeatureSets.PERSONAL,
        )
    }

    @Test
    fun newStateDocumentsMatchTheBridgeShapes() {
        val focus = """{"mode":{"Named":"Work"},"until_unix_ms":1700003600000,"stamp":{"wall_ms":5,"counter":1}}"""
        assertEquals(json(focus), FocusDocument.serializer().encodeDocument(FocusDocument.serializer().decodeDocument(json(focus))!!))
        assertEquals(
            json("""{"mode":"DoNotDisturb","until_unix_ms":null}"""),
            FocusDocument.serializer().encodeDocument(FocusDocument(FocusMode.DoNotDisturb)),
        )
        val live = """{"activities":[{"id":"0|com.clock|7|null|10101","package":"com.clock","app":"Clock","title":"Timer","text":"Pasta","short_text":"4:59","category":"stopwatch","progress":{"value":1,"max":300,"indeterminate":false},"chronometer":{"base_unix_ms":1700000300000,"counts_down":true},"promoted":true,"color_argb":4280320064,"actions":[{"id":"pause","label":"Pause","accepts_text":false}]}]}"""
        assertEquals(json(live), LiveActivitiesDocument.serializer().encodeDocument(LiveActivitiesDocument.serializer().decodeDocument(json(live))!!))
        val routes = """{"headsets":[{"address":"AA:BB:CC:DD:EE:FF","name":"Buds","connected":true}]}"""
        assertNotNull(AudioRoutesDocument.serializer().decodeDocument(json(routes)))
    }

    @Test
    fun castAndAudioRequestsMatchTheSignallingShapes() {
        val cast = json("""{"Cast":{"direction":"FromPeer","limits":{"max_width":1920,"max_height":1080,"max_fps":60}}}""")
        assertEquals(FeatureRequest.Cast(Direction.FromPeer, VideoLimits(1920, 1080, 60)), FeatureRequest.parse(cast))
        assertEquals(cast, FeatureRequest.Cast(Direction.FromPeer, VideoLimits(1920, 1080, 60)).toJson())
        assertEquals(json("""{"Audio":{"direction":"ToPeer"}}"""), FeatureRequest.Audio(Direction.ToPeer).toJson())
        assertEquals(Feature.AudioHandoff, FeatureRequest.Audio(Direction.ToPeer).feature)
    }
}
