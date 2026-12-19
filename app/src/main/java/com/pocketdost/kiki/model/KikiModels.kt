package com.pocketdost.kiki.model

import kotlinx.serialization.Serializable

enum class ActiveMode(val label: String) {
    CHITCHAT("Chitchat"),
    STUDY_BUDDY("Study Buddy"),
    DOCTOR("Doctor"),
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

@Serializable
enum class CharacterMood(val wireName: String) {
    HAPPY("happy"),
    EXCITED("excited"),
    LISTENING("listening"),
    THINKING("thinking"),
    COMFORTING("comforting"),
    SLEEPY("sleepy"),
    PLAYFUL("playful");

    companion object {
        fun fromWireName(value: String?): CharacterMood? =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) }
    }
}

data class UserContext(
    val userName: String = "Yaar",
    val activeMode: ActiveMode = ActiveMode.CHITCHAT,
    val memories: List<String> = emptyList(),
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

@Serializable
data class KikiTask(
    val id: String,
    val text: String,
    val isDone: Boolean = false,
    val createdAt: String = "",
)
