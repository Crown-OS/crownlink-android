package com.crownos.link.messages.mms

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Serves the PDUs `MmsSender` writes to the platform's MMS service, which reads them through a
 * permission granted per send; nothing else can reach it (`exported = false`).
 */
class MmsPduProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val context = context ?: throw FileNotFoundException("no context")
        val name = uri.lastPathSegment?.takeIf { PDU_NAME.matches(it) } ?: throw FileNotFoundException("not a PDU")
        return ParcelFileDescriptor.open(File(directory(context), name), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = PDU_MIME

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        private const val AUTHORITY = "com.crownos.link.mms"
        private const val PDU_MIME = "application/vnd.wap.mms-message"
        private val PDU_NAME = Regex("[0-9a-f-]{36}\\.pdu")

        fun directory(context: Context) = File(context.cacheDir, "mms").apply { mkdirs() }

        fun uri(file: File): Uri = Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(file.name).build()
    }
}
