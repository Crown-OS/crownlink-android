package com.crownos.link.files

import android.app.Application
import android.content.ClipData
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SharedContentTest {
    private val first = Uri.parse("content://photos/item/1")
    private val second = Uri.parse("content://photos/item/2")

    @Test
    fun anAttachmentTakesPrecedenceOverItsCaptionAndClip() {
        val intent = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, first).putExtra(Intent.EXTRA_TEXT, "caption")
        intent.clipData = ClipData.newRawUri("photo", first)
        assertEquals(SharedContent.Documents(listOf(first)), SharedContent.read(intent))
    }

    @Test
    fun multipleItemsKeepTheirOrderAndIgnoreRepeatedUris() {
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE)
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(second, first, second))
        assertEquals(SharedContent.Documents(listOf(second, first)), SharedContent.read(intent))
        intent.removeExtra(Intent.EXTRA_STREAM)
        intent.clipData = ClipData.newRawUri("photos", second).apply { addItem(ClipData.Item(first)) }
        assertEquals(SharedContent.Documents(listOf(second, first)), SharedContent.read(intent))
    }

    @Test
    fun textAndLinksAreSentVerbatimAsUtf8() = runBlocking {
        val text = "Hello 👋\nhttps://example.org/"
        val content = requireNotNull(SharedContent.read(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, text)))
        val context = RuntimeEnvironment.getApplication()
        content.stage(context) { files ->
            assertEquals("Shared text.txt", files.single().name)
            assertEquals(text, files.single().file.readText())
            false
        }
        assertTrue(File(context.cacheDir, "ffsp-out").listFiles().isNullOrEmpty())
    }

    @Test
    fun rejectEmptyMalformedOrLocalFileSharesWithoutSendingTheCaption() {
        assertNull(SharedContent.read(Intent(Intent.ACTION_SEND)))
        assertNull(SharedContent.read(Intent(Intent.ACTION_VIEW, first)))
        assertNull(SharedContent.read(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, "not a URI").putExtra(Intent.EXTRA_TEXT, "caption")))
        val mixed = Intent(Intent.ACTION_SEND_MULTIPLE)
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(first, Uri.parse("file:///data/private")))
        assertNull(SharedContent.read(mixed))
    }

    private fun contextWithGrants(vararg grants: Uri) = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun checkUriPermission(uri: Uri, pid: Int, uid: Int, modeFlags: Int) =
            if (uri in grants) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
    }

    @Test
    fun deniedSecondAttachmentDiscardsTheFirstCopyAndNeverEnqueues() {
        val context = contextWithGrants(first)
        shadowOf(context.contentResolver).registerInputStreamSupplier(first) { "one".byteInputStream() }
        assertThrows(SecurityException::class.java) {
            runBlocking {
                SharedContent.Documents(listOf(first, second)).stage(context) { error("Unexpected partial batch") }
            }
        }
        assertTrue(File(context.cacheDir, "ffsp-out").listFiles().isNullOrEmpty())
    }

    @Test
    fun bothDocumentsSurviveTheEndOfTheShareActivity() = runBlocking {
        val context = contextWithGrants(first, second)
        shadowOf(context.contentResolver).registerInputStreamSupplier(first) { "one".byteInputStream() }
        shadowOf(context.contentResolver).registerInputStreamSupplier(second) { "two".byteInputStream() }
        val queued = mutableListOf<OutgoingFile>()
        try {
            SharedContent.Documents(listOf(first, second)).stage(context) { queued.addAll(it) }
            assertEquals(listOf("one", "two"), queued.map { it.file.readText() })
        } finally {
            queued.forEach(OutgoingFile::delete)
        }
    }
}
