package com.crownos.link.capture

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

private const val TAG = "CameraShot"
private const val BUSY_ALPHA = 0.4f

/** The back camera's preview with a shutter; hands back each picture upright and no larger than `maxEdge`. */
@Composable
fun CameraShot(maxEdge: Int, onShot: (Bitmap) -> Unit, onFailed: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val currentOnShot by rememberUpdatedState(onShot)
    val currentOnFailed by rememberUpdatedState(onFailed)
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val bound = runCatching {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
            }
            bound.exceptionOrNull()?.let {
                Log.w(TAG, "the back camera is unavailable: ${it.message}")
                currentOnFailed("The camera is not available")
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            if (providerFuture.isDone) runCatching { providerFuture.get().unbindAll() }
            executor.shutdown()
        }
    }

    Box(modifier.fillMaxSize()) {
        AndroidView({ previewView }, Modifier.fillMaxSize())
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
                .size(SHUTTER_SIZE)
                .alpha(if (busy) BUSY_ALPHA else 1f)
                .border(4.dp, Color.White, CircleShape)
                .padding(6.dp)
                .background(Color.White, CircleShape)
                .clickable(enabled = !busy) {
                    busy = true
                    val main = ContextCompat.getMainExecutor(context)
                    imageCapture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val shot = image.use { it.toUprightBitmap(maxEdge) }
                            main.execute {
                                busy = false
                                currentOnShot(shot)
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            Log.w(TAG, "the picture failed: ${exception.imageCaptureError}")
                            main.execute {
                                busy = false
                                currentOnFailed("The camera could not take the picture")
                            }
                        }
                    })
                },
        )
    }
}

private val SHUTTER_SIZE = 72.dp

private fun ImageProxy.toUprightBitmap(maxEdge: Int): Bitmap {
    val raw = toBitmap()
    val scale = min(1f, maxEdge.toFloat() / max(raw.width, raw.height))
    val rotation = imageInfo.rotationDegrees
    if (rotation == 0 && scale == 1f) return raw
    val matrix = Matrix().apply {
        postScale(scale, scale)
        postRotate(rotation.toFloat())
    }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also { if (it !== raw) raw.recycle() }
}
