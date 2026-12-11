package com.willneedthis.app.presentation.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.willneedthis.app.core.ai.AiGateway
import com.willneedthis.app.core.audio.VoicePlayer
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.SavedItemEntity
import com.willneedthis.app.core.files.FileStore
import com.willneedthis.app.core.metadata.LinkMetadata
import com.willneedthis.app.core.metadata.MetadataFetcher
import com.willneedthis.app.core.settings.SettingsRepository
import com.willneedthis.app.core.whisper.WhisperEngine
import com.willneedthis.app.data.repository.FolderMatcher
import com.willneedthis.app.data.repository.FolderRepository
import com.willneedthis.app.domain.model.TranscriptStatus
import com.willneedthis.app.domain.usecase.CapturePreview
import com.willneedthis.app.domain.usecase.CapturedVoice
import com.willneedthis.app.domain.usecase.SaveCaptureUseCase
import com.willneedthis.app.domain.usecase.SharedPayload
import com.willneedthis.app.presentation.common.VoiceInput
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

enum class CaptureMode { SHARE, RECORD, NOTE }

/** Where the save will be filed, and why. */
sealed interface FolderChoice {
    data object Auto : FolderChoice
    data class Picked(val folder: FolderEntity) : FolderChoice
    data class FromVoice(val folder: FolderEntity) : FolderChoice
    data class FromNote(val folder: FolderEntity) : FolderChoice
}

data class CaptureUiState(
    val mode: CaptureMode = CaptureMode.SHARE,
    /** Start listening as soon as the recorder opens (the launcher's Record shortcut). */
    val autoRecord: Boolean = false,
    val payload: SharedPayload = SharedPayload(),
    val preview: CapturePreview? = null,
    val metadata: LinkMetadata? = null,
    val fetchingPreview: Boolean = false,
    val duplicate: SavedItemEntity? = null,
    val duplicateFolder: String? = null,
    /** Extra note typed under a shared item. */
    val note: String = "",
    /** The note itself, in "Write a note" mode. */
    val body: String = "",
    val captured: CapturedVoice? = null,
    val pickedFolder: FolderEntity? = null,
    /** The person explicitly chose Auto/Unsorted, so mentions no longer pick a folder. */
    val pickedAuto: Boolean = false,
    val voiceFolder: FolderEntity? = null,
    val noteFolder: FolderEntity? = null,
    /** Transcribe what's said in a shared Instagram reel into its notes. */
    val transcribeReel: Boolean = false,
    /** Save was tapped mid-recording; it completes once the transcript is in. */
    val saveRequested: Boolean = false,
    val saving: Boolean = false,
    val savedIds: List<String>? = null,
    val error: String? = null,
) {
    val folder: FolderChoice
        get() = when {
            pickedFolder != null -> FolderChoice.Picked(pickedFolder)
            pickedAuto -> FolderChoice.Auto
            voiceFolder != null -> FolderChoice.FromVoice(voiceFolder)
            noteFolder != null -> FolderChoice.FromNote(noteFolder)
            else -> FolderChoice.Auto
        }

    val hasContent: Boolean
        get() = when (mode) {
            CaptureMode.NOTE -> body.isNotBlank() || captured != null
            else -> preview?.isEmpty == false || captured != null || note.isNotBlank()
        }

    /** Something the person made here would be lost by closing. */
    val hasUnsavedWork: Boolean get() = savedIds == null && (captured != null || note.isNotBlank() || body.isNotBlank())

    /** A shared Instagram reel: its audio can be transcribed into the save. */
    val canTranscribeReel: Boolean
        get() = mode == CaptureMode.SHARE && preview?.let { !it.isEmpty && SaveCaptureUseCase.canTranscribeAudio(it.type) } == true
}

