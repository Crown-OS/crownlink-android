package com.crownos.link.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.crownos.link.util.FileNames
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.util.UUID

private const val FALLBACK_NAME = "File"

/** A private copy of a file on its way to a computer; [delete] removes it once it is sent or abandoned. */
class OutgoingFile(val file: File, private val directory: File) {
    val name: String get() = file.name

    fun delete() {
        directory.deleteRecursively()
    }
}

/** Private copies of what this phone sends to a computer, each alone in its own directory so its name is kept as is. */
object OutgoingFiles {
    private fun root(context: Context) = File(context.cacheDir, "ffsp-out")

    /** A new empty file called `name` (made safe) in a fresh directory, for a writer to fill. */
    fun create(context: Context, name: String): OutgoingFile {
        val directory = File(root(context), UUID.randomUUID().toString())
        if (!directory.mkdirs()) throw IOException("cannot create an outgoing directory")
        return OutgoingFile(File(directory, FileNames.basename(name) ?: FALLBACK_NAME), directory)
    }

    /** Copies the document at `uri`; `null` when it cannot be read. */
    suspend fun copy(context: Context, uri: Uri): OutgoingFile? {
        val resolver = context.contentResolver
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        val outgoing = runCatching { create(context, name ?: FALLBACK_NAME) }.getOrNull() ?: return null
        var copied = false
        try {
            resolver.openInputStream(uri)?.use { input ->
                outgoing.file.outputStream().use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                }
            } ?: return null
            copied = true
            return outgoing
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        } finally {
            if (!copied) outgoing.delete()
        }
    }

    /** Removes copies a previous run left behind. */
    fun purge(context: Context) {
        root(context).deleteRecursively()
    }
}
