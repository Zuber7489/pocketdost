package com.pocketdost.kiki

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pocketdost.kiki.ui.PocketDostScreen
import com.pocketdost.kiki.ui.PocketDostViewModel
import com.pocketdost.kiki.ui.theme.PocketDostTheme

class MainActivity : ComponentActivity() {

    private val viewModel: PocketDostViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            PocketDostTheme {
                var pendingMicAction by remember { mutableStateOf<(() -> Unit)?>(null) }
                var pendingCameraAction by remember { mutableStateOf<(() -> Unit)?>(null) }
                val lifecycleOwner = LocalLifecycleOwner.current

                fun hasMicPermission(): Boolean = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED

                fun hasCameraPermission(): Boolean = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.CAMERA,
                ) == PackageManager.PERMISSION_GRANTED

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START -> {
                                viewModel.onForegroundStateChanged(
                                    inForeground = true,
                                    micGranted = hasMicPermission(),
                                )
                            }
                            Lifecycle.Event.ON_STOP -> {
                                viewModel.onForegroundStateChanged(
                                    inForeground = false,
                                    micGranted = hasMicPermission(),
                                )
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    if (granted) {
                        viewModel.onMicPermissionGranted()
                        pendingMicAction?.invoke()
                    }
                    pendingMicAction = null
                }

                val cameraPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    if (granted) {
                        pendingCameraAction?.invoke()
                    }
                    pendingCameraAction = null
                }

                val startupPermissionsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) { results ->
                    if (results[Manifest.permission.RECORD_AUDIO] == true) {
                        viewModel.onMicPermissionGranted()
                    }
                    // Prompt once for "Display over other apps" if not yet allowed (needed for background app launches)
                    val prefs = getSharedPreferences("pocket_dost_prefs", Context.MODE_PRIVATE)
                    val askedOverlay = prefs.getBoolean("asked_overlay_once", false)
                    if (!askedOverlay && !Settings.canDrawOverlays(this@MainActivity)) {
                        prefs.edit().putBoolean("asked_overlay_once", true).apply()
                        runCatching {
                            startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:$packageName"),
                                ),
                            )
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    val needed = mutableListOf<String>()
                    if (!hasMicPermission()) needed.add(Manifest.permission.RECORD_AUDIO)
                    if (!hasCameraPermission()) needed.add(Manifest.permission.CAMERA)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        needed.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (needed.isNotEmpty()) {
                        startupPermissionsLauncher.launch(needed.toTypedArray())
                    }
                }

                PocketDostScreen(
                    viewModel = viewModel,
                    onRequestMicPermission = { onGranted ->
                        if (hasMicPermission()) {
                            onGranted()
                        } else {
                            pendingMicAction = onGranted
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onRequestCameraPermission = { onGranted ->
                        if (hasCameraPermission()) {
                            onGranted()
                        } else {
                            pendingCameraAction = onGranted
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                )
            }
        }
    }
}
