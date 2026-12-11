package com.willneedthis.app.core.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import javax.inject.Inject
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Records 16 kHz mono PCM straight into a WAV file - the exact format whisper.cpp
 * consumes, so no transcoding is needed before transcription. One instance per screen.
 */
class AudioRecorder @Inject constructor() {

    data class Recording(val file: File, val durationMs: Long, val waveform: List<Int>)

    data class LiveState(
        val isRecording: Boolean = false,
        val elapsedMs: Long = 0,
        /** Most recent levels (0..1), newest last, for the live waveform. */
        val levels: List<Float> = emptyList(),
        val limitReached: Boolean = false,
    )

    private val _live = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = _live.asStateFlow()

    private var audioRecord: AudioRecord? = null
    private var job: Job? = null
    private var file: File? = null
    private var dataBytes = 0L
    private val history = ArrayList<Float>()

    /** Caller must hold RECORD_AUDIO. Throws if the microphone can't be opened. */
    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, output: File, maxDurationMs: Long = DEFAULT_MAX_MS) {
        check(job == null) { "Already recording" }
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer, CHUNK_SAMPLES * 2) * 2,
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IllegalStateException("The microphone is unavailable")
        }
        output.parentFile?.mkdirs()
        audioRecord = record
        file = output
        dataBytes = 0
        history.clear()
        record.startRecording()
        _live.value = LiveState(isRecording = true)

        job = scope.launch(Dispatchers.IO) {
            RandomAccessFile(output, "rw").use { raf ->
                raf.setLength(0)
                WavFile.writeHeader(raf, SAMPLE_RATE, 1, 16, 0)
                val shorts = ShortArray(CHUNK_SAMPLES)
                val bytes = ByteArray(CHUNK_SAMPLES * 2)
                while (isActive) {
                    val read = record.read(shorts, 0, shorts.size)
                    if (read <= 0) continue
                    var sumSquares = 0.0
                    for (i in 0 until read) {
                        val s = shorts[i].toInt()
                        bytes[2 * i] = (s and 0xFF).toByte()
                        bytes[2 * i + 1] = ((s shr 8) and 0xFF).toByte()
                        sumSquares += s.toDouble() * s
                    }
                    raf.write(bytes, 0, read * 2)
                    dataBytes += read * 2
                    val level = levelFromRms(sqrt(sumSquares / read))
                    history += level
                    val elapsed = dataBytes * 1000 / (SAMPLE_RATE * 2)
                    _live.value = LiveState(
                        isRecording = true,
                        elapsedMs = elapsed,
                        levels = history.takeLast(LIVE_BARS),
                        limitReached = elapsed >= maxDurationMs,
                    )
                    if (elapsed >= maxDurationMs) break
                }
                WavFile.patchSizes(raf, dataBytes)
            }
        }
    }

    /** Stops and finalises the WAV. Returns null if nothing usable was captured. */
    suspend fun stop(): Recording? {
        val running = job ?: return null
        running.cancelAndJoin()
        job = null
        audioRecord?.let { record ->
            runCatching { record.stop() }
            record.release()
        }
        audioRecord = null
        val output = file ?: return null
        val durationMs = dataBytes * 1000 / (SAMPLE_RATE * 2)
        _live.value = LiveState(isRecording = false, elapsedMs = durationMs, levels = history.takeLast(LIVE_BARS))
        if (durationMs < MIN_DURATION_MS) {
            output.delete()
            return null
        }
        return Recording(output, durationMs, WavFile.compactLevels(history))
    }

    /** Stops and throws the audio away. */
    suspend fun cancel() {
        val output = file
        stop()
        output?.delete()
        _live.value = LiveState()
    }

    /** Synchronous teardown (screen closed mid-recording): drops any unfinished recording. */
    fun releaseNow() {
        val wasRecording = job != null
        job?.cancel()
        job = null
        audioRecord?.let { record ->
            runCatching { record.stop() }
            record.release()
        }
        audioRecord = null
        if (wasRecording) file?.delete()
        _live.value = LiveState()
    }

    private fun levelFromRms(rms: Double): Float {
        if (rms <= 1.0) return 0f
        val db = 20 * log10(rms / 32768.0)
        return ((db + 55) / 50).toFloat().coerceIn(0f, 1f)
    }

    companion object {
        const val SAMPLE_RATE = WavFile.WHISPER_SAMPLE_RATE
        const val DEFAULT_MAX_MS = 120_000L
        private const val CHUNK_SAMPLES = SAMPLE_RATE / 20 // 50 ms
        private const val LIVE_BARS = 64
        private const val MIN_DURATION_MS = 400L
    }
}
