package com.pocketdost.kiki.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketdost.kiki.BuildConfig
import com.pocketdost.kiki.audio.PcmAudioEngine
import com.pocketdost.kiki.audio.VoicePreviewHelper
import com.pocketdost.kiki.audio.WakeWordEngine
import com.pocketdost.kiki.live.GeminiLiveClient
import com.pocketdost.kiki.model.ActiveMode
import com.pocketdost.kiki.model.CharacterMood
import com.pocketdost.kiki.model.ChatMessage
import com.pocketdost.kiki.model.KikiVoice
import com.pocketdost.kiki.model.SpeakerGain
import com.pocketdost.kiki.model.UserContext
import com.pocketdost.kiki.prompt.KikiPromptBuilder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class PocketDostUiState(
    val userContext: UserContext = UserContext(),
    val voice: KikiVoice = KikiVoice.SULAFAT,
    val previewingVoice: KikiVoice? = null,
    val speakerGain: SpeakerGain = SpeakerGain.BOOSTED,
    val showSubtitles: Boolean = true,
    val wakeWordEnabled: Boolean = true,
    val isWakeWordListening: Boolean = false,
    val isQuietTextMode: Boolean = false,
    val mood: CharacterMood = CharacterMood.HAPPY,
    val reaction: String = "none",
    val reactionSeq: Long = 0L,
    val messages: List<ChatMessage> = emptyList(),
    val isLiveConnected: Boolean = false,
    val isLiveConnecting: Boolean = false,
    val isSpeaking: Boolean = false,
    val voiceAmplitude: Float = 0f,
    val micAmplitude: Float = 0f,
    val sessionNotice: String? = null,
    val errorMessage: String? = null,
    val hasApiKey: Boolean = BuildConfig.GEMINI_API_KEY.isNotBlank() &&
        BuildConfig.GEMINI_API_KEY != "your_gemini_api_key_here",
)

class PocketDostViewModel(application: Application) : AndroidViewModel(application) {

    private companion object {
        const val KEY_USER_NAME = "user_name"
        const val KEY_VOICE_NAME = "voice_name"
        const val KEY_SPEAKER_GAIN = "speaker_gain"
        const val KEY_SHOW_SUBTITLES = "show_subtitles"
        const val KEY_WAKE_WORD_ENABLED = "wake_word_enabled"
        const val KEY_MEMORIES = "auto_memories"
        const val KEY_CHAT_HISTORY = "chat_history_v1"
    }

    private val jsonCodec = Json { ignoreUnknownKeys = true }
    private val prefs = application.getSharedPreferences("pocket_dost_prefs", Context.MODE_PRIVATE)
    private val promptBuilder = KikiPromptBuilder(application)
    private val audioEngine = PcmAudioEngine()
    private val wakeWordEngine = WakeWordEngine(application)
    private val voicePreviewHelper = VoicePreviewHelper(application)

    private var isInForeground = false
    private var hasMicPermission = false
    private var lastMoodToolAtMs = 0L
    private var pendingTypedText: String? = null
    private var activeTranscriptSpeakerIsUser: Boolean? = null
    private var noticeJob: Job? = null

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<PocketDostUiState> = _uiState.asStateFlow()

    init {
        audioEngine.playbackGain = _uiState.value.speakerGain.multiplier
    }

