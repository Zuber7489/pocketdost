package com.pocketdost.kiki.live

import com.pocketdost.kiki.BuildConfig
import com.pocketdost.kiki.model.CharacterMood
import com.pocketdost.kiki.model.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class TextReply(
    val text: String,
    val mood: CharacterMood?,
)

class GeminiTextClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    suspend fun sendMessage(
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
    ): Result<TextReply> = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isEmpty() || apiKey == "your_gemini_api_key_here") {
            return@withContext Result.failure(IllegalStateException("GEMINI_API_KEY is missing in .env"))
        }

        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/${BuildConfig.GEMINI_TEXT_MODEL}:generateContent?key=$apiKey"

        val contents = buildJsonArray {
            history.takeLast(12).forEach { msg ->
                add(
                    buildJsonObject {
                        put("role", if (msg.isUser) "user" else "model")
                        putJsonArray("parts") {
                            add(buildJsonObject { put("text", msg.text) })
                        }
                    },
                )
            }
            add(
                buildJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        add(buildJsonObject { put("text", userMessage) })
                    }
                },
            )
        }

        val bodyJson = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") {
                    add(buildJsonObject { put("text", systemPrompt) })
                }
            }
            put("contents", contents)
            putJsonArray("tools") {
                add(
                    buildJsonObject {
                        putJsonArray("functionDeclarations") {
                            add(
                                buildJsonObject {
                                    put("name", "set_character_mood")
                                    put(
                                        "description",
                                        "Silently updates Kiki's on-screen Rive expression when emotional tone shifts.",
                                    )
                                    putJsonObject("parameters") {
                                        put("type", "OBJECT")
                                        putJsonObject("properties") {
                                            putJsonObject("mood") {
                                                put("type", "STRING")
                                                putJsonArray("enum") {
                                                    CharacterMood.entries.forEach {
                                                        add(JsonPrimitive(it.wireName))
                                                    }
                                                }
                                            }
                                        }
                                        putJsonArray("required") {
                                            add(JsonPrimitive("mood"))
                                        }
                                    }
                                },
                            )
                        }
                    },
                )
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.85)
            }
        }

        try {
            val request = Request.Builder()
                .url(url)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Gemini API error (${response.code}): $raw"),
                    )
                }

                val root = json.parseToJsonElement(raw).jsonObject
                val parts = root["candidates"]
                    ?.jsonArray
                    ?.firstOrNull()
                    ?.jsonObject
                    ?.get("content")
                    ?.jsonObject
                    ?.get("parts")
                    ?.jsonArray
                    .orEmpty()

                var detectedMood: CharacterMood? = null
                val textParts = mutableListOf<String>()

                for (partEl in parts) {
                    val partObj = partEl.jsonObject
                    partObj["text"]?.jsonPrimitive?.content?.let { textParts.add(it) }
                    val fc = partObj["functionCall"]?.jsonObject
                    if (fc != null && fc["name"]?.jsonPrimitive?.content == "set_character_mood") {
                        val moodName = fc["args"]?.jsonObject?.get("mood")?.jsonPrimitive?.content
                        detectedMood = CharacterMood.fromWireName(moodName)
                    }
                }

                val replyText = textParts.joinToString(" ").trim()
                    .ifEmpty { "Haan yaar, sun rahi hoon — bol kya hua?" }

                Result.success(TextReply(text = replyText, mood = detectedMood))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
