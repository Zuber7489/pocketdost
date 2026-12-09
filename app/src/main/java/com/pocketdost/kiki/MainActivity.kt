package com.pocketdost.kiki

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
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
                val lifecycleOwner = LocalLifecycleOwner.current

                fun hasMicPermission(): Boolean = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO,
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
                )
            }
        }
    }
}
