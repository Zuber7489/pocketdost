package com.pocketdost.kiki.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Base64
import com.pocketdost.kiki.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

/**
 * Fetches, caches, and plays a brief Hinglish greeting preview for each Kiki voice preset.
 */
class VoicePreviewHelper(private val appContext: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private var activePlayer: MediaPlayer? = null

    suspend fun playPreview(voiceName: String, onFinished: (String?) -> Unit) {
        val wavFile = File(appContext.cacheDir, "voice_preview_${voiceName.lowercase()}.wav")
        val readyFile = withContext(Dispatchers.IO) {
            if (wavFile.exists() && wavFile.length() > 100) {
                wavFile
            } else {
                fetchAndCacheWav(voiceName, wavFile)
            }
        }

        if (readyFile == null) {
            withContext(Dispatchers.Main) { onFinished("Preview unavailable offline") }
            return
        }

        withContext(Dispatchers.Main) {
            stop()
            runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    setDataSource(readyFile.absolutePath)
                    setOnCompletionListener {
                        it.release()
                        if (activePlayer === it) activePlayer = null
                        onFinished(null)
                    }
                    setOnErrorListener { mp, _, _ ->
                        mp.release()
                        if (activePlayer === mp) activePlayer = null
                        onFinished("Could not play preview")
                        true
                    }
                    prepare()
                    start()
                    activePlayer = this
                }
            }.onFailure {
                onFinished("Could not play preview")
            }
        }
    }

    fun stop() {
        runCatching {
            activePlayer?.stop()
            activePlayer?.release()
        }
        activePlayer = null
    }

    private fun fetchAndCacheWav(voiceName: String, outFile: File): File? {
        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isEmpty() || apiKey == "your_gemini_api_key_here") return null

        val bodyObj = buildJsonObject {
            put("model", "gemini-3.8-flash-tts")
            put(
                "input",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("type", "user_input")
                            put(
                                "content",
                                buildJsonArray {
                                    add(
                                        buildJsonObject {
                                            put("type", "text")
                                            put("text", "Arre yaar, kaisa chal raha hai? Main Kiki hoon!")
                                            put(
                                                "annotations",
                                                buildJsonArray {
                                                    add(
                                                        buildJsonObject {
                                                            put("type", "speech_metadata")
                                                            put("style", "warm, cheerful, natural Indian friend")
                                                        },
                                                    )
                                                },
                                            )
                                        },
                                    )
                                },
                            )
                        },
                    )
                },
            )
            putJsonObject("response_format") {
                put("type", "audio")
            }
            putJsonObject("generation_config") {
                put(
                    "speech_config",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("voice", voiceName)
                            },
                        )
                    },
                )
            }
        }

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/interactions")
            .header("x-goog-api-key", apiKey)
            .post(bodyObj.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val raw = resp.body?.string() ?: return null
                val root = json.parseToJsonElement(raw).jsonObject

                val directData = root["output_audio"]?.jsonObject?.get("data")?.jsonPrimitive?.content
                val stepData = root["steps"]?.jsonArray
                    ?.lastOrNull { it.jsonObject["type"]?.jsonPrimitive?.content == "model_output" }
                    ?.jsonObject?.get("content")?.jsonArray
                    ?.lastOrNull { it.jsonObject["type"]?.jsonPrimitive?.content == "audio" }
                    ?.jsonObject?.get("data")?.jsonPrimitive?.content

                val b64 = directData ?: stepData ?: return null
                val decoded = Base64.decode(b64, Base64.DEFAULT)
                val wavBytes = if (decoded.size >= 4 &&
                    decoded[0] == 'R'.code.toByte() &&
                    decoded[1] == 'I'.code.toByte() &&
                    decoded[2] == 'F'.code.toByte() &&
                    decoded[3] == 'F'.code.toByte()
                ) {
                    decoded
                } else {
                    wrapPcmAsWav(decoded, 24000, 1, 16)
                }
                outFile.writeBytes(wavBytes)
                outFile
            }
        }.getOrNull()
    }

    private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + pcm.size)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1.toShort())
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray())
            putInt(pcm.size)
        }.array()
        return ByteArrayOutputStream(44 + pcm.size).apply {
            write(header)
            write(pcm)
        }.toByteArray()
    }
}
