package com.pocketdost.kiki.ui

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pocketdost.kiki.BuildConfig
import com.pocketdost.kiki.R
import com.pocketdost.kiki.audio.PcmAudioEngine
import com.pocketdost.kiki.audio.VoicePreviewHelper
import com.pocketdost.kiki.audio.WakeWordEngine
import com.pocketdost.kiki.live.GeminiLiveClient
import com.pocketdost.kiki.model.ActiveMode
import com.pocketdost.kiki.model.CharacterMood
import com.pocketdost.kiki.model.CharacterProfile
import com.pocketdost.kiki.model.CharacterRegistry
import com.pocketdost.kiki.model.ChatMessage
import com.pocketdost.kiki.model.GeminiApiKeyStore
import com.pocketdost.kiki.model.KikiTask
import com.pocketdost.kiki.model.KikiVoice
import com.pocketdost.kiki.model.UserContext
import com.pocketdost.kiki.notifications.TimerAlarmReceiver
import com.pocketdost.kiki.prompt.KikiPromptBuilder
import com.pocketdost.kiki.service.KikiLiveService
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
    val activeCharacter: CharacterProfile = CharacterRegistry.default,
    val userContext: UserContext = UserContext(),
    val voice: KikiVoice = KikiVoice.SULAFAT,
    val previewingVoice: KikiVoice? = null,
    val showSubtitles: Boolean = true,
    val captionsVisible: Boolean = false,
    val wakeWordEnabled: Boolean = true,
    val wakePhrase: String = "Hey Kiki",
    val isWakeWordListening: Boolean = false,
    val isMicMuted: Boolean = false,
    val isVisionActive: Boolean = false,
    val mood: CharacterMood = CharacterMood.HAPPY,
    val reaction: String = "none",
    val reactionSeq: Long = 0L,
    val messages: List<ChatMessage> = emptyList(),
    val tasks: List<KikiTask> = emptyList(),
    val isLiveConnected: Boolean = false,
    val isLiveConnecting: Boolean = false,
    val isSpeaking: Boolean = false,
    val voiceAmplitude: Float = 0f,
    val micAmplitude: Float = 0f,
    val activeTimerLabel: String? = null,
    val activeTimerRemainingSec: Int = 0,
    val isTimerPaused: Boolean = false,
    val sessionNotice: String? = null,
    val errorMessage: String? = null,
    val hasApiKey: Boolean = BuildConfig.GEMINI_API_KEY.isNotBlank() &&
        BuildConfig.GEMINI_API_KEY != "your_gemini_api_key_here",
    val hasLocalApiKey: Boolean = false,
    val apiKeyMasked: String = "Not set · tap to add",
)

class PocketDostViewModel(application: Application) : AndroidViewModel(application) {

    private companion object {
        const val KEY_CHARACTER_ID = "active_character_id"
        const val KEY_USER_NAME = "user_name"
        const val KEY_VOICE_NAME = "voice_name"
        const val KEY_SHOW_SUBTITLES = "show_subtitles"
        const val KEY_WAKE_WORD_ENABLED = "wake_word_enabled"
        const val KEY_WAKE_PHRASE = "wake_phrase"
        const val KEY_MEMORIES = "auto_memories"
        const val KEY_CHAT_HISTORY = "chat_history_v1"
        const val KEY_TASKS = "kiki_tasks_v1"
        const val TIMER_CHANNEL_ID = "kiki_timer_channel"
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
    private var activeTranscriptSpeakerIsUser: Boolean? = null
    private var noticeJob: Job? = null
    private var captionFadeJob: Job? = null
    private var timerJob: Job? = null
    private var lastNotifStatus: String? = null

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<PocketDostUiState> = _uiState.asStateFlow()

    init {
        audioEngine.playbackGain = 1.50f
        TimerAlarmReceiver.scheduleDailyCheckIn(application)
        restorePersistedTimerIfAny()
        KikiLiveService.onEndCallRequested = {
            viewModelScope.launch {
                audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.END)
                liveClient.disconnect()
                lastNotifStatus = null
            KikiLiveService.stop(getApplication())
            }
        }
    }

    private fun updateLiveNotification() {
        val state = _uiState.value
        if (!state.isLiveConnected) return
        val name = state.activeCharacter.displayName
        val status = when {
            state.isSpeaking -> "$name is speaking"
            state.isMicMuted -> "$name · Mic muted"
            else -> "$name is listening"
        }
        if (status == lastNotifStatus) return
        lastNotifStatus = status
        KikiLiveService.startOrUpdate(getApplication(), status, name)
    }

