package com.pocketdost.kiki.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicInteger

/**
 * Handles 16 kHz mono PCM16 microphone capture and 24 kHz mono PCM16 speaker playback
 * for the Gemini Live API.
 */
class PcmAudioEngine {

    companion object {
        const val INPUT_SAMPLE_RATE = 16000
        const val OUTPUT_SAMPLE_RATE = 24000
    }

    enum class ChimeType { WAKE, END, POKE }

    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var captureJob: Job? = null

    private sealed interface PlaybackPacket {
        class Audio(val pcm24k: ByteArray, val gen: Int) : PlaybackPacket
        class TurnEnd(val gen: Int) : PlaybackPacket
    }

    private var audioTrack: AudioTrack? = null
    private val playbackLock = Any()
    private val playbackSessionGen = AtomicInteger(0)
    private val playbackGen = AtomicInteger(0)
    private val pendingPacketCount = AtomicInteger(0)
    private var playbackChannel = Channel<PlaybackPacket>(Channel.UNLIMITED)
    private var playbackJob: Job? = null

    @Volatile
    var playbackGain: Float = 1.85f

    @Volatile
    var isMicMuted: Boolean = false

    @SuppressLint("MissingPermission")
    fun startCapture(
        scope: CoroutineScope,
        onPcmChunk: (ByteArray) -> Unit,
        onMicAmplitude: (Float) -> Unit = {},
        onError: (String) -> Unit,
    ) {
        stopCapture()

        val minBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf == AudioRecord.ERROR || minBuf == AudioRecord.ERROR_BAD_VALUE) {
            onError("Microphone does not support 16kHz PCM capture.")
            return
        }

