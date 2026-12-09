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
 * Lightweight offline wake-word detector using Sherpa-ONNX 3.3M Zipformer KWS.
 * Runs strictly while the app is open and the Gemini Live voice session is idle.
 */
class WakeWordEngine(private val appContext: Context) {

    companion object {
        private const val TAG = "WakeWordEngine"
        private const val SAMPLE_RATE = 16000
    }

    private val lock = Any()
    private val running = AtomicBoolean(false)

    @Volatile
    private var spotter: KeywordSpotter? = null

    @Volatile
    private var activeRecorder: AudioRecord? = null

    @Volatile
    private var listenJob: Job? = null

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

            val stream = kws.createStream()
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
                        floatBuf[i] = shortBuf[i] / 32768.0f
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
