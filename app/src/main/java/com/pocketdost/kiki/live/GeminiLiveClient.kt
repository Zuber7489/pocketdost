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
    private val onVoiceAmplitude: (Float) -> Unit = {},
    private val onMicAmplitude: (Float) -> Unit = {},
    private val onMoodChange: (CharacterMood) -> Unit,
    private val onReaction: (String) -> Unit = {},
    private val onSaveMemory: (String) -> Unit = {},
    private val onActivityChange: (String) -> Unit = {},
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

    fun connect(systemPrompt: String, voiceName: String = "Sulafat") {
        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isEmpty() || apiKey == "your_gemini_api_key_here") {
            onError("GEMINI_API_KEY is missing in .env")
            return
        }

        disconnect(notify = false)
        val url =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$apiKey"
        val request = Request.Builder().url(url).build()

        webSocket = httpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    if (ws !== webSocket) return
                    val setupPayload = buildSetupJson(systemPrompt, voiceName)
                    ws.send(setupPayload)
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    if (ws !== webSocket) return
                    handleServerMessage(ws, text)
                }

                override fun onMessage(ws: WebSocket, bytes: ByteString) {
                    if (ws !== webSocket) return
                    handleServerMessage(ws, bytes.utf8())
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    if (ws !== webSocket) return
                    scope.launch(Dispatchers.Main) {
                        onError(t.message ?: "Live WebSocket connection failed")
                        cleanup(notify = true)
                    }
                }

                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    if (ws !== webSocket) return
                    scope.launch(Dispatchers.Main) {
                        cleanup(notify = true)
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

    fun disconnect(notify: Boolean = true) {
        val existing = webSocket
        webSocket = null
        existing?.close(1000, "User ended voice session")
        cleanup(notify = notify)
    }

    private fun cleanup(notify: Boolean) {
        isSetupDone = false
        webSocket = null
        audioEngine.stopCapture()
        audioEngine.stopPlayback()
        onSpeakingChange(false)
        if (notify) {
            onDisconnected()
        }
    }

    private fun buildSetupJson(systemPrompt: String, voiceName: String): String {
        val payload = buildJsonObject {
            putJsonObject("setup") {
                put("model", "models/${BuildConfig.GEMINI_LIVE_MODEL}")
                putJsonObject("generationConfig") {
                    putJsonArray("responseModalities") {
                        add(JsonPrimitive("AUDIO"))
                    }
                    putJsonObject("speechConfig") {
                        putJsonObject("voiceConfig") {
                            putJsonObject("prebuiltVoiceConfig") {
                                put("voiceName", voiceName)
                            }
                        }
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
                                            "Silently updates Kiki's on-screen 3D expression and mood when the emotional tone shifts.",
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
                                add(
                                    buildJsonObject {
                                        put("name", "perform_reaction")
                                        put(
                                            "description",
                                            "Silently triggers a live 3D animation reaction on Kiki's body when reacting or when the user asks Kiki to laugh, wave, dance, drink coffee, read, work, send hearts, or nap.",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("reaction") {
                                                    put("type", "STRING")
                                                    putJsonArray("enum") {
                                                        listOf(
                                                            "laugh",
                                                            "wave",
                                                            "flex",
                                                            "coffee",
                                                            "music",
                                                            "work",
                                                            "book",
                                                            "hearts",
                                                            "nap",
                                                            "none",
                                                        ).forEach { add(JsonPrimitive(it)) }
                                                    }
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("reaction"))
                                            }
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "save_memory")
                                        put(
                                            "description",
                                            "Silently remembers a meaningful personal fact, preference, or upcoming event shared by the user.",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("fact") {
                                                    put("type", "STRING")
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("fact"))
                                            }
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "set_activity")
                                        put(
                                            "description",
                                            "Silently switches Kiki's 3D idle activity when user wants to study/focus or hang out casually.",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("activity") {
                                                    put("type", "STRING")
                                                    putJsonArray("enum") {
                                                        add(JsonPrimitive("casual"))
                                                        add(JsonPrimitive("focus_work"))
                                                    }
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("activity"))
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
                onMicAmplitude = { amp ->
                    scope.launch(Dispatchers.Main) { onMicAmplitude(amp) }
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
                scope.launch(Dispatchers.Main) {
                    onVoiceAmplitude(0f)
                    onSpeakingChange(false)
                }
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
                        audioEngine.writePlaybackPcm(pcmBytes) { amp ->
                            scope.launch(Dispatchers.Main) { onVoiceAmplitude(amp) }
                        }
                        playedAudio = true
                    }
                }
                if (playedAudio) {
                    scope.launch(Dispatchers.Main) { onSpeakingChange(true) }
                }
            }

            if (serverContent["turnComplete"]?.jsonPrimitive?.booleanOrNull == true) {
                scope.launch(Dispatchers.Main) {
                    onVoiceAmplitude(0f)
                    onSpeakingChange(false)
                }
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
                when (name) {
                    "set_character_mood" -> {
                        val moodStr = fc["args"]?.jsonObject?.get("mood")?.jsonPrimitive?.content
                        val mood = CharacterMood.fromWireName(moodStr)
                        if (mood != null) {
                            scope.launch(Dispatchers.Main) { onMoodChange(mood) }
                        }
                    }
                    "perform_reaction" -> {
                        val reaction = fc["args"]?.jsonObject?.get("reaction")?.jsonPrimitive?.content?.trim()
                        if (!reaction.isNullOrEmpty()) {
                            scope.launch(Dispatchers.Main) { onReaction(reaction.lowercase()) }
                        }
                    }
                    "save_memory" -> {
                        val fact = fc["args"]?.jsonObject?.get("fact")?.jsonPrimitive?.content?.trim()
                        if (!fact.isNullOrEmpty()) {
                            scope.launch(Dispatchers.Main) { onSaveMemory(fact) }
                        }
                    }
                    "set_activity" -> {
                        val act = fc["args"]?.jsonObject?.get("activity")?.jsonPrimitive?.content?.trim()
                        if (!act.isNullOrEmpty()) {
                            scope.launch(Dispatchers.Main) { onActivityChange(act) }
                        }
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
