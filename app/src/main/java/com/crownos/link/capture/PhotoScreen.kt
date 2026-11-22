package com.crownos.link.capture

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.crownos.link.ui.kit.ButtonVariant
import com.crownos.link.ui.kit.CrownButton
import com.crownos.link.ui.kit.CrownIcons

@Composable
fun PhotoScreen(maxEdge: Int, onDone: (Bitmap) -> Unit, onCancel: () -> Unit, onFailed: (String) -> Unit) {
    var shot by remember { mutableStateOf<Bitmap?>(null) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val current = shot
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (current == null) {
                CameraShot(maxEdge, { shot = it }, onFailed)
            } else {
                Image(current.asImageBitmap(), "The photo", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CrownButton("Cancel", onCancel, variant = ButtonVariant.Ghost)
            Box(Modifier.weight(1f))
            if (current != null) {
                CrownButton("Retake", { shot = null }, icon = CrownIcons.RotateCcw)
                CrownButton("Use photo", { onDone(current) }, variant = ButtonVariant.Primary, icon = CrownIcons.Check)
            }
        }
    }
}
