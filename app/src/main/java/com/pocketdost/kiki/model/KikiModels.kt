package com.pocketdost.kiki.model

enum class ActiveMode(val label: String) {
    CHITCHAT("Chitchat"),
    VENT("Dil Ki Baat"),
    STUDY_BUDDY("Study Buddy"),
}

enum class StudyPhase {
    IDLE,
    FOCUS,
    BREAK,
}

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
    val memories: List<String> = listOf(
        "Loves late-night masala chai",
        "Preparing for upcoming tech interviews",
    ),
    val studyPhase: StudyPhase = StudyPhase.IDLE,
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestamp: String,
    val mood: CharacterMood? = null,
    val isTranscript: Boolean = false,
)
