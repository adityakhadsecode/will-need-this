package com.willneedthis.app.presentation.common

import com.willneedthis.app.core.audio.AudioRecorder
import com.willneedthis.app.core.files.FileStore
import com.willneedthis.app.core.settings.SettingsRepository
import com.willneedthis.app.core.whisper.NoWhisperModelException
import com.willneedthis.app.core.whisper.WhisperEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Record, then transcribe on-device. Used by Record & Save in the capture sheet, voice
 * notes on the detail screen, and the mic in the Vault and Ask search fields.
 */
class VoiceInput @Inject constructor(
    private val recorder: AudioRecorder,
    private val files: FileStore,
    private val whisper: WhisperEngine,
    private val settings: SettingsRepository,
) {
    sealed interface State {
        data object Idle : State
        data class Listening(val elapsedMs: Long, val levels: List<Float>) : State
        data class Transcribing(val recording: AudioRecorder.Recording) : State
        data class Done(val result: Result) : State
        data class Failed(val message: String) : State
    }

    data class Result(
        val recording: AudioRecorder.Recording,
        val text: String?,
        val language: String?,
        val model: String?,
        /** No speech model installed yet: the audio is kept and transcribed later. */
        val noModel: Boolean,
        val error: String?,
        /** Transcription was deliberately left for later (auto-transcribe is off). */
        val deferred: Boolean = false,
    )

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private var watcher: Job? = null
    private var finishing: Job? = null
    private var transcribe = true

    /**
     * Caller must already hold RECORD_AUDIO. [onResult] runs once transcription ends.
     * With [transcribe] false the audio is returned untouched, for transcription later.
     */
    fun start(scope: CoroutineScope, maxDurationMs: Long, prefix: String, transcribe: Boolean = true, onResult: (Result) -> Unit) {
        if (_state.value is State.Listening || _state.value is State.Transcribing) return
        this.transcribe = transcribe
        try {
            recorder.start(scope, files.newScratchRecording(prefix), maxDurationMs)
        } catch (e: Exception) {
            _state.value = State.Failed(e.message ?: "The microphone is unavailable")
            return
        }
        _state.value = State.Listening(0, emptyList())
        watcher = scope.launch {
            recorder.live.collect { live ->
                if (live.isRecording) _state.value = State.Listening(live.elapsedMs, live.levels)
                if (live.limitReached) stop(scope, onResult)
            }
        }
    }

    /** Stops recording and transcribes. */
    fun stop(scope: CoroutineScope, onResult: (Result) -> Unit) {
        if (finishing?.isActive == true) return
        finishing = scope.launch {
            watcher?.cancel()
            val recording = recorder.stop()
            if (recording == null) {
                _state.value = State.Failed("That was too short. Hold on a moment longer.")
                return@launch
            }
            if (!transcribe) {
                val result = Result(recording, null, null, null, noModel = false, error = null, deferred = true)
                _state.value = State.Done(result)
                onResult(result)
                return@launch
            }
            _state.value = State.Transcribing(recording)
            val result = try {
                val transcript = whisper.transcribe(recording.file, settings.settings.first().whisperLanguage)
                Result(recording, transcript.text.ifBlank { null }, transcript.language, transcript.model, noModel = false, error = null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoWhisperModelException) {
                Result(recording, null, null, null, noModel = true, error = null)
            } catch (e: Exception) {
                Result(recording, null, null, null, noModel = false, error = e.message ?: "Transcription failed")
            }
            _state.value = State.Done(result)
            onResult(result)
        }
    }

    /** Throws the recording away. */
    fun cancel(scope: CoroutineScope) {
        watcher?.cancel()
        finishing?.cancel()
        scope.launch {
            recorder.cancel()
            (state.value as? State.Done)?.result?.recording?.file?.delete()
            _state.value = State.Idle
        }
    }

    fun reset() {
        _state.value = State.Idle
    }

    /** Synchronous teardown for ViewModel.onCleared(), when no scope is left to suspend in. */
    fun release() {
        watcher?.cancel()
        finishing?.cancel()
        recorder.releaseNow()
        _state.value = State.Idle
    }
}
