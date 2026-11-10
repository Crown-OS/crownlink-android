package com.crownos.link.phone

import com.crownos.link.privileged.ShizukuShell
import com.crownos.link.protocol.CallKind
import com.crownos.link.protocol.Voicemail
import com.crownos.link.signals.PageCollector
import com.crownos.link.signals.TimeCursor
import com.crownos.link.signals.WireLimits
import com.crownos.link.util.truncateUtf8
import javax.inject.Inject
import javax.inject.Singleton

private const val VOICEMAIL_URI = "content://com.android.voicemail/voicemail"
private val VOICEMAIL_COLUMNS = listOf("_id", "number", "date", "duration", "is_read", "transcription")
private const val NO_RESULT = "No result found."
private const val ROW_PREFIX = "Row: "
private const val NULL_VALUE = "NULL"

/** One row of the platform voicemail provider, read through Shizuku's shell. */
data class VoicemailRow(
    val id: Long,
    val number: String,
    val dateMillis: Long,
    val durationSeconds: Long,
    val read: Boolean,
    val transcription: String?,
)

/**
 * Voicemails newest first. `READ_VOICEMAIL` is `signature|privileged|role`, so the visual
 * voicemail provider is read as the shell user through Shizuku when that works (transcripts
 * included); otherwise the voicemail entries of the call log stand in. Recordings need the blob
 * lane this build lacks, so `audio_key` is always `null`.
 */
@Singleton
class VoicemailReader @Inject constructor(
    private val callLog: CallLogReader,
    private val shell: ShizukuShell,
) {
    @Volatile
    private var transcriptsWork: Boolean? = null

    /** Whether the privileged provider answered the last time it was asked. */
    val transcriptsAvailable: Boolean get() = transcriptsWork ?: (privilegedRows(null) != null)

    fun page(page: PageCollector<Voicemail>, after: TimeCursor?, limit: Int, contact: ((String) -> ContactMatch?)?) {
        val privileged = privilegedRows(after)
        if (privileged != null) {
            for (row in privileged.take(limit + 1)) {
                val (transcript, truncated) = row.transcription?.truncateUtf8(WireLimits.MAX_INLINE_TEXT_BYTES) ?: (null to false)
                val voicemail = Voicemail(
                    voicemailId = row.id.toString(),
                    number = row.number,
                    name = contact?.invoke(row.number)?.name,
                    receivedUnixMillis = row.dateMillis,
                    durationSeconds = row.durationSeconds,
                    heard = row.read,
                    transcript = transcript,
                    transcriptTruncated = truncated,
                    audioKey = null,
                )
                if (!page.offer(voicemail, TimeCursor(row.dateMillis, row.id).encode())) return
            }
            return
        }
        callLog.rows(after, limit + 1, CallKind.VOICEMAIL) { calls ->
            for (call in calls) {
                val voicemail = Voicemail(
                    voicemailId = call.id.toString(),
                    number = call.number,
                    name = call.cachedName,
                    receivedUnixMillis = call.dateMillis,
                    durationSeconds = call.durationSeconds,
                    heard = call.isRead || !call.isNew,
                    transcript = null,
                    transcriptTruncated = false,
                    audioKey = null,
                )
                if (!page.offer(voicemail, TimeCursor(call.dateMillis, call.id).encode())) return@rows
            }
        }
    }

    private fun privilegedRows(after: TimeCursor?): List<VoicemailRow>? {
        val where = after?.let { "date < ${it.dateMillis} OR (date = ${it.dateMillis} AND _id < ${it.id})" }
        val command = buildList {
            addAll(listOf("content", "query", "--uri", VOICEMAIL_URI, "--projection", VOICEMAIL_COLUMNS.joinToString(":")))
            where?.let { addAll(listOf("--where", it)) }
            addAll(listOf("--sort", "date DESC, _id DESC"))
        }
        val rows = shell.output(*command.toTypedArray())?.let(::parseContentQuery)
        transcriptsWork = rows != null
        return rows
    }

    companion object {
        /**
         * Parses `content query` output (`Row: 0 _id=1, number=+1, …, transcription=…`), where the
         * last column may hold commas and line breaks; `null` unless it is a well-formed answer.
         */
        fun parseContentQuery(output: String): List<VoicemailRow>? {
            if (output.trim() == NO_RESULT) return emptyList()
            if (!output.startsWith(ROW_PREFIX)) return null
            val rows = Regex("(?m)^$ROW_PREFIX\\d+ ").split(output).drop(1)
            return rows.map { row -> parseRow(row.trimEnd('\n')) ?: return null }
        }

        private fun parseRow(row: String): VoicemailRow? {
            val values = HashMap<String, String?>()
            var rest = row
            VOICEMAIL_COLUMNS.forEachIndexed { index, column ->
                if (!rest.startsWith("$column=")) return null
                rest = rest.removePrefix("$column=")
                val next = VOICEMAIL_COLUMNS.getOrNull(index + 1)
                val end = next?.let { rest.indexOf(", $it=") }?.takeIf { it >= 0 } ?: if (next == null) rest.length else return null
                values[column] = rest.substring(0, end).takeUnless { it == NULL_VALUE }
                rest = if (next == null) "" else rest.substring(end + 2)
            }
            return VoicemailRow(
                id = values["_id"]?.toLongOrNull() ?: return null,
                number = values["number"].orEmpty(),
                dateMillis = values["date"]?.toLongOrNull() ?: return null,
                durationSeconds = values["duration"]?.toLongOrNull() ?: 0,
                read = values["is_read"] == "1",
                transcription = values["transcription"]?.ifEmpty { null },
            )
        }
    }
}
