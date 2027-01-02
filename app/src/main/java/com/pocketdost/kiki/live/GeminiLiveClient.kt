package com.pocketdost.kiki.live

import android.util.Base64
import android.util.Log
import com.pocketdost.kiki.BuildConfig
import com.pocketdost.kiki.audio.PcmAudioEngine
import com.pocketdost.kiki.model.CharacterMood
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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
    private val onSetTimer: (minutes: Int, label: String) -> Unit = { _, _ -> },
    private val onSetAlarm: (hour: Int, minute: Int, label: String) -> Boolean = { _, _, _ -> false },
    private val onAddTask: (text: String) -> Unit = {},
    private val onCompleteTask: (text: String) -> Boolean = { false },
    private val onListTasks: () -> String = { "No tasks saved right now." },
    private val onOpenApp: (appName: String) -> Boolean = { false },
    private val onPlayMusic: (query: String, app: String) -> Boolean = { _, _ -> false },
    private val onSearchYouTube: (query: String) -> Boolean = { false },
    private val onNavigateMaps: (origin: String, destination: String) -> Boolean = { _, _ -> false },
    private val onOpenBrowserSearch: (query: String) -> Boolean = { false },
    private val onTranscript: (isUser: Boolean, text: String) -> Unit,
    private val onError: (String) -> Unit,
    private val apiKeyProvider: () -> String = { BuildConfig.GEMINI_API_KEY.trim() },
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
    private var reconnectAttempts: Int = 0
    private val maxReconnectAttempts: Int = 3
    private var setupTimeoutJob: Job? = null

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
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isEmpty() || apiKey == "your_gemini_api_key_here") {
            onError("Add your Gemini API key in Settings to start voice chat.")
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
                    Log.d("GeminiLive", "onOpen: sending setup")
                    val setupPayload = buildSetupJson(systemPrompt, voiceName, resumeHandle)
                    ws.send(setupPayload)
                    setupTimeoutJob?.cancel()
                    setupTimeoutJob = scope.launch(Dispatchers.Main) {
                        delay(12_000L)
                        if (ws === webSocket && !isSetupDone) {
                            Log.e("GeminiLive", "setupComplete timeout after 12s")
                            onError("Connection timed out — tap mic to retry")
                            disconnectInternal(notify = true, clearResumption = true, reason = "Connection timed out")
                        }
                    }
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
                    setupTimeoutJob?.cancel()
                    val msg = t.message ?: "Live WebSocket connection failed"
                    Log.e("GeminiLive", "onFailure: $msg (code=${response?.code})")
                    scope.launch(Dispatchers.Main) {
                        if (!userInitiatedClose && isSetupDone && reconnectAttempts < maxReconnectAttempts) {
                            reconnectAttempts += 1
                            val waitMs = reconnectAttempts * 1200L
                            cleanup(notify = false, reason = null)
                            delay(waitMs)
                            if (!userInitiatedClose) {
                                openSocket(apiKey, lastSystemPrompt, lastVoiceName, resumeHandle = resumptionHandle)
                            }
                            return@launch
                        }
                        onError(msg)
                        cleanup(notify = true, reason = msg)
                    }
                }

                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    if (ws !== webSocket) return
                    setupTimeoutJob?.cancel()
                    Log.d("GeminiLive", "onClosed: code=$code reason=$reason")
                    val notice = when {
                        userInitiatedClose || (code == 1000 && reason == "User ended voice session") -> null
                        reason.isNotBlank() -> reason
                        else -> "Session paused — tap mic or say Kiki"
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

    fun sendImageFrame(jpegBytes: ByteArray): Boolean {
        val ws = webSocket ?: return false
        if (!isSetupDone || jpegBytes.isEmpty()) return false
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val payload = buildJsonObject {
            putJsonObject("realtimeInput") {
                putJsonObject("video") {
                    put("mimeType", "image/jpeg")
                    put("data", b64)
                }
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
        setupTimeoutJob?.cancel()
        setupTimeoutJob = null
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
                                add(
                                    buildJsonObject {
                                        put("name", "set_timer")
                                        put(
                                            "description",
                                            "Silently starts an on-screen countdown timer or reminder when the user asks to set a timer, Pomodoro, or reminder in minutes.",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("minutes") {
                                                    put("type", "INTEGER")
                                                    put("description", "Duration in minutes (1 to 180)")
                                                }
                                                putJsonObject("label") {
                                                    put("type", "STRING")
                                                    put("description", "Short label like Study, Water, Break, or Chai")
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("minutes"))
                                                add(JsonPrimitive("label"))
                                            }
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "set_alarm")
                                        put(
                                            "description",
                                            "Sets a real alarm in the user's Android Clock app at a specific time (24-hour format). Always use this when the user asks to set an alarm (e.g. 'subah 7 baje ka alarm laga', 'set alarm for 6:30 AM').",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("hour") {
                                                    put("type", "INTEGER")
                                                    put("description", "Hour in 24-hour format (0 to 23)")
                                                }
                                                putJsonObject("minute") {
                                                    put("type", "INTEGER")
                                                    put("description", "Minute (0 to 59)")
                                                }
                                                putJsonObject("label") {
                                                    put("type", "STRING")
                                                    put("description", "Short label like Wake up, Gym, or Medicine")
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("hour"))
                                                add(JsonPrimitive("minute"))
                                                add(JsonPrimitive("label"))
                                            }
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "add_task")
                                        put(
                                            "description",
                                            "Silently adds a short to-do item, note, or task requested by the user to their Kiki task list.",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("text") {
                                                    put("type", "STRING")
                                                    put("description", "Short task or reminder note")
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("text"))
                                            }
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "complete_task")
                                        put(
                                            "description",
                                            "Marks a matching task from the user's Kiki task list as completed.",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("text") {
                                                    put("type", "STRING")
                                                    put("description", "Task keyword or text to mark done")
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("text"))
                                            }
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "list_tasks")
                                        put(
                                            "description",
                                            "Returns the user's current saved tasks/to-dos so Kiki can read them out loud.",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {}
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "open_app")
                                        put(
                                            "description",
                                            "Opens ANY installed app on the user's Android phone by name (Clock, Alarm, Calculator, Camera, Gallery, Photos, Phone, Messages, Contacts, Settings, Calendar, Maps, YouTube, WhatsApp, Spotify, Instagram, Chrome, Gmail, Telegram, Paytm, PhonePe, Swiggy, Zomato, etc.). Always call this whenever the user asks to open any app.",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("app_name") {
                                                    put("type", "STRING")
                                                    put("description", "Simple English name of the app, e.g. Clock, Calculator, WhatsApp")
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("app_name"))
                                            }
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "play_music")
                                        put(
                                            "description",
                                            "Plays or searches for a song, artist, playlist, or genre in Spotify / YouTube Music / YouTube (e.g. 'play Kesariya on Spotify', 'Arijit Singh ke gaane chalao', 'play lofi music').",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("query") {
                                                    put("type", "STRING")
                                                    put("description", "Song, artist, or playlist name")
                                                }
                                                putJsonObject("app") {
                                                    put("type", "STRING")
                                                    put("description", "Optional app hint: spotify, ytmusic, or youtube")
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("query"))
                                            }
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "search_youtube")
                                        put(
                                            "description",
                                            "Opens YouTube and searches/plays a specific video, tutorial, or channel (e.g. 'YouTube par React tutorial dikhao', 'open Demon Slayer trailer on YouTube').",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("query") {
                                                    put("type", "STRING")
                                                    put("description", "Video search query")
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("query"))
                                            }
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "navigate_maps")
                                        put(
                                            "description",
                                            "Opens Google Maps for directions between two places OR to search a single place (e.g. 'Khajrana to Mumbai route dikhao', 'search Rajwada Indore on maps').",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("origin") {
                                                    put("type", "STRING")
                                                    put("description", "Starting place (optional, leave empty for current location or single place search)")
                                                }
                                                putJsonObject("destination") {
                                                    put("type", "STRING")
                                                    put("description", "Destination or place name to search on Maps")
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("destination"))
                                            }
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "open_browser_search")
                                        put(
                                            "description",
                                            "Opens the phone's web browser (Chrome) on Google Search for a query when the user explicitly asks to search/open it on Google or Chrome.",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("query") {
                                                    put("type", "STRING")
                                                    put("description", "Search query to open in browser")
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("query"))
                                            }
                                        }
                                    },
                                )
                                add(
                                    buildJsonObject {
                                        put("name", "web_search")
                                        put(
                                            "description",
                                            "Searches live web/news/weather ONLY for factual questions (weather, latest news, cricket scores, prices, dates). NEVER call web_search when the user asks to open or launch an app — call open_app instead.",
                                        )
                                        putJsonObject("parameters") {
                                            put("type", "OBJECT")
                                            putJsonObject("properties") {
                                                putJsonObject("query") {
                                                    put("type", "STRING")
                                                    put("description", "Short, clear Google search query")
                                                }
                                            }
                                            putJsonArray("required") {
                                                add(JsonPrimitive("query"))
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
            setupTimeoutJob?.cancel()
            setupTimeoutJob = null
            isSetupDone = true
            reconnectAttempts = 0
            Log.d("GeminiLive", "setupComplete received")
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
            val apiKey = apiKeyProvider().trim()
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
        val searchCalls = functionCalls.mapNotNull { el ->
            val fc = el.jsonObject
            if (fc["name"]?.jsonPrimitive?.content == "web_search") fc else null
        }

        if (searchCalls.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                val responses = buildJsonArray {
                    for (el in functionCalls) {
                        val fc = el.jsonObject
                        val id = fc["id"]?.jsonPrimitive?.content ?: ""
                        val name = fc["name"]?.jsonPrimitive?.content ?: ""
                        if (name == "web_search") {
                            val query = fc["args"]?.jsonObject?.get("query")?.jsonPrimitive?.content?.trim().orEmpty()
                            val resultText = runGoogleSearch(query)
                            add(
                                buildJsonObject {
                                    put("id", id)
                                    put("name", name)
                                    putJsonObject("response") {
                                        put("result", resultText)
                                    }
                                },
                            )
                        } else {
                            add(handleSingleToolCall(fc, id, name))
                        }
                    }
                }
                val reply = buildJsonObject {
                    putJsonObject("toolResponse") {
                        put("functionResponses", responses)
                    }
                }
                ws.send(reply.toString())
            }
            return
        }

        val responses = buildJsonArray {
            for (el in functionCalls) {
                val fc = el.jsonObject
                val id = fc["id"]?.jsonPrimitive?.content ?: ""
                val name = fc["name"]?.jsonPrimitive?.content ?: ""
                add(handleSingleToolCall(fc, id, name))
            }
        }

        val reply = buildJsonObject {
            putJsonObject("toolResponse") {
                put("functionResponses", responses)
            }
        }
        ws.send(reply.toString())
    }

    private fun handleSingleToolCall(fc: JsonObject, id: String, name: String): JsonObject {
        return when (name) {
            "set_character_mood" -> {
                val moodStr = fc["args"]?.jsonObject?.get("mood")?.jsonPrimitive?.content
                val mood = CharacterMood.fromWireName(moodStr)
                if (mood != null) scope.launch(Dispatchers.Main) { onMoodChange(mood) }
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", true) } }
            }
            "perform_reaction" -> {
                val reaction = fc["args"]?.jsonObject?.get("reaction")?.jsonPrimitive?.content?.trim()
                if (!reaction.isNullOrEmpty()) scope.launch(Dispatchers.Main) { onReaction(reaction.lowercase()) }
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", true) } }
            }
            "save_memory" -> {
                val fact = fc["args"]?.jsonObject?.get("fact")?.jsonPrimitive?.content?.trim()
                if (!fact.isNullOrEmpty()) scope.launch(Dispatchers.Main) { onSaveMemory(fact) }
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", true) } }
            }
            "set_activity" -> {
                val act = fc["args"]?.jsonObject?.get("activity")?.jsonPrimitive?.content?.trim()
                if (!act.isNullOrEmpty()) scope.launch(Dispatchers.Main) { onActivityChange(act) }
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", true) } }
            }
            "set_timer" -> {
                val mins = fc["args"]?.jsonObject?.get("minutes")?.jsonPrimitive?.content?.toIntOrNull()
                val label = fc["args"]?.jsonObject?.get("label")?.jsonPrimitive?.content?.trim().orEmpty().ifEmpty { "Timer" }
                if (mins != null && mins in 1..180) scope.launch(Dispatchers.Main) { onSetTimer(mins, label) }
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", true) } }
            }
            "set_alarm" -> {
                val hour = fc["args"]?.jsonObject?.get("hour")?.jsonPrimitive?.content?.toIntOrNull()
                val minute = fc["args"]?.jsonObject?.get("minute")?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                val label = fc["args"]?.jsonObject?.get("label")?.jsonPrimitive?.content?.trim().orEmpty().ifEmpty { "Kiki Alarm" }
                val ok = if (hour != null && hour in 0..23 && minute in 0..59) {
                    onSetAlarm(hour, minute, label)
                } else {
                    false
                }
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", ok) } }
            }
            "add_task" -> {
                val text = fc["args"]?.jsonObject?.get("text")?.jsonPrimitive?.content?.trim()
                if (!text.isNullOrEmpty()) scope.launch(Dispatchers.Main) { onAddTask(text) }
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", true) } }
            }
            "complete_task" -> {
                val text = fc["args"]?.jsonObject?.get("text")?.jsonPrimitive?.content?.trim().orEmpty()
                val ok = if (text.isNotEmpty()) onCompleteTask(text) else false
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", ok) } }
            }
            "list_tasks" -> {
                val summary = onListTasks()
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("tasks", summary) } }
            }
            "open_app" -> {
                val appName = fc["args"]?.jsonObject?.get("app_name")?.jsonPrimitive?.content?.trim().orEmpty()
                val opened = if (appName.isNotEmpty()) onOpenApp(appName) else false
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", opened) } }
            }
            "play_music" -> {
                val query = fc["args"]?.jsonObject?.get("query")?.jsonPrimitive?.content?.trim().orEmpty()
                val app = fc["args"]?.jsonObject?.get("app")?.jsonPrimitive?.content?.trim().orEmpty()
                val ok = if (query.isNotEmpty()) onPlayMusic(query, app) else false
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", ok) } }
            }
            "search_youtube" -> {
                val query = fc["args"]?.jsonObject?.get("query")?.jsonPrimitive?.content?.trim().orEmpty()
                val ok = if (query.isNotEmpty()) onSearchYouTube(query) else false
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", ok) } }
            }
            "navigate_maps" -> {
                val origin = fc["args"]?.jsonObject?.get("origin")?.jsonPrimitive?.content?.trim().orEmpty()
                val dest = fc["args"]?.jsonObject?.get("destination")?.jsonPrimitive?.content?.trim().orEmpty()
                val ok = if (dest.isNotEmpty()) onNavigateMaps(origin, dest) else false
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", ok) } }
            }
            "open_browser_search" -> {
                val query = fc["args"]?.jsonObject?.get("query")?.jsonPrimitive?.content?.trim().orEmpty()
                val ok = if (query.isNotEmpty()) onOpenBrowserSearch(query) else false
                buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", ok) } }
            }
            else -> buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("ok", true) } }
        }
    }

    private fun runGoogleSearch(query: String): String {
        val q = query.trim()
        if (q.isBlank()) return "Empty search query."
        val lower = q.lowercase()

        // 1. Live weather via free wttr.in endpoint
        val isWeather = listOf("weather", "mausam", "temperature", "temp ", "rain", "barish", "forecast", "humidity").any { it in lower }
        if (isWeather) {
            val city = extractCityFromWeatherQuery(q)
            val encodedCity = java.net.URLEncoder.encode(city, "UTF-8")
            val weatherUrl = if (city.isNotBlank()) "https://wttr.in/$encodedCity?format=3" else "https://wttr.in/?format=3"
            val weatherRes = fetchPlainText(weatherUrl)
            if (!weatherRes.isNullOrBlank()) {
                Log.d("GeminiLive", "wttr.in OK: $weatherRes")
                return "Current live weather: $weatherRes"
            }
        }

        // 2. Live news / headlines / topics via Google News RSS (free, instant, India-aware)
        val isGeneralNews = listOf("latest news", "today news", "news today", "headlines", "breaking news", "aaj ki news", "taza khabar").any { it in lower }
        val rssUrl = if (isGeneralNews) {
            "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en"
        } else {
            val encoded = java.net.URLEncoder.encode(q, "UTF-8")
            "https://news.google.com/rss/search?q=$encoded&hl=en-IN&gl=IN&ceid=IN:en"
        }
        val rssTitles = fetchGoogleNewsHeadlines(rssUrl, limit = 4)
        if (rssTitles.isNotEmpty()) {
            val joined = rssTitles.joinToString(" | ")
            Log.d("GeminiLive", "Google News RSS OK: $joined")
            return "Live results from Google News: $joined"
        }

        // 3. Fallback to Gemini REST google_search grounding (uses gemini-3.8-flash if quota permits)
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isNotEmpty()) {
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=$apiKey"
            val bodyJson = buildJsonObject {
                putJsonArray("contents") {
                    add(
                        buildJsonObject {
                            putJsonArray("parts") {
                                add(buildJsonObject { put("text", "Give a crisp 2-sentence factual answer with latest info for: $q") })
                            }
                        },
                    )
                }
                putJsonArray("tools") {
                    add(buildJsonObject { putJsonObject("google_search") {} })
                }
            }
            val geminiRes = runCatching {
                val req = Request.Builder()
                    .url(endpoint)
                    .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        Log.e("GeminiLive", "web_search gemini HTTP ${resp.code}")
                        return@use null
                    }
                    val root = json.parseToJsonElement(raw).jsonObject
                    root["candidates"]?.jsonArray
                        ?.firstOrNull()?.jsonObject
                        ?.get("content")?.jsonObject
                        ?.get("parts")?.jsonArray
                        ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content }
                        ?.joinToString(" ")
                        ?.trim()
                }
            }.getOrNull()
            if (!geminiRes.isNullOrBlank()) return geminiRes
        }

        return "Could not fetch live search info right now."
    }

    private fun extractCityFromWeatherQuery(raw: String): String {
        val cleaned = raw
            .replace(Regex("(?i)\\b(weather|in|at|of|today|mausam|temperature|temp|forecast|ka|ki|ke|kaisa|hai|kya|bata|batao|live|current|now|humidity|rain|barish)\\b"), " ")
            .replace(Regex("[^a-zA-Z\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.take(32)
    }

    private fun fetchPlainText(url: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "curl/8.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()?.trim()?.takeIf { it.isNotBlank() && it.length < 200 }
            }
        }.getOrNull()
    }

    private fun fetchGoogleNewsHeadlines(rssUrl: String, limit: Int): List<String> {
        return runCatching {
            val req = Request.Builder()
                .url(rssUrl)
                .header("User-Agent", "Mozilla/5.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val xml = resp.body?.string().orEmpty()
                val itemRegex = Regex("<item>.*?<title>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</title>", RegexOption.DOT_MATCHES_ALL)
                itemRegex.findAll(xml)
                    .map { m ->
                        m.groupValues[1]
                            .replace("&amp;", "&")
                            .replace("&quot;", "\"")
                            .replace("&#39;", "'")
                            .replace("&apos;", "'")
                            .trim()
                    }
                    .filter { it.isNotBlank() }
                    .take(limit)
                    .toList()
            }
        }.getOrElse {
            Log.e("GeminiLive", "RSS fetch error: ${it.message}")
            emptyList()
        }
    }
}
