package com.pocketdost.kiki.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pocketdost.kiki.model.ActiveMode
import com.pocketdost.kiki.model.CharacterMood

/**
 * Borderless, transparent-background 3D Jolly stage standing directly in the pastel studio world.
 */
@SuppressLint("SetJavaScriptEnabled")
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
    reaction: String = "none",
    reactionSeq: Long = 0L,
    characterId: String = "kiki",
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(stageSize),
        contentAlignment = Alignment.Center,
    ) {
        var webViewRef by remember { mutableStateOf<WebView?>(null) }
        var pageReady by remember { mutableStateOf(false) }
        var firstFrameReady by remember { mutableStateOf(false) }

        val qVoice = (voiceAmplitude.coerceIn(0f, 1f) * 28f).toInt() / 28f
        val qMic = (micAmplitude.coerceIn(0f, 1f) * 20f).toInt() / 20f
        var lastSentAudioKey by remember { mutableIntStateOf(-1) }

        val safeCharId = characterId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.ifBlank { "kiki" }
        val jsStateUpdate =
            "window.updateKikiState && window.updateKikiState('${mood.wireName}', $isListening, $isSpeaking, $qVoice, $qMic, '${activeMode.name}', '$reaction', $reactionSeq, '$safeCharId');"

        LaunchedEffect(firstFrameReady) {
            if (firstFrameReady) {
                kotlinx.coroutines.delay(90L)
                webViewRef?.visibility = View.VISIBLE
            }
        }

        LaunchedEffect(pageReady) {
            if (pageReady && !firstFrameReady) {
                kotlinx.coroutines.delay(900L)
                firstFrameReady = true
            }
        }

        LaunchedEffect(pageReady, safeCharId) {
            if (pageReady) {
                webViewRef?.evaluateJavascript(
                    "window.setCharacter && window.setCharacter('$safeCharId');",
                    null,
                )
            }
        }

        LaunchedEffect(pageReady, mood, isListening, isSpeaking, activeMode, reaction, reactionSeq, safeCharId) {
            if (pageReady) {
                webViewRef?.evaluateJavascript(jsStateUpdate, null)
            }
        }

        LaunchedEffect(pageReady, qVoice, qMic) {
            if (!pageReady) return@LaunchedEffect
            val key = (qVoice * 100f).toInt() * 1000 + (qMic * 100f).toInt()
            if (key != lastSentAudioKey) {
                lastSentAudioKey = key
                webViewRef?.evaluateJavascript(
                    "window.setKikiAudio && window.setKikiAudio($qVoice, $qMic);",
                    null,
                )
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
                    setLayerType(View.LAYER_TYPE_NONE, null)
                    visibility = View.INVISIBLE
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
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onPoke() {
                                post { onPoke() }
                            }

                            @JavascriptInterface
                            fun onFirstFrame() {
                                post { firstFrameReady = true }
                            }
                        },
                        "KikiBridge",
                    )
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                            Log.d("Kiki3D", "${msg.message()} (${msg.lineNumber()})")
                            return true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            pageReady = true
                            view?.evaluateJavascript(jsStateUpdate, null)
                        }
                    }
                    loadUrl("file:///android_asset/kiki3d.html")
                    webViewRef = this
                }
            },
        )
    }
}
