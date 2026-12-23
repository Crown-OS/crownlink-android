package com.crownos.link.files

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import java.io.File

private const val RELATIVE_DIRECTORY = "Download/CrownLink"
private const val FALLBACK_MIME = "application/octet-stream"

object DownloadsPublisher {
    fun publish(context: Context, source: File, displayName: String): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, mimeOf(displayName))
            put(MediaStore.Downloads.RELATIVE_PATH, RELATIVE_DIRECTORY)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        val copied = runCatching {
            val output = resolver.openOutputStream(uri) ?: error("Cannot open download")
            output.use { stream -> source.inputStream().use { it.copyTo(stream) } }
            val ready = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            check(resolver.update(uri, ready, null, null) == 1)
        }.isSuccess
        if (!copied) {
            resolver.delete(uri, null, null)
            return null
        }
        source.delete()
        return uri
    }

    fun mimeOf(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: FALLBACK_MIME
}
