package com.pocketdost.kiki.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.rive.runtime.kotlin.RiveAnimationView
import app.rive.runtime.kotlin.core.Fit
import com.pocketdost.kiki.model.ActiveMode
import com.pocketdost.kiki.model.CharacterMood

/**
 * Borderless, transparent-background 3D Jolly stage standing directly in the pastel studio world.
 */
@SuppressLint("DiscouragedApi", "SetJavaScriptEnabled")
@Composable
fun KikiRiveStage(
    mood: CharacterMood,
    isListening: Boolean,
    isSpeaking: Boolean,
    accentColor: Color,
    onPoke: () -> Unit,
    modifier: Modifier = Modifier,
    stageSize: Dp = 330.dp,
    voiceAmplitude: Float = 0f,
    micAmplitude: Float = 0f,
    activeMode: ActiveMode = ActiveMode.CHITCHAT,
) {
    val context = LocalContext.current
    val riveResId = remember(context) {
        context.resources.getIdentifier("kiki", "raw", context.packageName)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(stageSize),
        contentAlignment = Alignment.Center,
    ) {
        if (riveResId != 0) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    RiveAnimationView(ctx).apply {
                        setRiveResource(
                            resId = riveResId,
                            fit = Fit.CONTAIN,
                            autoplay = true,
                        )
                    }
                },
                update = { view ->
                    runCatching {
                        val sm = view.controller.stateMachines.firstOrNull() ?: return@runCatching
                        val smName = sm.name
                        val inputNames = sm.inputNames
                        if ("mood_index" in inputNames) {
                            view.setNumberState(smName, "mood_index", mood.riveIndex)
                        }
                        if ("is_listening" in inputNames) {
                            view.setBooleanState(smName, "is_listening", isListening)
                        }
                        if ("is_speaking" in inputNames) {
                            view.setBooleanState(smName, "is_speaking", isSpeaking)
                        }
                    }
                },
            )
        } else {
            var webViewRef by remember { mutableStateOf<WebView?>(null) }
            var pageReady by remember { mutableStateOf(false) }

            val jsUpdate =
                "window.updateKikiState && window.updateKikiState('${mood.wireName}', $isListening, $isSpeaking, $voiceAmplitude, $micAmplitude, '${activeMode.name}');"

            LaunchedEffect(pageReady, mood, isListening, isSpeaking, voiceAmplitude, micAmplitude, activeMode) {
                if (pageReady) {
                    webViewRef?.evaluateJavascript(jsUpdate, null)
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        setBackgroundColor(AndroidColor.TRANSPARENT)
                        setLayerType(View.LAYER_TYPE_HARDWARE, null)
                        isHorizontalScrollBarEnabled = false
                        isVerticalScrollBarEnabled = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                        settings.apply {
                            javaScriptEnabled = true
                            allowFileAccess = true
                            domStorageEnabled = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                                Log.d("Kiki3D", "${msg.message()} (${msg.lineNumber()})")
                                return true
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                pageReady = true
                                view?.evaluateJavascript(jsUpdate, null)
                            }
                        }
                        loadUrl("file:///android_asset/kiki3d.html")
                        webViewRef = this
                    }
                },
            )
        }
    }
}