    private val liveClient = GeminiLiveClient(
        scope = viewModelScope,
        audioEngine = audioEngine,
        onConnected = {
            activeTranscriptSpeakerIsUser = null
            _uiState.update {
                it.copy(
                    isLiveConnected = true,
                    isLiveConnecting = false,
                    errorMessage = null,
                    sessionNotice = null,
                )
            }
            val queued = pendingTypedText
            if (!queued.isNullOrBlank()) {
                pendingTypedText = null
                sendTextNow(queued)
            }
        },
        onDisconnected = { reason ->
            activeTranscriptSpeakerIsUser = null
            _uiState.update {
                it.copy(
                    isLiveConnected = false,
                    isLiveConnecting = false,
                    isSpeaking = false,
                    isQuietTextMode = false,
                    voiceAmplitude = 0f,
                    micAmplitude = 0f,
                    userContext = it.userContext.copy(activeMode = ActiveMode.CHITCHAT),
                    reaction = "none",
                    reactionSeq = it.reactionSeq + 1L,
                )
            }
            if (!reason.isNullOrBlank()) {
                showSessionNotice(reason)
            }
            viewModelScope.launch {
                delay(250)
                syncWakeWordState()
            }
        },
        onSpeakingChange = { speaking ->
            _uiState.update {
                it.copy(
                    isSpeaking = speaking,
                    voiceAmplitude = if (speaking) it.voiceAmplitude else 0f,
                )
            }
        },
        onTurnComplete = {
            activeTranscriptSpeakerIsUser = null
        },
        onVoiceAmplitude = { amp ->
            _uiState.update { it.copy(voiceAmplitude = amp) }
        },
        onMicAmplitude = { amp ->
            _uiState.update { it.copy(micAmplitude = amp) }
        },
        onMoodChange = { nextMood ->
            lastMoodToolAtMs = System.currentTimeMillis()
            _uiState.update { it.copy(mood = nextMood) }
        },
        onReaction = { nextReaction ->
            _uiState.update {
                it.copy(
                    userContext = when (nextReaction) {
                        "doctor" -> it.userContext.copy(activeMode = ActiveMode.DOCTOR)
                        "none" -> it.userContext.copy(activeMode = ActiveMode.CHITCHAT)
                        else -> it.userContext
                    },
                    reaction = nextReaction,
                    reactionSeq = it.reactionSeq + 1L,
                )
            }
        },
        onSaveMemory = { fact ->
            saveAutoMemory(fact)
        },
        onActivityChange = { activity ->
            val mode = when (activity) {
                "focus_work" -> ActiveMode.STUDY_BUDDY
                "doctor" -> ActiveMode.DOCTOR
                else -> ActiveMode.CHITCHAT
            }
            val nextReaction = when (activity) {
                "focus_work" -> "work"
                "doctor" -> "doctor"
                else -> "none"
            }
            _uiState.update {
                it.copy(
                    userContext = it.userContext.copy(activeMode = mode),
                    reaction = nextReaction,
                    reactionSeq = it.reactionSeq + 1L,
                )
            }
        },
        onTranscript = { isUser, text ->
            appendMessage(isUser = isUser, text = text)
        },
        onError = { err ->
            pendingTypedText = null
            _uiState.update { it.copy(errorMessage = err, isLiveConnecting = false) }
        },
    )

    private fun loadInitialState(): PocketDostUiState {
        val userName = prefs.getString(KEY_USER_NAME, "Yaar")?.takeIf { it.isNotBlank() } ?: "Yaar"
        val voice = KikiVoice.fromWireName(prefs.getString(KEY_VOICE_NAME, null))
        val gain = SpeakerGain.fromName(prefs.getString(KEY_SPEAKER_GAIN, null))
        val showSubtitles = prefs.getBoolean(KEY_SHOW_SUBTITLES, true)
        val wakeWordEnabled = prefs.getBoolean(KEY_WAKE_WORD_ENABLED, true)
        val memRaw = prefs.getString(KEY_MEMORIES, null)
        val memories = memRaw?.split("\n")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val savedHistory = prefs.getString(KEY_CHAT_HISTORY, null)?.let { raw ->
            runCatching { jsonCodec.decodeFromString<List<ChatMessage>>(raw).takeLast(24) }.getOrNull()
        } ?: emptyList()

        return PocketDostUiState(
            userContext = UserContext(userName = userName, memories = memories),
            voice = voice,
            speakerGain = gain,
            showSubtitles = showSubtitles,
            wakeWordEnabled = wakeWordEnabled,
            messages = savedHistory,
        )
    }

    private fun showSessionNotice(message: String) {
        noticeJob?.cancel()
        _uiState.update { it.copy(sessionNotice = message) }
        noticeJob = viewModelScope.launch {
            delay(4200L)
            _uiState.update { cur ->
                if (cur.sessionNotice == message) cur.copy(sessionNotice = null) else cur
            }
        }
    }

    fun dismissSessionNotice() {
        noticeJob?.cancel()
        _uiState.update { it.copy(sessionNotice = null) }
    }

    private fun saveAutoMemory(fact: String) {
        _uiState.update { state ->
            val current = state.userContext.memories
            if (current.any { it.equals(fact, ignoreCase = true) }) return@update state
            val updated = (current + fact).takeLast(20)
            prefs.edit().putString(KEY_MEMORIES, updated.joinToString("\n")).apply()
            state.copy(userContext = state.userContext.copy(memories = updated))
        }
    }

    fun onForegroundStateChanged(inForeground: Boolean, micGranted: Boolean) {
        isInForeground = inForeground
        hasMicPermission = micGranted
        syncWakeWordState()
    }

    fun onMicPermissionGranted() {
        hasMicPermission = true
        syncWakeWordState()
    }

