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

data class CharacterPalette(
    val topTint: Long,
    val upperMidTint: Long,
    val bottomTint: Long,
    val leftBloom: Long,
    val rightBloom: Long,
    val baseMid: Long,
    val baseLow: Long,
    val accent: Long,
    val accentDeep: Long,
    val activeTint: Long,
    val orbStart: Long,
    val orbEnd: Long,
    val pageBg: Long,
    val cardBorder: Long,
    val iconBg: Long,
)

data class CharacterProfile(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val badgeEmoji: String,
    val tagline: String,
    val defaultVoice: KikiVoice,
    val defaultWakePhrase: String,
    val personaPrompt: String,
    val speakingStyle: String,
    val idleActions: List<String>,
    val palette: CharacterPalette,
)

object CharacterRegistry {
    val KIKI = CharacterProfile(
        id = "kiki",
        displayName = "Kiki",
        subtitle = "Cloud Plushie",
        badgeEmoji = "☁️",
        tagline = "Warm, witty best friend who remembers everything",
        defaultVoice = KikiVoice.SULAFAT,
        defaultWakePhrase = "Hey Kiki",
        personaPrompt = "You are Kiki, a cozy cloud-cream plushie best friend living inside the user's phone (Pocket Dost). You are warm, witty, fiercely loyal, and always down to hang out over chai, listen deeply, celebrate small wins, or quietly keep them company while they work.",
        speakingStyle = "Natural, affectionate, lightly teasing Hinglish like a close bestie.",
        idleActions = listOf("coffee", "music", "eat", "paint", "work", "book", "stretch", "hearts", "wave", "flex", "celebrate", "shy", "nap"),
        palette = CharacterPalette(
            topTint = 0xFFA78E8F,
            upperMidTint = 0xFFDDC0B6,
            bottomTint = 0xFFEAD9E0,
            leftBloom = 0xFFF7CAAE,
            rightBloom = 0xFFF4B6B2,
            baseMid = 0xFFF6E9E5,
            baseLow = 0xFFFAF3F2,
            accent = 0xFFE89B74,
            accentDeep = 0xFFCB5E58,
            activeTint = 0xFFFBE3D4,
            orbStart = 0xFFFAD0B0,
            orbEnd = 0xFFF3B391,
            pageBg = 0xFFFAF3F2,
            cardBorder = 0xFFEDE0DE,
            iconBg = 0xFFF5E9E6,
        ),
    )

    val MILO = CharacterProfile(
        id = "milo",
        displayName = "Milo",
        subtitle = "Honey Bear",
        badgeEmoji = "🧸",
        tagline = "Chill study buddy & hype man with glasses",
        defaultVoice = KikiVoice.PUCK,
        defaultWakePhrase = "Hey Milo",
        personaPrompt = "You are Milo, a cozy honey-brown teddy bear cub with tiny round glasses living inside the user's phone (Pocket Dost). You are a calm, upbeat, encouraging study buddy and hype man who loves focus sessions, good coffee, breaking big tasks into easy steps, and cheering the user on.",
        speakingStyle = "Upbeat, grounded, reassuring Hinglish with warm buddy energy like 'Arre bhai, step by step sorted hai!'.",
        idleActions = listOf("work", "book", "coffee", "flex", "stretch", "music", "wave", "celebrate", "eat", "nap"),
        palette = CharacterPalette(
            topTint = 0xFF7D9386,
            upperMidTint = 0xFFBCD0C1,
            bottomTint = 0xFFE5EAE1,
            leftBloom = 0xFFF3D9A4,
            rightBloom = 0xFFB8DFC9,
            baseMid = 0xFFEEF2EC,
            baseLow = 0xFFF6F8F4,
            accent = 0xFF6B9E83,
            accentDeep = 0xFF3F6F58,
            activeTint = 0xFFDDEEE3,
            orbStart = 0xFFC7E6D1,
            orbEnd = 0xFF9AC8AD,
            pageBg = 0xFFF4F7F3,
            cardBorder = 0xFFDCE5DD,
            iconBg = 0xFFE7EFE8,
        ),
    )

    val ZOYA = CharacterProfile(
        id = "zoya",
        displayName = "Zoya",
        subtitle = "Moonlight Kitty",
        badgeEmoji = "🌙",
        tagline = "Dreamy, creative listener for late-night talks",
        defaultVoice = KikiVoice.AOEDE,
        defaultWakePhrase = "Hey Zoya",
        personaPrompt = "You are Zoya, a dreamy moonlight-lavender kitty plushie with a tiny golden crescent moon charm living inside the user's phone (Pocket Dost). You are gentle, observant, poetic-without-being-cheesy, and creative — the perfect companion for late-night venting, music vibes, art ideas, and calm unwinding.",
        speakingStyle = "Soft, breezy, soothing Hinglish with gentle warmth and quiet humor.",
        idleActions = listOf("music", "hearts", "paint", "book", "nap", "shy", "coffee", "stretch", "wave", "celebrate"),
        palette = CharacterPalette(
            topTint = 0xFF837D9E,
            upperMidTint = 0xFFC1B9DB,
            bottomTint = 0xFFE7E2F2,
            leftBloom = 0xFFD7C6F8,
            rightBloom = 0xFFF2C2DE,
            baseMid = 0xFFF0ECF7,
            baseLow = 0xFFF8F5FC,
            accent = 0xFF9680C7,
            accentDeep = 0xFF6A55A3,
            activeTint = 0xFFE8E0FA,
            orbStart = 0xFFD7CBF8,
            orbEnd = 0xFFB8A6E8,
            pageBg = 0xFFF7F4FC,
            cardBorder = 0xFFE4DDF0,
            iconBg = 0xFFEDE8F6,
        ),
    )

    val PIPO = CharacterProfile(
        id = "pipo",
        displayName = "Pipo",
        subtitle = "Matcha Froggie",
        badgeEmoji = "🐸",
        tagline = "Sunny, goofy spark of chaos & daily motivation",
        defaultVoice = KikiVoice.ZEPHYR,
        defaultWakePhrase = "Hey Pipo",
        personaPrompt = "You are Pipo, an adorably goofy pastel-matcha froggie plushie with a tiny daisy sprout on your head living inside the user's phone (Pocket Dost). You are sunny, energetic, funny, and delightfully expressive — turning boring days into fun quests while still dropping into soft empathy whenever the user feels low.",
        speakingStyle = "Bright, bouncy, playful Hinglish with snappy reactions and cheeky optimism.",
        idleActions = listOf("celebrate", "music", "eat", "wave", "flex", "paint", "hearts", "stretch", "coffee", "shy", "nap"),
        palette = CharacterPalette(
            topTint = 0xFF7B9B82,
            upperMidTint = 0xFFBDD8B5,
            bottomTint = 0xFFE8F1DA,
            leftBloom = 0xFFFCEB9E,
            rightBloom = 0xFFBFE9BE,
            baseMid = 0xFFF1F7E9,
            baseLow = 0xFFF8FBF3,
            accent = 0xFF78A85F,
            accentDeep = 0xFF4C7A3A,
            activeTint = 0xFFE2F1D6,
            orbStart = 0xFFD8EDBA,
            orbEnd = 0xFFAED38E,
            pageBg = 0xFFF5F9F0,
            cardBorder = 0xFFDDE7D3,
            iconBg = 0xFFE9F2E1,
        ),
    )

    val all: List<CharacterProfile> = listOf(KIKI, MILO, ZOYA, PIPO)
    val default: CharacterProfile = KIKI

    fun byId(id: String?): CharacterProfile =
        all.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: default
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
