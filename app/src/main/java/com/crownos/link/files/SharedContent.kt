package com.crownos.link.files

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import androidx.core.content.IntentCompat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException

internal sealed interface SharedContent {
    data class Documents(val uris: List<Uri>) : SharedContent
    data class Text(val value: String) : SharedContent

    companion object {
        fun read(intent: Intent): SharedContent? = try {
            parse(intent)
        } catch (_: RuntimeException) {
            null
        }

        private fun parse(intent: Intent): SharedContent? {
            val streams = when (intent.action) {
                Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
                Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                else -> return null
            }
            if (intent.hasExtra(Intent.EXTRA_STREAM) && streams.isEmpty()) return null
            val items = intent.clipData?.let { clip -> List(clip.itemCount, clip::getItemAt) }.orEmpty()
            val uris = streams.ifEmpty { items.mapNotNull { it.uri } }.ifEmpty { listOfNotNull(intent.data) }
            if (uris.isNotEmpty()) {
                if (uris.any { it.scheme != "content" || it.authority.isNullOrBlank() }) return null
                return Documents(uris.distinct())
            }
            val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                ?: items.mapNotNull { it.text }.joinToString("\n")
            return text.takeIf { it.isNotBlank() }?.let(::Text)
        }
    }
}

// The source grants access to the share activity. Copy the whole batch before it finishes.
internal suspend fun SharedContent.stage(context: Context, enqueue: (List<OutgoingFile>) -> Boolean): Boolean {
    val files = mutableListOf<OutgoingFile>()
    var queued = false
    try {
        copyTo(context, files)
        currentCoroutineContext().ensureActive()
        queued = enqueue(files)
        return queued
    } finally {
        if (!queued) files.forEach(OutgoingFile::delete)
    }
}

private suspend fun SharedContent.copyTo(context: Context, files: MutableList<OutgoingFile>) {
    when (this) {
        is SharedContent.Text -> {
            val outgoing = OutgoingFiles.create(context, "Shared text.txt")
            files.add(outgoing)
            outgoing.file.writeText(value)
        }
        is SharedContent.Documents -> for (uri in uris) {
            currentCoroutineContext().ensureActive()
            val grant = context.checkUriPermission(uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (grant != PackageManager.PERMISSION_GRANTED) throw SecurityException("Missing read grant")
            files.add(OutgoingFiles.copy(context, uri) ?: throw IOException("Cannot read the shared file"))
        }
    }
}
