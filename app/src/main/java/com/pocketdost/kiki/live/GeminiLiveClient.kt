package com.pocketdost.kiki.live

import android.util.Base64
import com.pocketdost.kiki.BuildConfig
import com.pocketdost.kiki.audio.PcmAudioEngine
import com.pocketdost.kiki.model.CharacterMood
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

class GeminiLiveClient(
    private val scope: CoroutineScope,
    private val audioEngine: PcmAudioEngine,
    private val onConnected: () -> Unit,
    private val onDisconnected: () -> Unit,
    private val onSpeakingChange: (Boolean) -> Unit,
    private val onMoodChange: (CharacterMood) -> Unit,
    private val onTranscript: (isUser: Boolean, text: String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var isSetupDone = false

    fun connect(systemPrompt: String) {
        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isEmpty() || apiKey == "your_gemini_api_key_here") {
            onError("GEMINI_API_KEY is missing in .env")
            return
        }

        disconnect()
        val url =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$apiKey"
        val request = Request.Builder().url(url).build()

        webSocket = httpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    val setupPayload = buildSetupJson(systemPrompt)
                    ws.send(setupPayload)
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    handleServerMessage(ws, text)
                }

                override fun onMessage(ws: WebSocket, bytes: ByteString) {
                    handleServerMessage(ws, bytes.utf8())
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    scope.launch(Dispatchers.Main) {
                        onError(t.message ?: "Live WebSocket connection failed")
                        cleanup()
                    }
                }

                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    scope.launch(Dispatchers.Main) {
                        cleanup()
                    }
                }
            },
        )
    }

    fun sendText(text: String): Boolean {
        val ws = webSocket ?: return false
        if (!isSetupDone) return false
        val payload = buildJsonObject {
            putJsonObject("realtimeInput") {
                put("text", text)
            }
        }
        return ws.send(payload.toString())
    }

    fun disconnect() {
        webSocket?.close(1000, "User ended voice session")
        cleanup()
    }

    private fun cleanup() {
        isSetupDone = false
        webSocket = null
        audioEngine.stopCapture()
        audioEngine.stopPlayback()
        onSpeakingChange(false)
        onDisconnected()
    }

    private fun buildSetupJson(systemPrompt: String): String {
        val payload = buildJsonObject {
            putJsonObject("setup") {
                put("model", "models/${BuildConfig.GEMINI_LIVE_MODEL}")
                putJsonObject("generationConfig") {
                    putJsonArray("responseModalities") {
                        add(JsonPrimitive("AUDIO"))
                    }
                }
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") {
                        add(buildJsonObject { put("text", systemPrompt) })
                    }
                }
                putJsonArray("tools") {
                    add(
                        buildJsonObject {
                            putJsonArray("functionDeclarations") {
                                add(
                                    buildJsonObject {
                                        put("name", "set_character_mood")
                                        put(
                                            "description",
                                            "Silently updates Kiki's on-screen Rive facial expression and mood when the emotional tone shifts.",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("mood") {
                                                    put("type", "STRING")
                                                    putJsonArray("enum") {
                                                        CharacterMood.entries.forEach {
                                                            add(JsonPrimitive(it.wireName))
                                                        }
                                                    }
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("mood"))
                                            }
                                        }
                                    },
                                )
                            }
                        },
                    )
                }
                putJsonObject("inputAudioTranscription") {}
                putJsonObject("outputAudioTranscription") {}
            }
        }
        return payload.toString()
    }

    private fun handleServerMessage(ws: WebSocket, raw: String) {
        val root = try {
            json.parseToJsonElement(raw).jsonObject
        } catch (_: Exception) {
            return
        }

        if (root.containsKey("setupComplete") && !isSetupDone) {
            isSetupDone = true
            audioEngine.startPlayback()
            audioEngine.startCapture(
                scope = scope,
                onPcmChunk = { pcm ->
                    val b64 = Base64.encodeToString(pcm, Base64.NO_WRAP)
                    val msg = buildJsonObject {
                        putJsonObject("realtimeInput") {
                            putJsonObject("audio") {
                                put("mimeType", "audio/pcm;rate=16000")
                                put("data", b64)
                            }
                        }
                    }
                    ws.send(msg.toString())
                },
                onError = { err ->
                    scope.launch(Dispatchers.Main) { onError(err) }
                },
            )
            scope.launch(Dispatchers.Main) {
                onMoodChange(CharacterMood.LISTENING)
                onConnected()
            }
            return
        }

        val serverContent = root["serverContent"]?.jsonObject
        if (serverContent != null) {
            val interrupted = serverContent["interrupted"]?.jsonPrimitive?.booleanOrNull == true
            if (interrupted) {
                audioEngine.interruptPlayback()
                scope.launch(Dispatchers.Main) { onSpeakingChange(false) }
            }

            val parts = serverContent["modelTurn"]
                ?.jsonObject
                ?.get("parts")
                ?.jsonArray

            if (parts != null) {
                var playedAudio = false
                for (partEl in parts) {
                    val partObj = partEl.jsonObject
                    val inlineData = partObj["inlineData"]?.jsonObject
                    val b64Audio = inlineData?.get("data")?.jsonPrimitive?.content
                    if (!b64Audio.isNullOrEmpty()) {
                        val pcmBytes = Base64.decode(b64Audio, Base64.DEFAULT)
                        audioEngine.writePlaybackPcm(pcmBytes)
                        playedAudio = true
                    }
                }
                if (playedAudio) {
                    scope.launch(Dispatchers.Main) { onSpeakingChange(true) }
                }
            }

            if (serverContent["turnComplete"]?.jsonPrimitive?.booleanOrNull == true) {
                scope.launch(Dispatchers.Main) { onSpeakingChange(false) }
            }

            val inText = serverContent["inputTranscription"]
                ?.jsonObject
                ?.get("text")
                ?.jsonPrimitive
                ?.content
            if (!inText.isNullOrBlank()) {
                scope.launch(Dispatchers.Main) { onTranscript(true, inText) }
            }

            val outText = serverContent["outputTranscription"]
                ?.jsonObject
                ?.get("text")
                ?.jsonPrimitive
                ?.content
            if (!outText.isNullOrBlank()) {
                scope.launch(Dispatchers.Main) { onTranscript(false, outText) }
            }
        }

        val toolCall = root["toolCall"]?.jsonObject
        val functionCalls = toolCall?.get("functionCalls")?.jsonArray
        if (functionCalls != null) {
            handleToolCalls(ws, functionCalls)
        }
    }

    private fun handleToolCalls(ws: WebSocket, functionCalls: JsonArray) {
        val responses = buildJsonArray {
            for (el in functionCalls) {
                val fc = el.jsonObject
                val id = fc["id"]?.jsonPrimitive?.content ?: ""
                val name = fc["name"]?.jsonPrimitive?.content ?: ""
                if (name == "set_character_mood") {
                    val moodStr = fc["args"]?.jsonObject?.get("mood")?.jsonPrimitive?.content
                    val mood = CharacterMood.fromWireName(moodStr)
                    if (mood != null) {
                        scope.launch(Dispatchers.Main) { onMoodChange(mood) }
                    }
                }
                add(
                    buildJsonObject {
                        put("id", id)
                        put("name", name)
                        putJsonObject("response") {
                            put("ok", true)
                        }
                    },
                )
            }
        }

        val reply = buildJsonObject {
            putJsonObject("toolResponse") {
                put("functionResponses", responses)
            }
        }
        ws.send(reply.toString())
    }
}
