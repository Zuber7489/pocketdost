package com.pocketdost.kiki.prompt

import android.content.Context
import com.pocketdost.kiki.model.ActiveMode
import com.pocketdost.kiki.model.StudyPhase
import com.pocketdost.kiki.model.UserContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class KikiPromptBuilder(private val appContext: Context) {

    private val cachedTemplate: String by lazy {
        val raw = appContext.assets.open("kiki_system_prompt.md")
            .bufferedReader()
            .use { it.readText() }
        val regex = Regex("""## System Prompt\s+```markdown\r?\n([\s\S]*?)\r?\n```""")
        val match = regex.find(raw)
        match?.groupValues?.getOrNull(1)?.trim() ?: raw.trim()
    }

    fun build(ctx: UserContext): String {
        val userName = ctx.userName.trim().ifEmpty { "yaar" }
        val timeStr = SimpleDateFormat("h:mm a z", Locale("en", "IN")).format(Date())
        val streak = ctx.streakDays.coerceAtLeast(0)
        val memoriesBlock = ctx.memories
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .takeIf { it.isNotEmpty() }
            ?.joinToString("\n") { "- $it" }
            ?: "- None"

        val studySuffix = if (ctx.activeMode == ActiveMode.STUDY_BUDDY && ctx.studyPhase != StudyPhase.IDLE) {
            "\n- Study Block Status: Currently in ${ctx.studyPhase.name} phase"
        } else {
            ""
        }

        return cachedTemplate
            .replace("{{user_name}}", userName)
            .replace("{{current_time}}", timeStr)
            .replace("{{streak_days}}", streak.toString())
            .replace("{{active_mode}}", ctx.activeMode.name)
            .replace("{{retrieved_memories}}", memoriesBlock) + studySuffix
    }
}
