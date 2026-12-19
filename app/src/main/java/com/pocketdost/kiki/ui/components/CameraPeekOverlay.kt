package com.pocketdost.kiki.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
fun CameraPeekOverlay(
    onFrameCaptured: (ByteArray) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    DisposableEffect(Unit) {
        val thread = HandlerThread("kiki_camera_peek").apply { start() }
        val handler = Handler(thread.looper)
        var cameraDevice: CameraDevice? = null
        var captureSession: CameraCaptureSession? = null

        fun startCamera(tv: TextureView) {
            if (!tv.isAvailable) return
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            val cameraId = runCatching {
                manager.cameraIdList.firstOrNull { id ->
                    manager.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                } ?: manager.cameraIdList.firstOrNull()
            }.getOrNull() ?: return

            @SuppressLint("MissingPermission")
            runCatching {
                manager.openCamera(
                    cameraId,
                    object : CameraDevice.StateCallback() {
                        override fun onOpened(camera: CameraDevice) {
                            cameraDevice = camera
                            val st = tv.surfaceTexture ?: return
                            st.setDefaultBufferSize(640, 480)
                            val surface = Surface(st)
                            runCatching {
                                val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                    addTarget(surface)
                                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                }
                                camera.createCaptureSession(
                                    listOf(surface),
                                    object : CameraCaptureSession.StateCallback() {
                                        override fun onConfigured(session: CameraCaptureSession) {
                                            captureSession = session
                                            runCatching {
                                                session.setRepeatingRequest(req.build(), null, handler)
                                            }
                                        }

                                        override fun onConfigureFailed(session: CameraCaptureSession) = Unit
                                    },
                                    handler,
                                )
                            }
                        }

                        override fun onDisconnected(camera: CameraDevice) {
                            camera.close()
                            cameraDevice = null
                        }

                        override fun onError(camera: CameraDevice, error: Int) {
                            camera.close()
                            cameraDevice = null
                        }
                    },
                    handler,
                )
            }
        }

        val listener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                textureViewRef?.let { startCamera(it) }
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true
            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
        }

        textureViewRef?.let { tv ->
            tv.surfaceTextureListener = listener
            if (tv.isAvailable) startCamera(tv)
        }

        onDispose {
            runCatching { captureSession?.close() }
            runCatching { cameraDevice?.close() }
            thread.quitSafely()
        }
    }

    LaunchedEffect(textureViewRef) {
        while (isActive) {
            delay(1200L)
            val tv = textureViewRef ?: continue
            if (!tv.isAvailable) continue
            val bytes = withContext(Dispatchers.Default) {
                val bmp = runCatching { tv.getBitmap(512, 384) }.getOrNull() ?: return@withContext null
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 70, out)
                bmp.recycle()
                out.toByteArray()
            }
            if (bytes != null && bytes.isNotEmpty()) {
                onFrameCaptured(bytes)
            }
        }
    }

    Box(
        modifier = modifier
            .width(126.dp)
            .height(166.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black)
            .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(20.dp)),
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { textureViewRef = it }
            },
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable { onClose() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Close camera peek",
                tint = Color.White,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