    fun setWakeWordEnabled(enabled: Boolean, micGranted: Boolean = hasMicPermission) {
        if (micGranted) hasMicPermission = true
        prefs.edit().putBoolean(KEY_WAKE_WORD_ENABLED, enabled).apply()
        _uiState.update { it.copy(wakeWordEnabled = enabled) }
        syncWakeWordState()
    }

    private fun syncWakeWordState() {
        val state = _uiState.value
        val shouldListen = isInForeground &&
            hasMicPermission &&
            state.wakeWordEnabled &&
            state.hasApiKey &&
            !state.isLiveConnected &&
            !state.isLiveConnecting

        if (shouldListen) {
            wakeWordEngine.start(
                scope = viewModelScope,
                onKeywordDetected = {
                    val cur = _uiState.value
                    if (!cur.isLiveConnected && !cur.isLiveConnecting) {
                        audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.WAKE)
                        _uiState.update { it.copy(mood = CharacterMood.EXCITED) }
                        startLiveSession(captureMic = true)
                    }
                },
                onStateChange = { listening ->
                    _uiState.update { it.copy(isWakeWordListening = listening) }
                },
            )
        } else {
            wakeWordEngine.stop(waitForRelease = false)
            _uiState.update { it.copy(isWakeWordListening = false) }
        }
    }

    fun updateUserName(rawName: String) {
        val sanitized = rawName.replace("\n", "").take(24)
        prefs.edit().putString(KEY_USER_NAME, sanitized.ifBlank { "Yaar" }).apply()
        _uiState.update { state ->
            state.copy(userContext = state.userContext.copy(userName = sanitized))
        }
    }

    fun selectVoice(voice: KikiVoice) {
        val changed = _uiState.value.voice != voice
        if (changed) {
            prefs.edit().putString(KEY_VOICE_NAME, voice.wireName).apply()
        }
        val wasLive = _uiState.value.isLiveConnected || _uiState.value.isLiveConnecting
        val wasQuiet = _uiState.value.isQuietTextMode
        _uiState.update {
            it.copy(
                voice = voice,
                previewingVoice = if (!wasLive) voice else null,
                isLiveConnected = if (changed) false else it.isLiveConnected,
                isLiveConnecting = if (changed) wasLive else it.isLiveConnecting,
                isSpeaking = if (changed) false else it.isSpeaking,
                voiceAmplitude = if (changed) 0f else it.voiceAmplitude,
            )
        }

        if (changed && wasLive) {
            wakeWordEngine.stop(waitForRelease = true)
            val state = _uiState.value
            liveClient.reconnectPreservingSession(
                systemPrompt = promptBuilder.build(state.userContext),
                voiceName = voice.wireName,
                captureMic = !wasQuiet,
            )
            showSessionNotice("Switched to ${voice.wireName} voice")
        } else if (!wasLive) {
            viewModelScope.launch {
                voicePreviewHelper.playPreview(voice.wireName) { err ->
                    _uiState.update { state ->
                        if (state.previewingVoice == voice) state.copy(previewingVoice = null) else state
                    }
                    if (!err.isNullOrBlank()) {
                        showSessionNotice(err)
                    }
                }
            }
        }
    }

    fun selectSpeakerGain(gain: SpeakerGain) {
        audioEngine.playbackGain = gain.multiplier
        prefs.edit().putString(KEY_SPEAKER_GAIN, gain.name).apply()
        _uiState.update { it.copy(speakerGain = gain) }
    }

    fun setShowSubtitles(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_SUBTITLES, enabled).apply()
        _uiState.update { it.copy(showSubtitles = enabled) }
    }

    fun deleteMemory(fact: String) {
        _uiState.update { state ->
            val updated = state.userContext.memories.filterNot { it == fact }
            prefs.edit().putString(KEY_MEMORIES, updated.joinToString("\n")).apply()
            state.copy(userContext = state.userContext.copy(memories = updated))
        }
    }

    fun clearAllMemories() {
        prefs.edit().remove(KEY_MEMORIES).apply()
        _uiState.update { state ->
            state.copy(userContext = state.userContext.copy(memories = emptyList()))
        }
    }

    fun clearChatHistory() {
        prefs.edit().remove(KEY_CHAT_HISTORY).apply()
        activeTranscriptSpeakerIsUser = null
        _uiState.update { it.copy(messages = emptyList()) }
    }

    fun toggleLiveVoice() {
        hasMicPermission = true
        voicePreviewHelper.stop()
        val state = _uiState.value
        if (state.isLiveConnected || state.isLiveConnecting) {
            if (state.isQuietTextMode && state.isLiveConnected) {
                // Upgrade quiet typed session straight to live voice mic!
                wakeWordEngine.stop(waitForRelease = true)
                liveClient.setCaptureEnabled(true)
                audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.WAKE)
                _uiState.update { it.copy(isQuietTextMode = false) }
            } else {
                audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.END)
                liveClient.disconnect()
            }
            return
        }
        audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.WAKE)
        startLiveSession(captureMic = true)
    }

    fun sendTypedMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        voicePreviewHelper.stop()
        val state = _uiState.value
        if (state.isLiveConnected) {
            sendTextNow(text)
            return
        }
        pendingTypedText = text
        if (!state.isLiveConnecting) {
            startLiveSession(captureMic = false)
        }
    }

    fun endSession() {
        audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.END)
        liveClient.disconnect()
    }

    private fun sendTextNow(text: String) {
        if (liveClient.sendText(text)) {
            activeTranscriptSpeakerIsUser = null
            appendMessage(isUser = true, text = text, closeTurnAfter = true)
        }
    }

    private fun startLiveSession(captureMic: Boolean) {
        wakeWordEngine.stop(waitForRelease = true)
        activeTranscriptSpeakerIsUser = null
        _uiState.update {
            it.copy(
                isLiveConnecting = true,
                isWakeWordListening = false,
                isQuietTextMode = !captureMic,
                errorMessage = null,
                sessionNotice = null,
            )
        }
        val state = _uiState.value
        val renderedPrompt = promptBuilder.build(state.userContext)
        liveClient.connect(renderedPrompt, state.voice.wireName, captureMic = captureMic)
    }

    fun pokeKiki() {
        audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.POKE)
        if (_uiState.value.isLiveConnected) return
        val cycle = listOf(CharacterMood.HAPPY, CharacterMood.PLAYFUL, CharacterMood.EXCITED)
        val current = _uiState.value.mood
        val next = cycle[(cycle.indexOf(current) + 1) % cycle.size]
        _uiState.update { it.copy(mood = next) }
    }

    private fun inferMoodFromReply(text: String): CharacterMood? {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            listOf("haha", "hehe", "lol", "mazaak", "bakchodi").any { it in lower } -> CharacterMood.PLAYFUL
            listOf("yay", "awesome", "sahi hai", "phod de", "mast", "congrats").any { it in lower } -> CharacterMood.EXCITED
            listOf("sorry", "exhausting", "sad", "mushkil", "koi na", "tension", "ro mat", "care").any { it in lower } -> CharacterMood.COMFORTING
            listOf("neend", "so ja", "soja", "goodnight", "raat ho", "sleep").any { it in lower } -> CharacterMood.SLEEPY
            listOf("hmm", "soch", "let me think", "dekh").any { it in lower } -> CharacterMood.THINKING
            else -> null
        }
    }

    private fun appendMessage(isUser: Boolean, text: String, closeTurnAfter: Boolean = false) {
        if (text.isBlank()) return
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())

        val fallbackMood = if (!isUser && System.currentTimeMillis() - lastMoodToolAtMs > 2500L) {
            inferMoodFromReply(text)
        } else {
            null
        }

        val canAppendToCurrentTurn = activeTranscriptSpeakerIsUser == isUser
        activeTranscriptSpeakerIsUser = if (closeTurnAfter) null else isUser

        _uiState.update { state ->
            val list = state.messages
            val last = list.lastOrNull()
            val cleanNormalized = text.trim().replace(Regex("\\s+"), " ")
            val updated = if (canAppendToCurrentTurn && last != null && last.isUser == isUser) {
                val needsSpace = last.text.isNotEmpty() &&
                    !last.text.last().isWhitespace() &&
                    !text.first().isWhitespace() &&
                    last.text.last() in charArrayOf('.', '!', '?') &&
                    text.first().isLetterOrDigit()
                val sep = if (needsSpace) " " else ""
                val joined = "${last.text}$sep$text".replace(Regex("\\s+"), " ").trim()
                list.dropLast(1) + last.copy(text = joined)
            } else if (last != null && last.isUser == isUser && last.text.equals(cleanNormalized, ignoreCase = true)) {
                list
            } else {
                (list + ChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = isUser,
                    text = cleanNormalized,
                    timestamp = time,
                    isTranscript = true,
                )).takeLast(24)
            }
            prefs.edit().putString(KEY_CHAT_HISTORY, jsonCodec.encodeToString(updated)).apply()
            state.copy(
                messages = updated,
                mood = fallbackMood ?: state.mood,
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        voicePreviewHelper.stop()
        wakeWordEngine.release()
        liveClient.disconnect()
    }
}
