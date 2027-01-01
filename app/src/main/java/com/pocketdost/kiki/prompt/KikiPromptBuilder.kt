package com.pocketdost.kiki.prompt

import android.content.Context
import com.pocketdost.kiki.model.CharacterProfile
import com.pocketdost.kiki.model.CharacterRegistry
import com.pocketdost.kiki.model.UserContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class KikiPromptBuilder(private val appContext: Context) {

    private val cachedTemplate: String by lazy {
        val raw = appContext.assets.open("kiki_system_prompt.md")
            .bufferedReader()
            .use { it.readText() }
        val regex = Regex("""```markdown\r?\n([\s\S]*?)\r?\n```""")
        val match = regex.find(raw)
        match?.groupValues?.getOrNull(1)?.trim() ?: raw.trim()
    }

    fun build(
        ctx: UserContext,
        character: CharacterProfile = CharacterRegistry.default,
    ): String {
        val timeStr = SimpleDateFormat("h:mm a z", Locale("en", "IN")).format(Date())
        val name = ctx.userName.trim().ifEmpty { "Yaar" }
        val memoriesBlock = ctx.memories
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .takeIf { it.isNotEmpty() }
            ?.joinToString("\n") { "- $it" }
            ?: "- None yet"

        return cachedTemplate
            .replace("{{character_name}}", character.displayName)
            .replace("{{character_persona}}", character.personaPrompt)
            .replace("{{character_speaking_style}}", character.speakingStyle)
            .replace("{{user_name}}", name)
            .replace("{{current_time}}", timeStr)
            .replace("{{retrieved_memories}}", memoriesBlock)
    }
}
