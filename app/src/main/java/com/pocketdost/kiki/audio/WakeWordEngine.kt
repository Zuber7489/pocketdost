package com.pocketdost.kiki.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Smart offline wake-word detector using Sherpa-ONNX 3.3M Zipformer KWS.
 * Supports ANY user-customized wake phrase via dynamic BPE tokenization
 * plus natural greetings ("Hey ...", "Hello ...", "Hi ...") and mic gain boost.
 */
class WakeWordEngine(private val appContext: Context) {

    companion object {
        private const val TAG = "WakeWordEngine"
        private const val SAMPLE_RATE = 16000
        private const val MIC_GAIN = 2.0f
    }

    private val lock = Any()
    private val running = AtomicBoolean(false)

    @Volatile
    private var spotter: KeywordSpotter? = null

    @Volatile
    private var tokenSet: Set<String>? = null

    @Volatile
    private var activeRecorder: AudioRecord? = null

    @Volatile
    private var listenJob: Job? = null

    private fun ensureTokens(): Set<String> {
        tokenSet?.let { return it }
        return synchronized(lock) {
            tokenSet ?: runCatching {
                appContext.assets.open("kws/tokens.txt").bufferedReader().useLines { lines ->
                    lines.mapNotNull { line ->
                        line.trim().substringBefore(' ').takeIf { it.isNotEmpty() && !it.startsWith("<") }
                    }.toSet()
                }
            }.getOrDefault(emptySet()).also { tokenSet = it }
        }
    }

    private fun tokenizeWord(word: String, tokens: Set<String>, isFirstWord: Boolean = true): List<String> {
        val clean = word.uppercase().filter { it in 'A'..'Z' }
        if (clean.isEmpty()) return emptyList()
        val withPrefix = if (isFirstWord) "\u2581$clean" else clean
        val result = mutableListOf<String>()
        var i = 0
        while (i < withPrefix.length) {
            var matched: String? = null
            val maxLen = minOf(withPrefix.length - i, 10)
            for (len in maxLen downTo 1) {
                val cand = withPrefix.substring(i, i + len)
                if (tokens.contains(cand)) {
                    matched = cand
                    break
                }
            }
            if (matched != null) {
                result.add(matched)
                i += matched.length
            } else {
                // Skip unknown char gracefully
                i += 1
            }
        }
        return result
    }

    private fun buildRuntimeKeywords(rawPhrase: String): String {
        val tokens = ensureTokens()
        if (tokens.isEmpty()) return ""

        val cleaned = rawPhrase
            .replace(Regex("[^a-zA-Z\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return ""

        val words = cleaned.split(" ").filter { it.isNotBlank() }
        val lines = LinkedHashSet<String>()

        fun addPhrase(phraseWords: List<String>, score: String, threshold: String) {
            val allTokens = phraseWords.flatMap { tokenizeWord(it, tokens, isFirstWord = true) }
            if (allTokens.isNotEmpty()) {
                lines.add("${allTokens.joinToString(" ")} :$score #$threshold")
            }
        }

        // Exact user wake phrase (highest priority, tuned for Indian English & soft mics)
        addPhrase(words, "2.1", "0.14")

        // If user set a short base name like "Kiki" or "Jarvis", auto-add smart greeting variants
        val baseWord = if (words.size >= 2 && words.first().lowercase() in listOf("hey", "hi", "hello", "ok", "okay", "oye")) {
            words.drop(1)
        } else {
            words
        }
        if (baseWord.isNotEmpty()) {
            addPhrase(baseWord, "2.0", "0.15")
            addPhrase(listOf("HEY") + baseWord, "1.9", "0.12")
            addPhrase(listOf("HELLO") + baseWord, "1.9", "0.12")
            addPhrase(listOf("HI") + baseWord, "1.9", "0.12")
            addPhrase(listOf("OK") + baseWord, "1.9", "0.12")
            addPhrase(listOf("OYE") + baseWord, "1.9", "0.12")
        }

        return lines.joinToString("\n").also {
            Log.i(TAG, "Built runtime wake keywords for '$rawPhrase':\n$it")
        }
    }

    private fun ensureSpotter(): KeywordSpotter? {
        spotter?.let { return it }
        return synchronized(lock) {
            spotter ?: runCatching {
                val config = KeywordSpotterConfig(
                    featConfig = FeatureConfig(
                        sampleRate = SAMPLE_RATE,
                        featureDim = 80,
                    ),
                    modelConfig = OnlineModelConfig(
                        transducer = OnlineTransducerModelConfig(
                            encoder = "kws/encoder.int8.onnx",
                            decoder = "kws/decoder.int8.onnx",
                            joiner = "kws/joiner.int8.onnx",
                        ),
                        tokens = "kws/tokens.txt",
                        numThreads = 2,
                        debug = false,
                        provider = "cpu",
                    ),
                    keywordsFile = "kws/keywords.txt",
                )
                KeywordSpotter(assetManager = appContext.assets, config = config).also {
                    spotter = it
                    Log.i(TAG, "Offline KWS spotter initialized")
                }
            }.onFailure { err ->
                Log.e(TAG, "Failed to initialize KeywordSpotter", err)
            }.getOrNull()
        }
    }

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        customPhrase: String = "Hey Kiki",
        onKeywordDetected: (String) -> Unit,
        onStateChange: (Boolean) -> Unit,
    ) {
        if (!running.compareAndSet(false, true)) return

        val prevJob = listenJob
        listenJob = scope.launch(Dispatchers.IO) {
            prevJob?.join()
            if (!running.get()) {
                scope.launch(Dispatchers.Main) { onStateChange(false) }
                return@launch
            }

            val kws = ensureSpotter()
            if (kws == null) {
                running.set(false)
                scope.launch(Dispatchers.Main) { onStateChange(false) }
                return@launch
            }

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf == AudioRecord.ERROR || minBuf == AudioRecord.ERROR_BAD_VALUE) {
                running.set(false)
                scope.launch(Dispatchers.Main) { onStateChange(false) }
                return@launch
            }

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, 6400),
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                running.set(false)
                scope.launch(Dispatchers.Main) { onStateChange(false) }
                return@launch
            }

