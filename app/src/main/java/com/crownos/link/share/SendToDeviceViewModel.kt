package com.crownos.link.share

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crownos.link.files.FilePusher
import com.crownos.link.files.SharedContent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

internal sealed interface ShareStatus {
    data object Choosing : ShareStatus
    data class Preparing(val name: String) : ShareStatus
    data class Queued(val target: ShareTarget) : ShareStatus
    data class Failed(val message: String) : ShareStatus
}

@HiltViewModel
class SendToDeviceViewModel @Inject constructor(
    shareTargets: ShareTargets,
    private val pusher: FilePusher,
) : ViewModel() {
    val targets = shareTargets.targets
    internal var status by mutableStateOf<ShareStatus>(ShareStatus.Choosing)
        private set
    private var content: SharedContent? = null

    fun receive(intent: Intent, allowDirect: Boolean) {
        if (content != null || status != ShareStatus.Choosing) return
        content = SharedContent.read(intent)
        if (content == null) {
            status = ShareStatus.Failed("Share a file or some text from the original app.")
            return
        }
        if (allowDirect) {
            val id = intent.getStringExtra(Intent.EXTRA_SHORTCUT_ID)
            targets.value.firstOrNull { it.shortcutId == id }?.let(::send)
        }
    }

    fun send(target: ShareTarget) {
        val share = content ?: return
        if (status != ShareStatus.Choosing || target !in targets.value) return
        status = ShareStatus.Preparing(target.name)
        viewModelScope.launch {
            status = try {
                if (pusher.enqueueShare(target.peer, share)) ShareStatus.Queued(target)
                else ShareStatus.Failed("${target.name} disconnected or turned off Files.")
            } catch (_: SecurityException) {
                ShareStatus.Failed("The original app did not grant access to this file.")
            } catch (_: IOException) {
                ShareStatus.Failed("Check the file and the free space on this phone, then share again.")
            }
        }
    }
}
