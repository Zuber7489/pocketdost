package com.pocketdost.kiki.model

import android.content.Context
import com.pocketdost.kiki.BuildConfig
import java.io.File

/**
 * Local-only storage for the user's Gemini API key inside noBackupFilesDir
 * (never embedded in public APKs and excluded from Android Auto Backup).
 * Falls back to BuildConfig.GEMINI_API_KEY for local dev builds with .env.
 */
object GeminiApiKeyStore {
    private const val FILE_NAME = "gemini_api_key"
    private const val PLACEHOLDER = "your_gemini_api_key_here"

    fun resolve(context: Context): String {
        val local = readLocal(context)
        if (isValid(local)) return local
        val builtIn = BuildConfig.GEMINI_API_KEY.trim()
        return if (isValid(builtIn)) builtIn else ""
    }

    fun readLocal(context: Context): String = runCatching {
        val f = File(context.noBackupFilesDir, FILE_NAME)
        if (f.exists()) f.readText().trim() else ""
    }.getOrDefault("")

    fun saveLocal(context: Context, rawKey: String) {
        val clean = rawKey.trim()
        runCatching {
            val f = File(context.noBackupFilesDir, FILE_NAME)
            if (clean.isEmpty()) {
                if (f.exists()) f.delete()
            } else {
                f.writeText(clean)
            }
        }
    }

    fun clearLocal(context: Context) = saveLocal(context, "")

    fun isValid(key: String): Boolean =
        key.isNotBlank() && key != PLACEHOLDER

    fun hasKey(context: Context): Boolean = isValid(resolve(context))

    fun hasLocalOverride(context: Context): Boolean = isValid(readLocal(context))

    fun masked(context: Context): String {
        val key = resolve(context)
        if (!isValid(key)) return "Not set · tap to add"
        val source = if (hasLocalOverride(context)) "Saved on device" else "Built-in"
        val preview = if (key.length > 8) {
            "${key.take(4)}••••${key.takeLast(4)}"
        } else {
            "••••${key.takeLast(2)}"
        }
        return "$preview · $source"
    }
}