            val runtimeKeywords = buildRuntimeKeywords(customPhrase)
            val stream = runCatching {
                if (runtimeKeywords.isNotBlank()) kws.createStream(runtimeKeywords) else kws.createStream()
            }.getOrElse {
                Log.w(TAG, "Custom keywords failed, using default keywords.txt: ${it.message}")
                kws.createStream()
            }

            activeRecorder = recorder
            var detectedKeyword: String? = null

            try {
                recorder.startRecording()
                scope.launch(Dispatchers.Main) { onStateChange(true) }

                val shortBuf = ShortArray(1600) // 100 ms chunks at 16 kHz
                val floatBuf = FloatArray(1600)

                while (isActive && running.get() && recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val read = recorder.read(shortBuf, 0, shortBuf.size)
                    if (read <= 0) continue

                    for (i in 0 until read) {
                        val boosted = (shortBuf[i] / 32768.0f) * MIC_GAIN
                        floatBuf[i] = boosted.coerceIn(-1.0f, 1.0f)
                    }
                    val samples = if (read == floatBuf.size) floatBuf else floatBuf.copyOf(read)
                    stream.acceptWaveform(samples, SAMPLE_RATE)

                    while (kws.isReady(stream)) {
                        kws.decode(stream)
                    }

                    val result = kws.getResult(stream)
                    if (result.keyword.isNotEmpty()) {
                        Log.i(TAG, "Wake word detected: ${result.keyword}")
                        kws.reset(stream)
                        detectedKeyword = result.keyword
                        running.set(false)
                        break
                    }
                }
            } catch (err: Exception) {
                Log.w(TAG, "Wake-word loop stopped: ${err.message}")
            } finally {
                running.set(false)
                activeRecorder = null
                try {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                } catch (_: IllegalStateException) {
                }
                recorder.release()
                stream.release()
                scope.launch(Dispatchers.Main) {
                    onStateChange(false)
                    detectedKeyword?.let { kw -> onKeywordDetected(kw) }
                }
            }
        }
    }

    fun stop(waitForRelease: Boolean = false) {
        running.set(false)
        try {
            activeRecorder?.stop()
        } catch (_: IllegalStateException) {
        }
        val job = listenJob
        job?.cancel()
        if (waitForRelease && job != null && job.isActive) {
            runCatching { runBlocking { job.join() } }
        }
        listenJob = null
    }

    fun release() {
        stop(waitForRelease = true)
        synchronized(lock) {
            spotter?.release()
            spotter = null
        }
    }
}