        val bufferSize = maxOf(minBuf * 2, 3200) // ~100ms chunks at 16kHz
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            onError("Failed to initialize AudioRecord.")
            return
        }

        val sessionId = recorder.audioSessionId
        if (AcousticEchoCanceler.isAvailable()) {
            echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
        }
        if (NoiseSuppressor.isAvailable()) {
            noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
        }

        audioRecord = recorder
        recorder.startRecording()

        captureJob = scope.launch(Dispatchers.IO) {
            val chunk = ByteArray(3200)
            while (isActive && recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                val read = recorder.read(chunk, 0, chunk.size)
                if (read > 0) {
                    if (isMicMuted) {
                        onMicAmplitude(0f)
                        continue
                    }
                    val bytes = chunk.copyOf(read)
                    onMicAmplitude(computePcmAmplitude(bytes, read))
                    onPcmChunk(bytes)
                }
            }
        }
    }

    fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
        try {
            audioRecord?.stop()
        } catch (_: IllegalStateException) {
        }
        audioRecord?.release()
        audioRecord = null
        echoCanceler?.release()
        echoCanceler = null
        noiseSuppressor?.release()
        noiseSuppressor = null
    }

    fun startPlayback(
        scope: CoroutineScope,
        onVoiceAmplitude: (Float) -> Unit = {},
        onPlaybackDrained: () -> Unit = {},
    ) {
        stopPlayback()
        val mySessionGen = playbackSessionGen.incrementAndGet()
        val channel = Channel<PlaybackPacket>(Channel.UNLIMITED)
        playbackChannel = channel

        val track = synchronized(playbackLock) {
            val minBuf = AudioTrack.getMinBufferSize(
                OUTPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(minBuf * 2, 9600))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also {
                    it.play()
                    audioTrack = it
                }
        }

        playbackJob = scope.launch(Dispatchers.IO) {
            val ampTimeline = ArrayDeque<Pair<Long, Float>>()
            var writtenFrames = 0L
            var lastTurnGen = playbackGen.get()

            fun readPlayedFrames(): Long = try {
                track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
            } catch (_: IllegalStateException) {
                writtenFrames
            }

            fun currentSyncedAmp(fallbackAmp: Float): Float {
                val played = readPlayedFrames()
                while (ampTimeline.size > 1 && ampTimeline.first().first <= played) {
                    ampTimeline.removeFirst()
                }
                return ampTimeline.firstOrNull()?.second ?: fallbackAmp
            }

            for (packet in channel) {
                pendingPacketCount.updateAndGet { c -> (c - 1).coerceAtLeast(0) }
                if (!isActive || playbackSessionGen.get() != mySessionGen) break
                val curTurnGen = playbackGen.get()
                if (curTurnGen != lastTurnGen) {
                    writtenFrames = 0L
                    ampTimeline.clear()
                    lastTurnGen = curTurnGen
                }
                when (packet) {
                    is PlaybackPacket.Audio -> {
                        if (packet.gen != playbackGen.get()) continue
                        val gain = playbackGain.coerceIn(0.5f, 3.0f)
                        val processed = if (gain == 1.0f) packet.pcm24k else applyGain(packet.pcm24k, gain)
                        val sliceBytes = 1920 // ~40 ms at 24 kHz mono PCM16
                        var offset = 0
                        while (offset < processed.size &&
                            isActive &&
                            playbackSessionGen.get() == mySessionGen &&
                            packet.gen == playbackGen.get()
                        ) {
                            val len = minOf(sliceBytes, processed.size - offset)
                            val amp = computePcmAmplitude(processed, len, offset)
                            val framesWritten = synchronized(playbackLock) {
                                val t = audioTrack ?: return@synchronized 0
                                if (packet.gen != playbackGen.get()) return@synchronized 0
                                if (t.playState != AudioTrack.PLAYSTATE_PLAYING) {
                                    t.play()
                                }
                                val bytes = t.write(processed, offset, len)
                                if (bytes > 0) bytes / 2 else 0
                            }
                            if (framesWritten > 0) {
                                writtenFrames += framesWritten
                                ampTimeline.addLast(writtenFrames to amp)
                                onVoiceAmplitude(currentSyncedAmp(amp))
                            }
                            offset += len
                        }
                    }

                    is PlaybackPacket.TurnEnd -> {
                        if (packet.gen != playbackGen.get()) continue
                        val startDrainMs = System.currentTimeMillis()
                        val remainingFrames = (writtenFrames - readPlayedFrames()).coerceAtLeast(0L)
                        val maxWaitMs = ((remainingFrames * 1000L) / OUTPUT_SAMPLE_RATE + 80L).coerceIn(60L, 420L)
                        while (isActive &&
                            playbackSessionGen.get() == mySessionGen &&
                            packet.gen == playbackGen.get() &&
                            pendingPacketCount.get() == 0 &&
                            System.currentTimeMillis() - startDrainMs < maxWaitMs
                        ) {
                            val played = readPlayedFrames()
                            while (ampTimeline.isNotEmpty() && ampTimeline.first().first <= played) {
                                ampTimeline.removeFirst()
                            }
                            if (ampTimeline.isEmpty() || played >= writtenFrames) break
                            onVoiceAmplitude(ampTimeline.first().second)
                            delay(35L)
                        }
                        if (playbackSessionGen.get() == mySessionGen &&
                            packet.gen == playbackGen.get() &&
                            pendingPacketCount.get() == 0
                        ) {
                            ampTimeline.clear()
                            onVoiceAmplitude(0f)
                            onPlaybackDrained()
                        }
                    }
                }
            }
        }
    }

    fun enqueuePlaybackPcm(pcm24k: ByteArray) {
        if (pcm24k.isEmpty()) return
        if (playbackChannel.trySend(PlaybackPacket.Audio(pcm24k, playbackGen.get())).isSuccess) {
            pendingPacketCount.incrementAndGet()
        }
    }

    fun markTurnAudioComplete() {
        if (playbackChannel.trySend(PlaybackPacket.TurnEnd(playbackGen.get())).isSuccess) {
            pendingPacketCount.incrementAndGet()
        }
    }

    private fun applyGain(pcm16: ByteArray, gain: Float): ByteArray {
        val out = ByteArray(pcm16.size)
        var i = 0
        while (i + 1 < pcm16.size) {
            val lo = pcm16[i].toInt() and 0xFF
            val hi = pcm16[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val scaled = (sample * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = (scaled and 0xFF).toByte()
            out[i + 1] = ((scaled ushr 8) and 0xFF).toByte()
            i += 2
        }
        return out
    }

    private fun computePcmAmplitude(pcm16: ByteArray, length: Int, offset: Int = 0): Float {
        if (length < 2) return 0f
        var sumSq = 0.0
        val samples = length / 2
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            val lo = pcm16[i].toInt() and 0xFF
            val hi = pcm16[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val norm = sample / 32768.0
            sumSq += norm * norm
            i += 2
        }
        val rms = kotlin.math.sqrt(sumSq / samples).toFloat()
        return (rms * 3.6f).coerceIn(0f, 1f)
    }

    fun interruptPlayback() {
        playbackGen.incrementAndGet()
        while (playbackChannel.tryReceive().isSuccess) {
            // Drain stale pre-interruption audio packets immediately
        }
        pendingPacketCount.set(0)
        synchronized(playbackLock) {
            val track = audioTrack ?: return
            try {
                track.pause()
                track.flush()
                track.play()
            } catch (_: IllegalStateException) {
            }
        }
    }

    fun stopPlayback() {
        playbackSessionGen.incrementAndGet()
        playbackGen.incrementAndGet()
        pendingPacketCount.set(0)
        playbackChannel.close()
        playbackJob?.cancel()
        playbackJob = null
        synchronized(playbackLock) {
            try {
                audioTrack?.stop()
            } catch (_: IllegalStateException) {
            }
            audioTrack?.release()
            audioTrack = null
        }
    }

    fun playChime(scope: CoroutineScope, type: ChimeType) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val sr = 24000
                val samples = when (type) {
                    ChimeType.WAKE -> synthesizeTwoTone(sr, 523.25, 659.25, 0.065, 0.095, 0.18)
                    ChimeType.END -> synthesizeTwoTone(sr, 659.25, 493.88, 0.055, 0.085, 0.15)
                    ChimeType.POKE -> synthesizeTwoTone(sr, 783.99, 1046.50, 0.035, 0.055, 0.14)
                }
                val pcmBytes = ByteArray(samples.size * 2)
                for (i in samples.indices) {
                    val v = samples[i].toInt()
                    pcmBytes[i * 2] = (v and 0xFF).toByte()
                    pcmBytes[i * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(pcmBytes.size)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcmBytes, 0, pcmBytes.size)
                track.play()
                kotlinx.coroutines.delay((samples.size * 1000L / sr) + 60L)
                track.stop()
                track.release()
            }
        }
    }

    private fun synthesizeTwoTone(
        sampleRate: Int,
        f1: Double,
        f2: Double,
        d1Sec: Double,
        d2Sec: Double,
        amp: Double,
    ): ShortArray {
        val n1 = (sampleRate * d1Sec).toInt()
        val n2 = (sampleRate * d2Sec).toInt()
        val out = ShortArray(n1 + n2)
        for (i in 0 until n1) {
            val t = i.toDouble() / sampleRate
            val env = kotlin.math.sin(Math.PI * i / n1)
            out[i] = (kotlin.math.sin(2.0 * Math.PI * f1 * t) * env * amp * Short.MAX_VALUE).toInt().toShort()
        }
        for (i in 0 until n2) {
            val t = i.toDouble() / sampleRate
            val env = kotlin.math.sin(Math.PI * i / n2) * (1.0 - (i.toDouble() / n2) * 0.35)
            out[n1 + i] = (kotlin.math.sin(2.0 * Math.PI * f2 * t) * env * amp * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
