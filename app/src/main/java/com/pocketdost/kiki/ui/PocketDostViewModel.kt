package com.pocketdost.kiki.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketdost.kiki.BuildConfig
import com.pocketdost.kiki.audio.PcmAudioEngine
import com.pocketdost.kiki.live.GeminiLiveClient
import com.pocketdost.kiki.live.GeminiTextClient
import com.pocketdost.kiki.model.ActiveMode
import com.pocketdost.kiki.model.CharacterMood
import com.pocketdost.kiki.model.ChatMessage
import com.pocketdost.kiki.model.StudyPhase
import com.pocketdost.kiki.model.UserContext
import com.pocketdost.kiki.prompt.KikiPromptBuilder
import kotlinx.coroutines.Job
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
    val mood: CharacterMood = CharacterMood.HAPPY,
    val messages: List<ChatMessage> = emptyList(),
    val isLiveConnected: Boolean = false,
    val isLiveConnecting: Boolean = false,
    val isSpeaking: Boolean = false,
    val isSendingText: Boolean = false,
    val studySecondsLeft: Int = 25 * 60,
    val studyRunning: Boolean = false,
    val errorMessage: String? = null,
    val hasApiKey: Boolean = BuildConfig.GEMINI_API_KEY.isNotBlank() &&
        BuildConfig.GEMINI_API_KEY != "your_gemini_api_key_here",
)

class PocketDostViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("pocket_dost_prefs", Context.MODE_PRIVATE)
    private val promptBuilder = KikiPromptBuilder(application)
    private val audioEngine = PcmAudioEngine()
    private val textClient = GeminiTextClient()

    private val _uiState = MutableStateFlow(PocketDostUiState(userContext = loadContext()))
    val uiState: StateFlow<PocketDostUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null

    private val liveClient = GeminiLiveClient(
        scope = viewModelScope,
        audioEngine = audioEngine,
        onConnected = {
            _uiState.update { it.copy(isLiveConnected = true, isLiveConnecting = false, errorMessage = null) }
        },
        onDisconnected = {
            _uiState.update {
                it.copy(isLiveConnected = false, isLiveConnecting = false, isSpeaking = false)
            }
        },
        onSpeakingChange = { speaking ->
            _uiState.update { it.copy(isSpeaking = speaking) }
        },
        onMoodChange = { nextMood ->
            _uiState.update { it.copy(mood = nextMood) }
        },
        onTranscript = { isUser, text ->
            appendMessage(isUser = isUser, text = text, isTranscript = true)
        },
        onError = { err ->
            _uiState.update { it.copy(errorMessage = err, isLiveConnecting = false) }
        },
    )

    private fun loadContext(): UserContext {
        val name = prefs.getString("user_name", "Yaar") ?: "Yaar"
        val streak = prefs.getInt("streak_days", 3)
        val modeName = prefs.getString("active_mode", ActiveMode.CHITCHAT.name) ?: ActiveMode.CHITCHAT.name
        val mode = runCatching { ActiveMode.valueOf(modeName) }.getOrDefault(ActiveMode.CHITCHAT)
        val memRaw = prefs.getString("memories", null)
        val memories = memRaw?.split("\n")?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?: UserContext().memories
        return UserContext(userName = name, streakDays = streak, activeMode = mode, memories = memories)
    }

    private fun saveContext(ctx: UserContext) {
        prefs.edit()
            .putString("user_name", ctx.userName)
            .putInt("streak_days", ctx.streakDays)
            .putString("active_mode", ctx.activeMode.name)
            .putString("memories", ctx.memories.joinToString("\n"))
            .apply()
    }

    fun updateUserContext(transform: (UserContext) -> UserContext) {
        _uiState.update { state ->
            val updated = transform(state.userContext)
            saveContext(updated)
            state.copy(userContext = updated)
        }
    }

    fun selectMode(mode: ActiveMode) {
        val nextMood = when (mode) {
            ActiveMode.VENT -> CharacterMood.COMFORTING
            ActiveMode.STUDY_BUDDY -> CharacterMood.THINKING
            ActiveMode.CHITCHAT -> CharacterMood.HAPPY
        }
        updateUserContext {
            it.copy(
                activeMode = mode,
                studyPhase = if (mode == ActiveMode.STUDY_BUDDY) it.studyPhase else StudyPhase.IDLE,
            )
        }
        _uiState.update { it.copy(mood = nextMood) }
    }

    fun toggleLiveVoice() {
        val state = _uiState.value
        if (state.isLiveConnected || state.isLiveConnecting) {
            liveClient.disconnect()
            return
        }
        _uiState.update { it.copy(isLiveConnecting = true, errorMessage = null) }
        val renderedPrompt = promptBuilder.build(state.userContext)
        liveClient.connect(renderedPrompt)
    }

    fun sendTextMessage(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || _uiState.value.isSendingText) return

        _uiState.update { it.copy(errorMessage = null) }
        appendMessage(isUser = true, text = trimmed)

        if (_uiState.value.isLiveConnected && liveClient.sendText(trimmed)) {
            return
        }

        _uiState.update { it.copy(isSendingText = true, mood = CharacterMood.THINKING) }
        val snapshot = _uiState.value
        val prompt = promptBuilder.build(snapshot.userContext)

        viewModelScope.launch {
            val result = textClient.sendMessage(
                systemPrompt = prompt,
                history = snapshot.messages,
                userMessage = trimmed,
            )
            result.onSuccess { reply ->
                val nextMood = reply.mood ?: if (snapshot.userContext.activeMode == ActiveMode.VENT) {
                    CharacterMood.COMFORTING
                } else {
                    CharacterMood.HAPPY
                }
                _uiState.update { it.copy(isSendingText = false, mood = nextMood) }
                appendMessage(isUser = false, text = reply.text, mood = nextMood)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSendingText = false,
                        mood = CharacterMood.HAPPY,
                        errorMessage = err.message ?: "Failed to reach Kiki",
                    )
                }
            }
        }
    }

    fun pokeKiki() {
        val cycle = listOf(CharacterMood.HAPPY, CharacterMood.PLAYFUL, CharacterMood.EXCITED)
        val current = _uiState.value.mood
        val next = cycle[(cycle.indexOf(current) + 1) % cycle.size]
        _uiState.update { it.copy(mood = next) }
    }

    fun toggleStudyTimer() {
        val running = !_uiState.value.studyRunning
        _uiState.update { state ->
            val phase = if (!running) {
                StudyPhase.IDLE
            } else if (state.userContext.studyPhase == StudyPhase.IDLE) {
                StudyPhase.FOCUS
            } else {
                state.userContext.studyPhase
            }
            state.copy(
                studyRunning = running,
                userContext = state.userContext.copy(studyPhase = phase),
            )
        }
        timerJob?.cancel()
        if (running) {
            timerJob = viewModelScope.launch {
                while (true) {
                    delay(1000)
                    _uiState.update { s ->
                        if (s.studySecondsLeft <= 1) {
                            val nextPhase = if (s.userContext.studyPhase == StudyPhase.BREAK) {
                                StudyPhase.FOCUS
                            } else {
                                StudyPhase.BREAK
                            }
                            s.copy(
                                studySecondsLeft = if (nextPhase == StudyPhase.FOCUS) 25 * 60 else 5 * 60,
                                userContext = s.userContext.copy(studyPhase = nextPhase),
                            )
                        } else {
                            s.copy(studySecondsLeft = s.studySecondsLeft - 1)
                        }
                    }
                }
            }
        }
    }

    fun switchStudyPhase() {
        _uiState.update { s ->
            val nextPhase = if (s.userContext.studyPhase == StudyPhase.BREAK) {
                StudyPhase.FOCUS
            } else {
                StudyPhase.BREAK
            }
            s.copy(
                studySecondsLeft = if (nextPhase == StudyPhase.FOCUS) 25 * 60 else 5 * 60,
                userContext = s.userContext.copy(studyPhase = nextPhase),
            )
        }
    }

    fun renderedPromptPreview(): String = promptBuilder.build(_uiState.value.userContext)

    private fun appendMessage(
        isUser: Boolean,
        text: String,
        mood: CharacterMood? = null,
        isTranscript: Boolean = false,
    ) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())

        _uiState.update { state ->
            val list = state.messages
            val last = list.lastOrNull()
            val updated = if (isTranscript && last != null && last.isTranscript && last.isUser == isUser) {
                list.dropLast(1) + last.copy(text = "${last.text} $cleaned".replace(Regex("\\s+"), " ").trim())
            } else {
                list + ChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = isUser,
                    text = cleaned,
                    timestamp = time,
                    mood = mood,
                    isTranscript = isTranscript,
                )
            }
            state.copy(messages = updated)
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        liveClient.disconnect()
    }
}