    private val liveClient = GeminiLiveClient(
        scope = viewModelScope,
        audioEngine = audioEngine,
        onConnected = {
            activeTranscriptSpeakerIsUser = null
            audioEngine.isMicMuted = false
            val charName = _uiState.value.activeCharacter.displayName
            _uiState.update {
                it.copy(
                    isLiveConnected = true,
                    isLiveConnecting = false,
                    isMicMuted = false,
                    errorMessage = null,
                    sessionNotice = null,
                )
            }
            lastNotifStatus = "$charName is listening"
            KikiLiveService.startOrUpdate(getApplication(), "$charName is listening", charName)
        },
        onDisconnected = { reason ->
            activeTranscriptSpeakerIsUser = null
            audioEngine.isMicMuted = false
            _uiState.update {
                it.copy(
                    isLiveConnected = false,
                    isLiveConnecting = false,
                    isSpeaking = false,
                    isMicMuted = false,
                    isVisionActive = false,
                    voiceAmplitude = 0f,
                    micAmplitude = 0f,
                    userContext = it.userContext.copy(activeMode = ActiveMode.CHITCHAT),
                    reaction = "none",
                    reactionSeq = it.reactionSeq + 1L,
                )
            }
            lastNotifStatus = null
            KikiLiveService.stop(getApplication())
            scheduleCaptionFade()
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
                    captionsVisible = if (speaking) true else it.captionsVisible,
                    voiceAmplitude = if (speaking) it.voiceAmplitude else 0f,
                )
            }
            if (speaking) {
                captionFadeJob?.cancel()
            } else {
                scheduleCaptionFade()
            }
            updateLiveNotification()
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
        onSetTimer = { minutes, label ->
            startVoiceTimer(minutes, label)
        },
        onSetAlarm = { hour, minute, label ->
            setPhoneAlarm(hour, minute, label)
        },
        onAddTask = { text ->
            addTask(text)
        },
        onCompleteTask = { query ->
            completeTaskByQuery(query)
        },
        onListTasks = {
            getTasksSummary()
        },
        onOpenApp = { appName ->
            openApp(appName)
        },
        onPlayMusic = { query, appHint ->
            playMusicAction(query, appHint)
        },
        onSearchYouTube = { query ->
            searchYouTubeAction(query)
        },
        onNavigateMaps = { origin, destination ->
            navigateMapsAction(origin, destination)
        },
        onOpenBrowserSearch = { query ->
            openBrowserSearchAction(query)
        },
        onTranscript = { isUser, text ->
            appendMessage(isUser = isUser, text = text)
        },
        onError = { err ->
            _uiState.update { it.copy(errorMessage = err, isLiveConnecting = false) }
        },
        apiKeyProvider = { GeminiApiKeyStore.resolve(getApplication()) },
    )

    private fun loadInitialState(): PocketDostUiState {
        val app = getApplication<Application>()
        val activeCharacter = CharacterRegistry.byId(prefs.getString(KEY_CHARACTER_ID, null))
        val userName = prefs.getString(KEY_USER_NAME, "Yaar")?.takeIf { it.isNotBlank() } ?: "Yaar"
        val voice = prefs.getString(KEY_VOICE_NAME, null)?.let { KikiVoice.fromWireName(it) } ?: activeCharacter.defaultVoice
        val showSubtitles = prefs.getBoolean(KEY_SHOW_SUBTITLES, true)
        val wakeWordEnabled = prefs.getBoolean(KEY_WAKE_WORD_ENABLED, true)
        val wakePhrase = prefs.getString(KEY_WAKE_PHRASE, null)?.takeIf { it.isNotBlank() } ?: activeCharacter.defaultWakePhrase
        val memRaw = prefs.getString(KEY_MEMORIES, null)
        val memories = memRaw?.split("\n")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
        val savedHistory = prefs.getString(KEY_CHAT_HISTORY, null)?.let { raw ->
            runCatching { jsonCodec.decodeFromString<List<ChatMessage>>(raw).takeLast(80) }.getOrNull()
        } ?: emptyList()
        val savedTasks = prefs.getString(KEY_TASKS, null)?.let { raw ->
            runCatching { jsonCodec.decodeFromString<List<KikiTask>>(raw) }.getOrNull()
        } ?: emptyList()

        return PocketDostUiState(
            activeCharacter = activeCharacter,
            userContext = UserContext(userName = userName, memories = memories),
            voice = voice,
            showSubtitles = showSubtitles,
            wakeWordEnabled = wakeWordEnabled,
            wakePhrase = wakePhrase,
            messages = savedHistory,
            tasks = savedTasks,
            hasApiKey = GeminiApiKeyStore.hasKey(app),
            hasLocalApiKey = GeminiApiKeyStore.hasLocalOverride(app),
            apiKeyMasked = GeminiApiKeyStore.masked(app),
        )
    }

    private fun scheduleCaptionFade() {
        captionFadeJob?.cancel()
        captionFadeJob = viewModelScope.launch {
            delay(5500L)
            if (!_uiState.value.isSpeaking) {
                _uiState.update { it.copy(captionsVisible = false) }
            }
        }
    }

    private fun restorePersistedTimerIfAny() {
        val label = prefs.getString(TimerAlarmReceiver.KEY_TIMER_LABEL, null)?.takeIf { it.isNotBlank() } ?: return
        val pausedSec = prefs.getInt(TimerAlarmReceiver.KEY_TIMER_PAUSED_SEC, 0)
        if (pausedSec > 0) {
            _uiState.update {
                it.copy(activeTimerLabel = label, activeTimerRemainingSec = pausedSec, isTimerPaused = true)
            }
            return
        }
        val endMs = prefs.getLong(TimerAlarmReceiver.KEY_TIMER_END_MS, 0L)
        val remainingSec = ((endMs - System.currentTimeMillis()) / 1000L).toInt()
        if (remainingSec > 0) {
            runTimerCountdown(remainingSec, label)
        } else {
            clearPersistedTimer()
        }
    }

    private fun persistRunningTimer(endMs: Long, label: String) {
        prefs.edit()
            .putLong(TimerAlarmReceiver.KEY_TIMER_END_MS, endMs)
            .putString(TimerAlarmReceiver.KEY_TIMER_LABEL, label)
            .remove(TimerAlarmReceiver.KEY_TIMER_PAUSED_SEC)
            .apply()
    }

    private fun clearPersistedTimer() {
        prefs.edit()
            .remove(TimerAlarmReceiver.KEY_TIMER_END_MS)
            .remove(TimerAlarmReceiver.KEY_TIMER_LABEL)
            .remove(TimerAlarmReceiver.KEY_TIMER_PAUSED_SEC)
            .apply()
    }

    private fun setPhoneAlarm(hour: Int, minute: Int, label: String): Boolean {
        val app = getApplication<Application>()
        val formattedTime = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
        val alarmIntent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val bundle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            android.app.ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                )
                .toBundle()
        } else {
            null
        }

        val canResolve = alarmIntent.resolveActivity(app.packageManager) != null
        if (!canResolve) {
            showSessionNotice("No Clock app found for alarm")
            return false
        }

        android.os.Handler(android.os.Looper.getMainLooper()).post {
            val ok = runCatching {
                app.startActivity(alarmIntent, bundle)
                true
            }.onFailure { err ->
                android.util.Log.e("KikiLaunch", "set_alarm failed: ${err.message}")
            }.getOrDefault(false)

            if (!ok) {
                alarmIntent.putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                postOpenAppNotification(alarmIntent, "Alarm $formattedTime")
            }
        }
        showSessionNotice("Alarm set for $formattedTime · $label")
        return true
    }

    private fun startVoiceTimer(minutes: Int, label: String) {
        val totalSec = minutes.coerceIn(1, 180) * 60
        showSessionNotice("Timer set: $minutes min · $label")
        runTimerCountdown(totalSec, label)
    }

    private fun runTimerCountdown(totalSec: Int, label: String) {
        timerJob?.cancel()
        val endMs = System.currentTimeMillis() + totalSec * 1000L
        persistRunningTimer(endMs, label)
        TimerAlarmReceiver.scheduleTimerAlarm(getApplication(), endMs, label)
        _uiState.update {
            it.copy(activeTimerLabel = label, activeTimerRemainingSec = totalSec, isTimerPaused = false)
        }
        timerJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                delay(1000L)
                remaining = ((endMs - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
                _uiState.update { it.copy(activeTimerRemainingSec = remaining) }
            }
            clearPersistedTimer()
            TimerAlarmReceiver.cancelTimerAlarm(getApplication())
            _uiState.update {
                it.copy(
                    activeTimerLabel = null,
                    activeTimerRemainingSec = 0,
                    isTimerPaused = false,
                    reaction = "celebrate",
                    reactionSeq = it.reactionSeq + 1L,
                )
            }
            audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.WAKE)
            showSessionNotice("Time's up: $label!")
            postTimerNotification(label)
        }
    }

    fun pauseOrResumeTimer() {
        val state = _uiState.value
        val label = state.activeTimerLabel ?: return
        val remaining = state.activeTimerRemainingSec
        if (remaining <= 0) return
        if (!state.isTimerPaused) {
            timerJob?.cancel()
            timerJob = null
            TimerAlarmReceiver.cancelTimerAlarm(getApplication())
            prefs.edit()
                .remove(TimerAlarmReceiver.KEY_TIMER_END_MS)
                .putString(TimerAlarmReceiver.KEY_TIMER_LABEL, label)
                .putInt(TimerAlarmReceiver.KEY_TIMER_PAUSED_SEC, remaining)
                .apply()
            _uiState.update { it.copy(isTimerPaused = true) }
        } else {
            runTimerCountdown(remaining, label)
        }
    }

    fun extendTimer(minutes: Int = 5) {
        val state = _uiState.value
        val label = state.activeTimerLabel ?: return
        val updated = (state.activeTimerRemainingSec + minutes * 60).coerceAtMost(180 * 60)
        if (state.isTimerPaused) {
            prefs.edit().putInt(TimerAlarmReceiver.KEY_TIMER_PAUSED_SEC, updated).apply()
            _uiState.update { it.copy(activeTimerRemainingSec = updated) }
        } else {
            runTimerCountdown(updated, label)
        }
        showSessionNotice("+$minutes min added to $label")
    }

    fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
        clearPersistedTimer()
        TimerAlarmReceiver.cancelTimerAlarm(getApplication())
        _uiState.update {
            it.copy(activeTimerLabel = null, activeTimerRemainingSec = 0, isTimerPaused = false)
        }
    }

    private fun saveTasks(list: List<KikiTask>) {
        prefs.edit().putString(KEY_TASKS, jsonCodec.encodeToString(list)).apply()
    }

    fun addTask(rawText: String) {
        val clean = rawText.trim().take(120)
        if (clean.isEmpty()) return
        val time = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date())
        val task = KikiTask(
            id = UUID.randomUUID().toString(),
            text = clean,
            isDone = false,
            createdAt = time,
        )
        _uiState.update { state ->
            val updated = (listOf(task) + state.tasks).take(50)
            saveTasks(updated)
            state.copy(tasks = updated)
        }
        showSessionNotice("Task added: $clean")
    }

    fun toggleTask(id: String) {
        _uiState.update { state ->
            val updated = state.tasks.map { if (it.id == id) it.copy(isDone = !it.isDone) else it }
            saveTasks(updated)
            state.copy(tasks = updated)
        }
    }

    private fun completeTaskByQuery(query: String): Boolean {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return false
        var matched = false
        _uiState.update { state ->
            val updated = state.tasks.map { t ->
                if (!matched && !t.isDone && t.text.lowercase(Locale.ROOT).contains(q)) {
                    matched = true
                    t.copy(isDone = true)
                } else {
                    t
                }
            }
            if (matched) saveTasks(updated)
            state.copy(tasks = updated)
        }
        if (matched) showSessionNotice("Marked task done!")
        return matched
    }

    fun deleteTask(id: String) {
        _uiState.update { state ->
            val updated = state.tasks.filterNot { it.id == id }
            saveTasks(updated)
            state.copy(tasks = updated)
        }
    }

    fun clearCompletedTasks() {
        _uiState.update { state ->
            val updated = state.tasks.filterNot { it.isDone }
            saveTasks(updated)
            state.copy(tasks = updated)
        }
    }

    private fun getTasksSummary(): String {
        val pending = _uiState.value.tasks.filterNot { it.isDone }
        return if (pending.isEmpty()) {
            "No pending tasks right now."
        } else {
            pending.joinToString("; ") { it.text }
        }
    }

    private fun openApp(rawName: String): Boolean {
        val app = getApplication<Application>()
        val pm = app.packageManager
        val q = rawName.trim().lowercase(Locale.ROOT)
            .replace(Regex("\\b(app|open|khol|kholo|khol do|chalao|start|launch|please|karo|kar)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (q.isEmpty()) return false

        // 1. Smart system category / action intents (works across OEMs like ColorOS, OneUI, MIUI, Pixel)
        val systemIntent: Intent? = when {
            q in listOf("clock", "alarm", "alarms", "timer", "ghadi") -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            q in listOf("camera", "cam") -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            q in listOf("settings", "setting") -> Intent(Settings.ACTION_SETTINGS)
            q in listOf("phone", "dialer", "call", "calls") -> Intent(Intent.ACTION_DIAL)
            q in listOf("calculator", "calc") -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
            q in listOf("messages", "message", "sms") -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
            q in listOf("contacts", "contact") -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS)
            q in listOf("gallery", "photos", "photo") -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
            q in listOf("calendar") -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
            q in listOf("maps", "map", "google maps") -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS)
            q in listOf("mail", "email", "gmail") -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)
            else -> null
        }

        if (systemIntent != null) {
            if (tryStartAppIntent(systemIntent, q)) return true
        }

        // 2. Known package alias map for fast direct match
        val packageAliases = mapOf(
            "youtube" to "com.google.android.youtube",
            "whatsapp" to "com.whatsapp",
            "spotify" to "com.spotify.music",
            "instagram" to "com.instagram.android",
            "insta" to "com.instagram.android",
            "chrome" to "com.android.chrome",
            "browser" to "com.android.chrome",
            "maps" to "com.google.android.apps.maps",
            "calendar" to "com.google.android.calendar",
            "clock" to "com.google.android.deskclock",
            "telegram" to "org.telegram.messenger",
        )
        packageAliases.entries.firstOrNull { q.contains(it.key) }?.value?.let { pkg ->
            pm.getLaunchIntentForPackage(pkg)?.let { intent ->
                if (tryStartAppIntent(intent, q)) return true
            }
        }

        // 3. Dynamic scan of ALL installed launchable apps on the phone (matches app name/label)
        val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
        val match = resolved.firstOrNull { ri ->
            val label = ri.loadLabel(pm).toString().trim().lowercase(Locale.ROOT)
            label == q
        } ?: resolved.firstOrNull { ri ->
            val label = ri.loadLabel(pm).toString().trim().lowercase(Locale.ROOT)
            label.contains(q) || q.contains(label)
        }

        if (match != null) {
            val pkg = match.activityInfo.packageName
            val label = match.loadLabel(pm).toString()
            val launchIntent = pm.getLaunchIntentForPackage(pkg)
            if (launchIntent != null && tryStartAppIntent(launchIntent, label)) {
                return true
            }
        }

        // 4. Web fallback for popular sites
        if (q.contains("youtube")) {
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"))
            if (tryStartAppIntent(web, "YouTube")) return true
        }

        showSessionNotice("App not found: $rawName")
        return false
    }

    private fun playMusicAction(query: String, appHint: String): Boolean {
        val app = getApplication<Application>()
        val pm = app.packageManager
        val q = query.trim()
        val hint = appHint.lowercase(Locale.ROOT)
        val encoded = Uri.encode(q)

        val candidates = mutableListOf<Intent>()
        // Direct Spotify play/search if installed
        if (hint.contains("spotify") || (hint.isBlank() && pm.getLaunchIntentForPackage("com.spotify.music") != null)) {
            candidates.add(
                Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                    setPackage("com.spotify.music")
                    putExtra(SearchManager.QUERY, q)
                    putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                },
            )
            candidates.add(
                Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:$encoded")).apply {
                    setPackage("com.spotify.music")
                },
            )
        }
        // YouTube Music if installed
        if (hint.contains("ytmusic") || hint.contains("youtube music")) {
            candidates.add(
                Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                    setPackage("com.google.android.apps.youtube.music")
                    putExtra(SearchManager.QUERY, q)
                },
            )
        }
        // Generic media play from search
        candidates.add(
            Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(SearchManager.QUERY, q)
            },
        )
        // Universal fallback: YouTube search
        candidates.add(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")),
        )

        val intent = candidates.firstOrNull { it.resolveActivity(pm) != null } ?: candidates.last()
        return tryStartAppIntent(intent, "Music: $q")
    }

    private fun searchYouTubeAction(query: String): Boolean {
        val app = getApplication<Application>()
        val pm = app.packageManager
        val q = query.trim()
        val encoded = Uri.encode(q)
        val ytAppIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra(SearchManager.QUERY, q)
        }
        val intent = if (ytAppIntent.resolveActivity(pm) != null) {
            ytAppIntent
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded"))
        }
        return tryStartAppIntent(intent, "YouTube: $q")
    }

    private fun navigateMapsAction(origin: String, destination: String): Boolean {
        val app = getApplication<Application>()
        val pm = app.packageManager
        val orig = origin.trim()
        val dest = destination.trim()
        val encodedDest = Uri.encode(dest)

        val uri = if (orig.isNotBlank()) {
            val encodedOrig = Uri.encode(orig)
            Uri.parse("https://www.google.com/maps/dir/?api=1&origin=$encodedOrig&destination=$encodedDest")
        } else {
            Uri.parse("geo:0,0?q=$encodedDest")
        }

        val mapsIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
        }
        val intent = if (mapsIntent.resolveActivity(pm) != null) {
            mapsIntent
        } else {
            val webUri = if (orig.isNotBlank()) {
                Uri.parse("https://www.google.com/maps/dir/?api=1&origin=${Uri.encode(orig)}&destination=$encodedDest")
            } else {
                Uri.parse("https://www.google.com/maps/search/?api=1&query=$encodedDest")
            }
            Intent(Intent.ACTION_VIEW, webUri)
        }
        val label = if (orig.isNotBlank()) "$orig → $dest" else dest
        return tryStartAppIntent(intent, "Maps: $label")
    }

    private fun openBrowserSearchAction(query: String): Boolean {
        val encoded = Uri.encode(query.trim())
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded"))
        return tryStartAppIntent(intent, "Search: $query")
    }

    private fun tryStartAppIntent(intent: Intent, label: String): Boolean {
        val app = getApplication<Application>()
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val hasOverlay = Settings.canDrawOverlays(app)
        val canLaunchBg = isInForeground || hasOverlay
        android.util.Log.d("KikiLaunch", "tryStartAppIntent label=$label fg=$isInForeground overlay=$hasOverlay")

        if (!canLaunchBg) {
            postOpenAppNotification(intent, label)
            showSessionNotice("Enable 'Display over other apps' in Settings to open $label from background")
            return true
        }

        val bundle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            android.app.ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                )
                .toBundle()
        } else {
            null
        }

        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        handler.post {
            val directOk = runCatching {
                app.startActivity(intent, bundle)
                true
            }.onFailure { err ->
                android.util.Log.e("KikiLaunch", "direct startActivity failed: ${err.message}")
            }.getOrDefault(false)

            if (!directOk) {
                val piOk = runCatching {
                    val pi = android.app.PendingIntent.getActivity(
                        app,
                        (label + System.currentTimeMillis()).hashCode(),
                        intent,
                        android.app.PendingIntent.FLAG_ONE_SHOT or android.app.PendingIntent.FLAG_IMMUTABLE,
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        pi.send(app, 0, null, null, null, null, bundle)
                    } else {
                        pi.send()
                    }
                    true
                }.onFailure { err ->
                    android.util.Log.e("KikiLaunch", "PendingIntent.send failed: ${err.message}")
                }.getOrDefault(false)

                if (!piOk) {
                    postOpenAppNotification(intent, label)
                }
            } else {
                android.util.Log.d("KikiLaunch", "Launched $label OK")
            }
        }
        showSessionNotice("Opening $label...")
        return true
    }

    private fun postOpenAppNotification(launchIntent: Intent, label: String) {
        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val chId = "kiki_launch_channel"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(chId, "Kiki App Shortcuts", NotificationManager.IMPORTANCE_HIGH)
                nm.createNotificationChannel(ch)
            }
            val pending = android.app.PendingIntent.getActivity(
                app,
                label.hashCode(),
                launchIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(app, chId)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(app)
            }
            val notif = builder
                .setSmallIcon(R.drawable.ic_splash_jolly)
                .setContentTitle("Open $label")
                .setContentText("Tap to launch $label (enable Display over apps for auto-open)")
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build()
            nm.notify(7790, notif)
        }
    }

    fun toggleVision(enabled: Boolean) {
        _uiState.update { it.copy(isVisionActive = enabled) }
        if (enabled) {
            val charName = _uiState.value.activeCharacter.displayName
            showSessionNotice("Camera Peek ON — show $charName anything")
        }
    }

    fun sendCameraFrame(jpegBytes: ByteArray) {
        if (!_uiState.value.isLiveConnected || !_uiState.value.isVisionActive) return
        liveClient.sendImageFrame(jpegBytes)
    }

    private fun postTimerNotification(label: String) {
        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val charName = _uiState.value.activeCharacter.displayName
        runCatching {
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(TIMER_CHANNEL_ID, "Pocket Dost Timers", NotificationManager.IMPORTANCE_HIGH)
            nm.createNotificationChannel(ch)
            val notif = Notification.Builder(app, TIMER_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_splash_jolly)
                .setContentTitle("$charName · Time's up!")
                .setContentText(label)
                .setAutoCancel(true)
                .build()
            nm.notify(1001, notif)
        }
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

    fun updateWakePhrase(rawPhrase: String) {
        val defaultPhrase = _uiState.value.activeCharacter.defaultWakePhrase
        val clean = rawPhrase.replace(Regex("[^a-zA-Z\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(24)
            .ifBlank { defaultPhrase }
        prefs.edit().putString(KEY_WAKE_PHRASE, clean).apply()
        _uiState.update { it.copy(wakePhrase = clean) }
        if (_uiState.value.wakeWordEnabled && !_uiState.value.isLiveConnected && !_uiState.value.isLiveConnecting) {
            wakeWordEngine.stop(waitForRelease = false)
            viewModelScope.launch {
                delay(180)
                syncWakeWordState()
            }
        }
        showSessionNotice("Wake phrase set: \"$clean\"")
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
                customPhrase = state.wakePhrase,
                onKeywordDetected = {
                    val cur = _uiState.value
                    if (!cur.isLiveConnected && !cur.isLiveConnecting) {
                        audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.WAKE)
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

    fun selectCharacter(characterId: String) {
        val next = CharacterRegistry.byId(characterId)
        val current = _uiState.value.activeCharacter
        if (next.id == current.id) return

        val wasLive = _uiState.value.isLiveConnected || _uiState.value.isLiveConnecting
        val nextVoice = next.defaultVoice
        val nextWake = next.defaultWakePhrase

        prefs.edit()
            .putString(KEY_CHARACTER_ID, next.id)
            .putString(KEY_VOICE_NAME, nextVoice.wireName)
            .putString(KEY_WAKE_PHRASE, nextWake)
            .apply()

        audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.POKE)
        TimerAlarmReceiver.scheduleDailyCheckIn(getApplication())

        _uiState.update {
            it.copy(
                activeCharacter = next,
                voice = nextVoice,
                wakePhrase = nextWake,
                mood = CharacterMood.HAPPY,
                reaction = "wave",
                reactionSeq = it.reactionSeq + 1L,
                isLiveConnected = if (wasLive) false else it.isLiveConnected,
                isLiveConnecting = if (wasLive) true else it.isLiveConnecting,
                isSpeaking = false,
                voiceAmplitude = 0f,
            )
        }

        if (wasLive) {
            wakeWordEngine.stop(waitForRelease = true)
            val state = _uiState.value
            liveClient.reconnectPreservingSession(
                systemPrompt = promptBuilder.build(state.userContext, next),
                voiceName = nextVoice.wireName,
                captureMic = true,
            )
            showSessionNotice("Switched to ${next.displayName} · ${next.subtitle}")
        } else {
            if (_uiState.value.wakeWordEnabled) {
                wakeWordEngine.stop(waitForRelease = false)
                viewModelScope.launch {
                    delay(180)
                    syncWakeWordState()
                }
            }
            showSessionNotice("${next.badgeEmoji} ${next.displayName} · ${next.subtitle}")
        }
    }

    fun updateUserName(rawName: String) {
        val sanitized = rawName.replace("\n", "").take(24)
        prefs.edit().putString(KEY_USER_NAME, sanitized.ifBlank { "Yaar" }).apply()
        _uiState.update { state ->
            state.copy(userContext = state.userContext.copy(userName = sanitized))
        }
    }

    fun saveApiKey(rawKey: String) {
        val app = getApplication<Application>()
        val clean = rawKey.trim()
        GeminiApiKeyStore.saveLocal(app, clean)
        if (_uiState.value.isLiveConnected || _uiState.value.isLiveConnecting) {
            liveClient.disconnect()
        }
        val hasKey = GeminiApiKeyStore.hasKey(app)
        _uiState.update {
            it.copy(
                hasApiKey = hasKey,
                hasLocalApiKey = GeminiApiKeyStore.hasLocalOverride(app),
                apiKeyMasked = GeminiApiKeyStore.masked(app),
                errorMessage = if (hasKey) null else it.errorMessage,
            )
        }
        syncWakeWordState()
        showSessionNotice(if (clean.isNotEmpty()) "Gemini API key saved on this phone" else "Saved API key cleared")
    }

    fun clearLocalApiKey() {
        saveApiKey("")
    }

    fun selectVoice(voice: KikiVoice) {
        val changed = _uiState.value.voice != voice
        if (changed) {
            prefs.edit().putString(KEY_VOICE_NAME, voice.wireName).apply()
        }
        val wasLive = _uiState.value.isLiveConnected || _uiState.value.isLiveConnecting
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
                systemPrompt = promptBuilder.build(state.userContext, state.activeCharacter),
                voiceName = voice.wireName,
                captureMic = true,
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

    fun toggleMicMute() {
        val next = !audioEngine.isMicMuted
        audioEngine.isMicMuted = next
        _uiState.update {
            it.copy(
                isMicMuted = next,
                micAmplitude = if (next) 0f else it.micAmplitude,
            )
        }
        updateLiveNotification()
    }

    fun toggleLiveVoice() {
        hasMicPermission = true
        voicePreviewHelper.stop()
        val state = _uiState.value
        if (state.isLiveConnected || state.isLiveConnecting) {
            audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.END)
            liveClient.disconnect()
            return
        }
        audioEngine.playChime(viewModelScope, PcmAudioEngine.ChimeType.WAKE)
        startLiveSession()
    }

    private fun startLiveSession() {
        wakeWordEngine.stop(waitForRelease = true)
        activeTranscriptSpeakerIsUser = null
        audioEngine.isMicMuted = false
        _uiState.update {
            it.copy(
                isLiveConnecting = true,
                isWakeWordListening = false,
                isMicMuted = false,
                errorMessage = null,
                sessionNotice = null,
            )
        }
        val state = _uiState.value
        val renderedPrompt = promptBuilder.build(state.userContext, state.activeCharacter)
        liveClient.connect(renderedPrompt, state.voice.wireName, captureMic = true)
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

    private fun sanitizeOutputText(raw: String): String {
        val leakedTokens = listOf(
            "set_character_mood", "perform_reaction", "save_memory", "set_activity",
            "set_timer", "add_task", "complete_task", "list_tasks", "open_app",
            "web_search", "SYSTEM PROMPT", "USER CONTEXT", "ANTI-LEAK", "SILENT ACTIONS",
            "retrieved_memories", "current_time", "user_name",
        )
        val lower = raw.lowercase(Locale.ROOT)
        return if (leakedTokens.any { lower.contains(it.lowercase(Locale.ROOT)) }) {
            ""
        } else {
            raw
        }
    }

    private fun appendMessage(isUser: Boolean, text: String) {
        val safeText = if (isUser) text else sanitizeOutputText(text)
        if (safeText.isBlank()) return
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())

        val fallbackMood = if (!isUser && System.currentTimeMillis() - lastMoodToolAtMs > 2500L) {
            inferMoodFromReply(safeText)
        } else {
            null
        }

        val canAppendToCurrentTurn = activeTranscriptSpeakerIsUser == isUser
        activeTranscriptSpeakerIsUser = isUser
        captionFadeJob?.cancel()

        _uiState.update { state ->
            val list = state.messages
            val last = list.lastOrNull()
            val cleanNormalized = safeText.trim().replace(Regex("\\s+"), " ")
            val updated = if (canAppendToCurrentTurn && last != null && last.isUser == isUser) {
                val needsSpace = last.text.isNotEmpty() &&
                    !last.text.last().isWhitespace() &&
                    !safeText.first().isWhitespace() &&
                    last.text.last() in charArrayOf('.', '!', '?') &&
                    safeText.first().isLetterOrDigit()
                val sep = if (needsSpace) " " else ""
                val joined = "${last.text}$sep$safeText".replace(Regex("\\s+"), " ").trim()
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
                )).takeLast(80)
            }
            prefs.edit().putString(KEY_CHAT_HISTORY, jsonCodec.encodeToString(updated)).apply()
            state.copy(
                messages = updated,
                captionsVisible = true,
                mood = fallbackMood ?: state.mood,
            )
        }
        if (!_uiState.value.isSpeaking) {
            scheduleCaptionFade()
        }
    }

    override fun onCleared() {
        super.onCleared()
        KikiLiveService.onEndCallRequested = null
        KikiLiveService.stop(getApplication())
        voicePreviewHelper.stop()
        wakeWordEngine.release()
        liveClient.disconnect()
    }
}
