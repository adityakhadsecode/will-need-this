package com.willneedthis.app.core.whisper

import com.willneedthis.app.core.audio.WavFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/** No model is installed yet; the voice note is kept and transcribed once one is. */
class NoWhisperModelException : Exception("No speech model installed")

/**
 * Runs whisper.cpp fully on-device. A whisper context isn't thread-safe and holds
 * 100+ MB, so all work runs on one dedicated thread behind a mutex, and the model is
 * released after a minute without use.
 */
@Singleton
class WhisperEngine @Inject constructor(private val models: WhisperModelManager) {

    data class Transcript(val text: String, val language: String?, val model: String)

    private val dispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "wnt-whisper").apply { priority = Thread.NORM_PRIORITY - 1 }
    }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutex = Mutex()

    private var context = 0L
    private var loadedPath: String? = null
    private var multilingual = true
    private var releaseJob: Job? = null

    val isSupported: Boolean get() = WhisperLib.isAvailable

    suspend fun hasModel(): Boolean = models.activeModelFile() != null

    /**
     * Transcribes a 16-bit PCM WAV. [language] is an ISO code or "auto".
     * Throws [NoWhisperModelException] when no model is installed.
     */
    suspend fun transcribe(wav: File, language: String = "auto"): Transcript = mutex.withLock {
        val model = models.activeModelFile() ?: throw NoWhisperModelException()
        if (!WhisperLib.isAvailable) throw IOException("On-device speech isn't supported on this device")
        withContext(dispatcher) {
            releaseJob?.cancel()
            val samples = WavFile.readMono16k(wav)
            val label = models.displayName(model)
            if (samples.size < MIN_SAMPLES || rms(samples) < SILENCE_RMS) {
                scheduleRelease()
                return@withContext Transcript("", null, label)
            }
            ensureLoaded(model)
            val lang = when {
                !multilingual -> "en"
                language.isBlank() -> "auto"
                else -> language
            }
            val bytes = WhisperLib.nativeTranscribe(context, samples, threadCount(), lang, false)
                ?: throw IOException("Transcription failed")
            val text = clean(String(bytes, Charsets.UTF_8))
            val detected = if (lang == "auto") WhisperLib.nativeDetectedLanguage(context) else lang
            scheduleRelease()
            Transcript(text, detected, label)
        }
    }

    /** Frees the loaded model now, e.g. when the active model changes or is deleted. */
    suspend fun release() = mutex.withLock {
        withContext(dispatcher) { freeContext() }
    }

    private fun ensureLoaded(model: File) {
        if (context != 0L && loadedPath == model.absolutePath) return
        freeContext()
        val ctx = WhisperLib.nativeInit(model.absolutePath)
        if (ctx == 0L) throw IOException("The speech model couldn't be loaded. It may be damaged; try downloading it again.")
        context = ctx
        loadedPath = model.absolutePath
        multilingual = WhisperLib.nativeIsMultilingual(ctx)
    }

    private fun freeContext() {
        if (context != 0L) WhisperLib.nativeFree(context)
        context = 0L
        loadedPath = null
    }

    private fun scheduleRelease() {
        releaseJob?.cancel()
        releaseJob = scope.launch {
            delay(IDLE_RELEASE_MS)
            mutex.withLock { freeContext() }
        }
    }

    private fun threadCount(): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        return (cores - 2).coerceIn(1, 4)
    }

    private fun rms(samples: FloatArray): Double {
        var sum = 0.0
        for (s in samples) sum += s * s
        return sqrt(sum / samples.size)
    }

    private fun clean(raw: String): String = raw
        .replace(BRACKETED, " ")
        .replace(SOUND_TAGS, " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private companion object {
        const val MIN_SAMPLES = WavFile.WHISPER_SAMPLE_RATE * 3 / 10
        /** Below this the clip is silence; whisper would hallucinate "Thank you." on it. */
        const val SILENCE_RMS = 0.0025
        const val IDLE_RELEASE_MS = 60_000L
        val BRACKETED = Regex("""\[[^\]]{1,40}]""")
        val SOUND_TAGS = Regex(
            """\((?:music|applause|laughs?|laughter|silence|inaudible|noise|blank[_ ]audio|sighs?|coughs?)[^)]{0,20}\)""",
            RegexOption.IGNORE_CASE,
        )
    }
}
