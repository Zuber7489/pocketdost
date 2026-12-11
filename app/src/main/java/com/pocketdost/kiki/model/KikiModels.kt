package com.pocketdost.kiki.model

import kotlinx.serialization.Serializable

enum class ActiveMode(val label: String) {
    CHITCHAT("Chitchat"),
    VENT("Dil Ki Baat"),
    STUDY_BUDDY("Study Buddy"),
    DOCTOR("Doctor"),
}

enum class StudyPhase {
    IDLE,
    FOCUS,
    BREAK,
}

enum class KikiVoice(val wireName: String, val vibe: String) {
    SULAFAT("Sulafat", "Warm"),
    PUCK("Puck", "Upbeat"),
    AOEDE("Aoede", "Breezy"),
    ZEPHYR("Zephyr", "Bright");

    companion object {
        fun fromWireName(value: String?): KikiVoice =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: SULAFAT
    }
}

enum class SpeakerGain(val label: String, val ratioLabel: String, val multiplier: Float) {
    NATURAL("Normal", "1.0x", 1.0f),
    BOOSTED("Boost", "1.85x", 1.85f),
    MAX("Max", "2.5x", 2.5f);

    companion object {
        fun fromName(value: String?): SpeakerGain =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: BOOSTED
    }
}

@Serializable
enum class CharacterMood(val wireName: String, val riveIndex: Float) {
    HAPPY("happy", 0f),
    EXCITED("excited", 1f),
    LISTENING("listening", 2f),
    THINKING("thinking", 3f),
    COMFORTING("comforting", 4f),
    SLEEPY("sleepy", 5f),
    PLAYFUL("playful", 6f);

    companion object {
        fun fromWireName(value: String?): CharacterMood? =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) }
    }
}

data class UserContext(
    val userName: String = "Yaar",
    val streakDays: Int = 3,
    val activeMode: ActiveMode = ActiveMode.CHITCHAT,
    val memories: List<String> = emptyList(),
    val studyPhase: StudyPhase = StudyPhase.IDLE,
)

@Serializable
data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestamp: String,
    val mood: CharacterMood? = null,
    val isTranscript: Boolean = false,
)
