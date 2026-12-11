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
    private val onDisconnected: (reason: String?) -> Unit,
    private val onSpeakingChange: (Boolean) -> Unit,
    private val onTurnComplete: () -> Unit = {},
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
    private var lastSystemPrompt: String = ""
    private var lastVoiceName: String = "Sulafat"
    private var captureMicActive: Boolean = true
    private var resumptionHandle: String? = null
    private var userInitiatedClose: Boolean = false
    private var turnHadAudio: Boolean = false

    fun connect(systemPrompt: String, voiceName: String = "Sulafat", captureMic: Boolean = true) {
        connectInternal(systemPrompt, voiceName, captureMic, preserveResumption = false)
    }

    fun reconnectPreservingSession(systemPrompt: String, voiceName: String = "Sulafat", captureMic: Boolean = true) {
        connectInternal(systemPrompt, voiceName, captureMic, preserveResumption = true)
    }

    private fun connectInternal(
        systemPrompt: String,
        voiceName: String,
        captureMic: Boolean,
        preserveResumption: Boolean,
    ) {
        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isEmpty() || apiKey == "your_gemini_api_key_here") {
            onError("GEMINI_API_KEY is missing in .env")
            return
        }

        lastSystemPrompt = systemPrompt
        lastVoiceName = voiceName
        captureMicActive = captureMic
        if (!preserveResumption) {
            resumptionHandle = null
        }
        openSocket(apiKey, systemPrompt, voiceName, resumeHandle = resumptionHandle)
    }

    private fun openSocket(apiKey: String, systemPrompt: String, voiceName: String, resumeHandle: String?) {
        disconnectInternal(notify = false, clearResumption = false, reason = null)
        userInitiatedClose = false
        turnHadAudio = false
        val url =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$apiKey"
        val request = Request.Builder().url(url).build()

        webSocket = httpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    if (ws !== webSocket) return
                    val setupPayload = buildSetupJson(systemPrompt, voiceName, resumeHandle)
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
                    val msg = t.message ?: "Live WebSocket connection failed"
                    scope.launch(Dispatchers.Main) {
                        onError(msg)
                        cleanup(notify = true, reason = msg)
                    }
                }

                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    if (ws !== webSocket) return
                    val notice = if (userInitiatedClose || code == 1000 && reason == "User ended voice session") {
                        null
                    } else {
                        "Session paused — tap mic or say Kiki"
                    }
                    scope.launch(Dispatchers.Main) {
                        cleanup(notify = true, reason = notice)
                    }
                }
            },
        )
    }

    fun setCaptureEnabled(enabled: Boolean) {
        captureMicActive = enabled
        val ws = webSocket
        if (!isSetupDone || ws == null) return
        if (enabled) {
            startMicCapture(ws)
        } else {
            audioEngine.stopCapture()
            scope.launch(Dispatchers.Main) { onMicAmplitude(0f) }
        }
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
        userInitiatedClose = true
        disconnectInternal(notify = notify, clearResumption = true, reason = null)
    }

    private fun disconnectInternal(notify: Boolean, clearResumption: Boolean, reason: String?) {
        if (clearResumption) {
            resumptionHandle = null
        }
        val existing = webSocket
        webSocket = null
        existing?.close(1000, "User ended voice session")
        cleanup(notify = notify, reason = reason)
    }

    private fun cleanup(notify: Boolean, reason: String?) {
        isSetupDone = false
        turnHadAudio = false
        webSocket = null
        audioEngine.stopCapture()
        audioEngine.stopPlayback()
        onVoiceAmplitude(0f)
        onSpeakingChange(false)
        if (notify) {
            onDisconnected(reason)
        }
    }

    private fun buildSetupJson(systemPrompt: String, voiceName: String, resumeHandle: String?): String {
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
                putJsonObject("contextWindowCompression") {
                    putJsonObject("slidingWindow") {}
                }
                putJsonObject("sessionResumption") {
                    if (!resumeHandle.isNullOrBlank()) {
                        put("handle", resumeHandle)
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
                                            "Silently triggers a live 3D animation reaction on Kiki's body when reacting or when the user asks Kiki to laugh, wave, flex, stretch, eat a snack, paint, celebrate, act shy, dance, drink coffee, read, work, wear a stethoscope (doctor), send hearts, or nap.",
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
                                                            "stretch",
                                                            "eat",
                                                            "paint",
                                                            "celebrate",
                                                            "shy",
                                                            "coffee",
                                                            "music",
                                                            "work",
                                                            "book",
                                                            "doctor",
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
                                                        add(JsonPrimitive("doctor"))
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
                putJsonObject("inputAudioTranscription") {
                    putJsonArray("languageCodes") {
                        add(JsonPrimitive("en-IN"))
                        add(JsonPrimitive("hi-IN"))
                    }
                    putJsonArray("customVocabulary") {
                        add(JsonPrimitive("Kiki"))
                        add(JsonPrimitive("Pocket Dost"))
                    }
                }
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
            audioEngine.startPlayback(
                scope = scope,
                onVoiceAmplitude = { amp ->
                    scope.launch(Dispatchers.Main) { onVoiceAmplitude(amp) }
                },
                onPlaybackDrained = {
                    scope.launch(Dispatchers.Main) {
                        onVoiceAmplitude(0f)
                        onSpeakingChange(false)
                    }
                },
            )
            if (captureMicActive) {
                startMicCapture(ws)
            }
            scope.launch(Dispatchers.Main) {
                onMoodChange(CharacterMood.LISTENING)
                onConnected()
            }
            return
        }

        val resumptionUpdate = root["sessionResumptionUpdate"]?.jsonObject
        if (resumptionUpdate != null) {
            val resumable = resumptionUpdate["resumable"]?.jsonPrimitive?.booleanOrNull == true
            val newHandle = resumptionUpdate["newHandle"]?.jsonPrimitive?.content
            if (resumable && !newHandle.isNullOrBlank()) {
                resumptionHandle = newHandle
            }
        }

        if (root.containsKey("goAway")) {
            val apiKey = BuildConfig.GEMINI_API_KEY.trim()
            val handle = resumptionHandle
            if (apiKey.isNotBlank() && !handle.isNullOrBlank()) {
                scope.launch(Dispatchers.Main) {
                    openSocket(apiKey, lastSystemPrompt, lastVoiceName, handle)
                }
                return
            }
        }

        val serverContent = root["serverContent"]?.jsonObject
        if (serverContent != null) {
            val interrupted = serverContent["interrupted"]?.jsonPrimitive?.booleanOrNull == true
            if (interrupted) {
                turnHadAudio = false
                audioEngine.interruptPlayback()
                scope.launch(Dispatchers.Main) {
                    onVoiceAmplitude(0f)
                    onSpeakingChange(false)
                    onTurnComplete()
                }
            }

            val parts = serverContent["modelTurn"]
                ?.jsonObject
                ?.get("parts")
                ?.jsonArray

            if (parts != null) {
                var queuedAudio = false
                for (partEl in parts) {
                    val partObj = partEl.jsonObject
                    val inlineData = partObj["inlineData"]?.jsonObject
                    val b64Audio = inlineData?.get("data")?.jsonPrimitive?.content
                    if (!b64Audio.isNullOrEmpty()) {
                        val pcmBytes = Base64.decode(b64Audio, Base64.DEFAULT)
                        audioEngine.enqueuePlaybackPcm(pcmBytes)
                        queuedAudio = true
                        turnHadAudio = true
                    }
                }
                if (queuedAudio) {
                    scope.launch(Dispatchers.Main) { onSpeakingChange(true) }
                }
            }

            val inText = serverContent["inputTranscription"]
                ?.jsonObject
                ?.get("text")
                ?.jsonPrimitive
                ?.content
            if (!inText.isNullOrEmpty()) {
                scope.launch(Dispatchers.Main) { onTranscript(true, inText) }
            }

            val outText = serverContent["outputTranscription"]
                ?.jsonObject
                ?.get("text")
                ?.jsonPrimitive
                ?.content
            if (!outText.isNullOrEmpty()) {
                scope.launch(Dispatchers.Main) { onTranscript(false, outText) }
            }

            if (serverContent["turnComplete"]?.jsonPrimitive?.booleanOrNull == true) {
                if (turnHadAudio) {
                    turnHadAudio = false
                    audioEngine.markTurnAudioComplete()
                } else {
                    scope.launch(Dispatchers.Main) {
                        onVoiceAmplitude(0f)
                        onSpeakingChange(false)
                    }
                }
                scope.launch(Dispatchers.Main) { onTurnComplete() }
            }
        }

        val toolCall = root["toolCall"]?.jsonObject
        val functionCalls = toolCall?.get("functionCalls")?.jsonArray
        if (functionCalls != null) {
            handleToolCalls(ws, functionCalls)
        }
    }

    private fun startMicCapture(ws: WebSocket) {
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
