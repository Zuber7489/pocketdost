package com.pocketdost.kiki.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketdost.kiki.BuildConfig
import com.pocketdost.kiki.audio.PcmAudioEngine
import com.pocketdost.kiki.audio.WakeWordEngine
import com.pocketdost.kiki.live.GeminiLiveClient
import com.pocketdost.kiki.model.ActiveMode
import com.pocketdost.kiki.model.CharacterMood
import com.pocketdost.kiki.model.ChatMessage
import com.pocketdost.kiki.model.KikiVoice
import com.pocketdost.kiki.model.SpeakerGain
import com.pocketdost.kiki.model.UserContext
import com.pocketdost.kiki.prompt.KikiPromptBuilder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class PocketDostUiState(
    val userContext: UserContext = UserContext(),
    val voice: KikiVoice = KikiVoice.SULAFAT,
    val speakerGain: SpeakerGain = SpeakerGain.BOOSTED,
    val showSubtitles: Boolean = true,
    val wakeWordEnabled: Boolean = true,
    val isWakeWordListening: Boolean = false,
    val mood: CharacterMood = CharacterMood.HAPPY,
    val reaction: String = "none",
    val reactionSeq: Long = 0L,
    val messages: List<ChatMessage> = emptyList(),
    val isLiveConnected: Boolean = false,
    val isLiveConnecting: Boolean = false,
    val isSpeaking: Boolean = false,
    val voiceAmplitude: Float = 0f,
    val micAmplitude: Float = 0f,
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
    }

    private val prefs = application.getSharedPreferences("pocket_dost_prefs", Context.MODE_PRIVATE)
    private val promptBuilder = KikiPromptBuilder(application)
    private val audioEngine = PcmAudioEngine()
    private val wakeWordEngine = WakeWordEngine(application)

    private var isInForeground = false
    private var hasMicPermission = false

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<PocketDostUiState> = _uiState.asStateFlow()

    init {
        audioEngine.playbackGain = _uiState.value.speakerGain.multiplier
    }

    private val liveClient = GeminiLiveClient(
        scope = viewModelScope,
        audioEngine = audioEngine,
        onConnected = {
            _uiState.update { it.copy(isLiveConnected = true, isLiveConnecting = false, errorMessage = null) }
        },
        onDisconnected = {
            _uiState.update {
                it.copy(
                    isLiveConnected = false,
                    isLiveConnecting = false,
                    isSpeaking = false,
                    voiceAmplitude = 0f,
                    reaction = "none",
                )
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
        onVoiceAmplitude = { amp ->
            _uiState.update { it.copy(voiceAmplitude = amp) }
        },
        onMicAmplitude = { amp ->
            _uiState.update { it.copy(micAmplitude = amp) }
        },
        onMoodChange = { nextMood ->
            _uiState.update { it.copy(mood = nextMood) }
        },
        onReaction = { nextReaction ->
            _uiState.update {
                it.copy(
                    reaction = nextReaction,
                    reactionSeq = it.reactionSeq + 1L,
                )
            }
        },
        onSaveMemory = { fact ->
            saveAutoMemory(fact)
        },
        onActivityChange = { activity ->
            val mode = if (activity == "focus_work") ActiveMode.STUDY_BUDDY else ActiveMode.CHITCHAT
            _uiState.update { it.copy(userContext = it.userContext.copy(activeMode = mode)) }
        },
        onTranscript = { isUser, text ->
            appendMessage(isUser = isUser, text = text)
        },
        onError = { err ->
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

        return PocketDostUiState(
            userContext = UserContext(userName = userName, memories = memories),
            voice = voice,
            speakerGain = gain,
            showSubtitles = showSubtitles,
            wakeWordEnabled = wakeWordEnabled,
        )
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
                        _uiState.update { it.copy(mood = CharacterMood.EXCITED) }
                        startLiveSession()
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
        if (_uiState.value.voice == voice) return
        prefs.edit().putString(KEY_VOICE_NAME, voice.wireName).apply()
        val wasLive = _uiState.value.isLiveConnected || _uiState.value.isLiveConnecting
        _uiState.update {
            it.copy(
                voice = voice,
                isLiveConnected = false,
                isLiveConnecting = wasLive,
                isSpeaking = false,
                voiceAmplitude = 0f,
            )
        }
        if (wasLive) {
            wakeWordEngine.stop(waitForRelease = true)
            val state = _uiState.value
            liveClient.connect(promptBuilder.build(state.userContext), voice.wireName)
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

    fun toggleLiveVoice() {
        hasMicPermission = true
        val state = _uiState.value
        if (state.isLiveConnected || state.isLiveConnecting) {
            liveClient.disconnect()
            return
        }
        startLiveSession()
    }

    private fun startLiveSession() {
        wakeWordEngine.stop(waitForRelease = true)
        _uiState.update { it.copy(isLiveConnecting = true, isWakeWordListening = false, errorMessage = null) }
        val state = _uiState.value
        val renderedPrompt = promptBuilder.build(state.userContext)
        liveClient.connect(renderedPrompt, state.voice.wireName)
    }

    fun pokeKiki() {
        val cycle = listOf(CharacterMood.HAPPY, CharacterMood.PLAYFUL, CharacterMood.EXCITED)
        val current = _uiState.value.mood
        val next = cycle[(cycle.indexOf(current) + 1) % cycle.size]
        _uiState.update { it.copy(mood = next) }
    }

    private fun appendMessage(isUser: Boolean, text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())

        _uiState.update { state ->
            val list = state.messages
            val last = list.lastOrNull()
            val updated = if (last != null && last.isUser == isUser) {
                list.dropLast(1) + last.copy(text = "${last.text} $cleaned".replace(Regex("\\s+"), " ").trim())
            } else {
                (list + ChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = isUser,
                    text = cleaned,
                    timestamp = time,
                    isTranscript = true,
                )).takeLast(6)
            }
            state.copy(messages = updated)
        }
    }

    override fun onCleared() {
        super.onCleared()
        wakeWordEngine.release()
        liveClient.disconnect()
    }
}