@HiltViewModel
class CaptureViewModel @Inject constructor(
    private val saveCapture: SaveCaptureUseCase,
    private val metadataFetcher: MetadataFetcher,
    private val folderRepo: FolderRepository,
    private val files: FileStore,
    private val whisper: WhisperEngine,
    private val player: VoicePlayer,
    private val settings: SettingsRepository,
    ai: AiGateway,
    val voice: VoiceInput,
) : ViewModel() {

    private val _state = MutableStateFlow(CaptureUiState())
    val state: StateFlow<CaptureUiState> = _state.asStateFlow()

    val folders: StateFlow<List<FolderEntity>> =
        folderRepo.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** A chat provider is configured, so the AI will file and summarise the save. */
    val aiReady: StateFlow<Boolean> =
        ai.chatTargetFlow.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val autoTranscribe: StateFlow<Boolean> =
        settings.settings.map { it.autoTranscribe }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val _speechModelReady = MutableStateFlow<Boolean?>(null)
    val speechModelReady: StateFlow<Boolean?> = _speechModelReady.asStateFlow()

    val playerState: StateFlow<VoicePlayer.State> = player.state

    private var started = false
    private var noteMatchJob: Job? = null
    private val loadJobs = mutableListOf<Job>()

    init {
        // A recording too short to keep never produces a result; finish a pending save without it.
        viewModelScope.launch {
            voice.state.collect { voiceState ->
                if (voiceState is VoiceInput.State.Failed && _state.value.saveRequested) {
                    _state.update { it.copy(saveRequested = false) }
                    save()
                }
            }
        }
    }

    fun start(mode: CaptureMode, payload: SharedPayload, autoRecord: Boolean = false) {
        if (started) return
        started = true
        _state.update { it.copy(autoRecord = autoRecord) }
        viewModelScope.launch { _speechModelReady.value = whisper.isSupported && whisper.hasModel() }
        load(mode, payload)
    }

    /**
     * The recorder's mode buttons: write a note, or add files or the copied link instead,
     * without leaving the sheet. Ignored while a recording is running or being transcribed.
     */
    fun switchTo(mode: CaptureMode, payload: SharedPayload = SharedPayload()) {
        val voiceState = voice.state.value
        if (voiceState is VoiceInput.State.Listening || voiceState is VoiceInput.State.Transcribing) return
        if (_state.value.saving || _state.value.savedIds != null) return
        stopPreviewPlayback()
        dropCapturedAudio()
        voice.reset()
        loadJobs.forEach { it.cancel() }
        loadJobs.clear()
        _state.value = CaptureUiState()
        load(mode, payload)
    }

    private fun load(mode: CaptureMode, payload: SharedPayload) {
        val preview = if (mode == CaptureMode.SHARE) saveCapture.preview(payload, files::displayName) else null
        _state.update { it.copy(mode = mode, payload = payload, preview = preview) }
        if (preview == null) return
        // The reel toggle starts where the person left it last time.
        loadJobs += viewModelScope.launch {
            val remembered = settings.current().transcribeReels
            _state.update { it.copy(transcribeReel = remembered) }
        }

        loadJobs += viewModelScope.launch {
            val duplicate = saveCapture.findDuplicate(preview) ?: return@launch
            val folderName = duplicate.folderId?.let { folderRepo.get(it)?.name }
            _state.update { it.copy(duplicate = duplicate, duplicateFolder = folderName) }
        }
        val url = preview.url ?: return
        _state.update { it.copy(fetchingPreview = true) }
        loadJobs += viewModelScope.launch {
            val metadata = try {
                withTimeoutOrNull(PREVIEW_TIMEOUT_MS) { metadataFetcher.fetch(url, preview.type) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val useful = metadata?.takeIf { it.title != null || it.thumbnailUrl != null || it.author != null }
            _state.update { it.copy(metadata = useful, fetchingPreview = false) }
        }
    }

    fun setNote(text: String) {
        _state.update { it.copy(note = text, error = null) }
        matchFolderInNote(text)
    }

    fun setBody(text: String) {
        _state.update { it.copy(body = text, error = null) }
        matchFolderInNote(text)
    }

    private fun matchFolderInNote(text: String) {
        noteMatchJob?.cancel()
        noteMatchJob = viewModelScope.launch {
            delay(NOTE_MATCH_DEBOUNCE_MS)
            val match = FolderMatcher.mentionedIn(text, folders.value) { it.name }
            _state.update { it.copy(noteFolder = match) }
        }
    }

    /** Record & Save: tap to start, tap again to stop and transcribe on this phone. */
    fun toggleRecording() {
        when (voice.state.value) {
            is VoiceInput.State.Listening -> voice.stop(viewModelScope, ::onVoiceResult)
            is VoiceInput.State.Transcribing -> Unit
            else -> {
                stopPreviewPlayback()
                dropCapturedAudio()
                _state.update { it.copy(captured = null, voiceFolder = null, error = null) }
                voice.start(
                    scope = viewModelScope,
                    maxDurationMs = MAX_RECORDING_MS,
                    prefix = "capture",
                    transcribe = autoTranscribe.value,
                    onResult = ::onVoiceResult,
                )
            }
        }
    }

    /** The screen went to the background: the mic stops delivering audio, so finish the take. */
    fun onBackgrounded() {
        if (voice.state.value is VoiceInput.State.Listening) voice.stop(viewModelScope, ::onVoiceResult)
        stopPreviewPlayback()
    }

    private fun onVoiceResult(result: VoiceInput.Result) {
        val status = when {
            result.deferred -> TranscriptStatus.PENDING
            result.noModel -> TranscriptStatus.NO_MODEL
            result.error != null -> TranscriptStatus.FAILED
            result.text == null -> TranscriptStatus.EMPTY
            else -> TranscriptStatus.DONE
        }
        val captured = CapturedVoice(result.recording, result.text, result.language, result.model, status)
        val mentioned = result.text?.let { text -> FolderMatcher.mentionedIn(text, folders.value) { it.name } }
        if (result.noModel) _speechModelReady.value = false
        _state.update { it.copy(captured = captured, voiceFolder = mentioned) }
        if (_state.value.saveRequested) {
            _state.update { it.copy(saveRequested = false) }
            save()
        }
    }

    fun redoRecording() {
        stopPreviewPlayback()
        dropCapturedAudio()
        _state.update { it.copy(captured = null, voiceFolder = null) }
        voice.reset()
    }

    fun togglePreviewPlayback() {
        val file = _state.value.captured?.recording?.file ?: return
        player.toggle(PREVIEW_KEY, file.absolutePath)
    }

    fun seekPreview(fraction: Float) {
        val file = _state.value.captured?.recording?.file ?: return
        player.seekTo(PREVIEW_KEY, file.absolutePath, fraction)
    }

    fun setTranscribeReel(enabled: Boolean) {
        _state.update { it.copy(transcribeReel = enabled) }
        viewModelScope.launch { settings.setTranscribeReels(enabled) }
    }

    fun pickFolder(folder: FolderEntity?) {
        _state.update { it.copy(pickedFolder = folder, pickedAuto = folder == null) }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            val folder = folderRepo.findOrCreate(name, aiGenerated = false)
            _state.update { it.copy(pickedFolder = folder, pickedAuto = false) }
        }
    }

    fun save() {
        val current = _state.value
        if (current.saving || current.savedIds != null) return
        when (voice.state.value) {
            is VoiceInput.State.Listening -> {
                _state.update { it.copy(saveRequested = true) }
                voice.stop(viewModelScope, ::onVoiceResult)
                return
            }
            is VoiceInput.State.Transcribing -> {
                _state.update { it.copy(saveRequested = true) }
                return
            }
            else -> Unit
        }
        if (!current.hasContent) {
            _state.update { it.copy(error = if (current.mode == CaptureMode.NOTE) "Write something first." else "Nothing to save yet.") }
            return
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                stopPreviewPlayback()
                val s = _state.value
                val payload = if (s.mode == CaptureMode.NOTE) SharedPayload(text = s.body.trim().ifEmpty { null }) else s.payload
                val preview = if (s.mode == CaptureMode.SHARE && s.preview != null) {
                    s.preview
                } else {
                    saveCapture.preview(payload, files::displayName)
                }
                val folderId = when (val folder = s.folder) {
                    FolderChoice.Auto -> null
                    is FolderChoice.Picked -> folder.folder.id
                    is FolderChoice.FromVoice -> folder.folder.id
                    is FolderChoice.FromNote -> folder.folder.id
                }
                val note = if (s.mode == CaptureMode.NOTE) null else s.note
                val ids = saveCapture.save(
                    payload = payload,
                    preview = preview,
                    note = note,
                    folderId = folderId,
                    voice = s.captured,
                    metadata = s.metadata,
                    transcribeAudio = s.canTranscribeReel && s.transcribeReel,
                )
                _state.update { it.copy(saving = false, savedIds = ids) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = "Couldn't save: ${e.message ?: "something went wrong"}") }
            }
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    /** Cancel: throw away anything recorded here. */
    fun discard() {
        stopPreviewPlayback()
        val transcribing = voice.state.value as? VoiceInput.State.Transcribing
        voice.release()
        transcribing?.recording?.file?.delete()
        dropCapturedAudio()
        _state.update { it.copy(captured = null) }
    }

    private fun dropCapturedAudio() {
        if (_state.value.savedIds == null) _state.value.captured?.recording?.file?.delete()
    }

    private fun stopPreviewPlayback() {
        if (player.state.value.key == PREVIEW_KEY) player.stop()
    }

    override fun onCleared() {
        if (_state.value.savedIds == null) discard() else voice.release()
    }

    companion object {
        const val PREVIEW_KEY = "capture-preview"
        const val MAX_RECORDING_MS = 120_000L
        private const val PREVIEW_TIMEOUT_MS = 12_000L
        private const val NOTE_MATCH_DEBOUNCE_MS = 400L
    }
}
