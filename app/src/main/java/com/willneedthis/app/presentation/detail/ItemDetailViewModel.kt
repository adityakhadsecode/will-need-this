package com.willneedthis.app.presentation.detail

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.willneedthis.app.core.ai.AiGateway
import com.willneedthis.app.core.audio.VoicePlayer
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import com.willneedthis.app.core.files.FileStore
import com.willneedthis.app.data.repository.FolderRepository
import com.willneedthis.app.data.repository.ItemRepository
import com.willneedthis.app.di.ApplicationScope
import com.willneedthis.app.domain.model.AiStatus
import com.willneedthis.app.domain.model.MediaTranscriptStatus
import com.willneedthis.app.domain.model.TranscriptStatus
import com.willneedthis.app.domain.usecase.CapturedVoice
import com.willneedthis.app.domain.usecase.ItemPipeline
import com.willneedthis.app.domain.usecase.SaveCaptureUseCase
import com.willneedthis.app.presentation.common.VoiceInput
import com.willneedthis.app.presentation.navigation.ItemRoute
import com.willneedthis.app.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ItemDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: ItemRepository,
    private val folderRepo: FolderRepository,
    private val pipeline: ItemPipeline,
    private val scheduler: WorkScheduler,
    private val saveCapture: SaveCaptureUseCase,
    private val player: VoicePlayer,
    private val files: FileStore,
    @ApplicationScope private val appScope: CoroutineScope,
    ai: AiGateway,
    val voice: VoiceInput,
) : ViewModel() {

    val itemId: String = savedStateHandle.toRoute<ItemRoute>().id

    sealed interface Load {
        data object Loading : Load
        data object Missing : Load
        data class Ready(val full: ItemWithRelations) : Load
    }

    /** One flow, so "loaded but gone" can never be observed half-updated. */
    val state: StateFlow<Load> = repo.observeItem(itemId)
        .map { full -> if (full == null) Load.Missing else Load.Ready(full) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Load.Loading)

    private val item: ItemWithRelations? get() = (state.value as? Load.Ready)?.full

    val folders: StateFlow<List<FolderEntity>> =
        folderRepo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val chatTarget: StateFlow<AiGateway.ChatTarget?> =
        ai.chatTargetFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val playerState: StateFlow<VoicePlayer.State> = player.state

    val voiceMessage: StateFlow<String?> = voice.state.map { state ->
        when (state) {
            is VoiceInput.State.Failed -> state.message
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _transcribing = MutableStateFlow(false)
    val transcribing: StateFlow<Boolean> = _transcribing.asStateFlow()

    fun togglePlay(note: VoiceNoteEntity) {
        if (note.hasAudio) player.toggle(note.id, note.audioPath)
    }

    fun seek(note: VoiceNoteEntity, fraction: Float) {
        if (note.hasAudio) player.seekTo(note.id, note.audioPath, fraction)
    }

    /**
     * Transcribes what's said in the reel, in the background: the video is fetched from
     * Instagram (or [transcribeReelFrom] a file the person picks when that fails).
     */
    fun transcribeReel() {
        appScope.launch {
            repo.update(itemId) { it.copy(mediaTranscriptStatus = MediaTranscriptStatus.PENDING) }
            scheduler.process(itemId, rerun = true)
        }
    }

    /** Uses a video file the person picked (e.g. a downloaded copy of a private reel). */
    fun transcribeReelFrom(uri: Uri) {
        appScope.launch {
            try {
                files.copyUriTo(uri, files.mediaSourceFile(itemId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Couldn't read that file"
                return@launch
            }
            repo.update(itemId) { it.copy(mediaTranscriptStatus = MediaTranscriptStatus.PENDING) }
            scheduler.process(itemId, rerun = true)
        }
    }

    /** Keeps what was said in the reel as a note of its own, filed with the reel. */
    fun saveReelTranscriptAsNote() {
        val full = item ?: return
        val transcript = full.item.mediaTranscript?.takeIf { it.isNotBlank() } ?: return
        appScope.launch {
            val source = full.item.title?.takeIf { it.isNotBlank() } ?: full.item.author?.let { "Reel by $it" } ?: "an Instagram reel"
            val text = buildString {
                append(transcript.trim())
                full.item.url?.let { append("\n\nFrom: ").append(it) }
            }
            saveCapture.saveNote(title = "Said in $source".take(120), text = text, folderId = full.item.folderId)
            _message.value = "Saved as a note"
        }
    }

    /** One-off feedback for the screen. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun dismissMessage() {
        _message.value = null
    }

    fun moveToFolder(folder: FolderEntity?) {
        viewModelScope.launch { repo.moveToFolder(itemId, folder?.id, locked = folder != null) }
    }

    fun createFolderAndMove(name: String) {
        viewModelScope.launch {
            val folder = folderRepo.findOrCreate(name, aiGenerated = false)
            repo.moveToFolder(itemId, folder.id, locked = true)
        }
    }

    /** A changed note may change where it belongs, so the item is organized again. */
    fun setNote(text: String) {
        appScope.launch {
            repo.setNote(itemId, text)
            scheduler.process(itemId, rerun = true)
        }
    }

    fun rename(title: String) {
        viewModelScope.launch { repo.setTitle(itemId, title) }
    }

    /** Changed note text may change where it belongs, so the item is organized again. */
    fun setText(text: String) {
        appScope.launch {
            repo.setText(itemId, text)
            scheduler.process(itemId, rerun = true)
        }
    }

    fun addTag(tag: String) {
        viewModelScope.launch { repo.addTag(itemId, tag) }
    }

    fun removeTag(tag: String) {
        viewModelScope.launch { repo.removeTag(itemId, tag) }
    }

    fun setReminder(at: Long?) {
        appScope.launch {
            repo.setReminder(itemId, at)
            if (at != null) scheduler.scheduleReminder(itemId, at) else scheduler.cancelReminder(itemId)
        }
    }

    /** Hands the item back to the AI (a folder the person chose stays put). */
    fun reorganize() {
        appScope.launch {
            repo.update(itemId) { it.copy(aiStatus = AiStatus.PENDING, aiError = null) }
            scheduler.process(itemId, rerun = true)
        }
    }

    fun transcribeNow() {
        if (_transcribing.value) return
        _transcribing.value = true
        appScope.launch {
            try {
                pipeline.transcribeNow(itemId)
            } finally {
                _transcribing.value = false
            }
        }
    }

    /** Record another voice note for this item: tap to start, tap again to stop. */
    fun toggleRecording() {
        when (voice.state.value) {
            is VoiceInput.State.Listening -> voice.stop(viewModelScope, ::onVoiceResult)
            is VoiceInput.State.Transcribing -> Unit
            else -> {
                player.stop()
                voice.start(viewModelScope, maxDurationMs = MAX_RECORDING_MS, prefix = "note", onResult = ::onVoiceResult)
            }
        }
    }

    fun cancelRecording() = voice.cancel(viewModelScope)

    fun dismissVoiceMessage() = voice.reset()

    private fun onVoiceResult(result: VoiceInput.Result) {
        val status = when {
            result.deferred -> TranscriptStatus.PENDING
            result.noModel -> TranscriptStatus.NO_MODEL
            result.error != null -> TranscriptStatus.FAILED
            result.text == null -> TranscriptStatus.EMPTY
            else -> TranscriptStatus.DONE
        }
        val captured = CapturedVoice(result.recording, result.text, result.language, result.model, status)
        voice.reset()
        appScope.launch { saveCapture.addVoiceNote(itemId, captured) }
    }

    fun delete(onDone: () -> Unit) {
        val playing = player.state.value.key
        if (playing != null && item?.voiceNotes?.any { it.id == playing } == true) player.stop()
        appScope.launch {
            scheduler.cancelReminder(itemId)
            repo.delete(itemId)
        }
        onDone()
    }

    override fun onCleared() {
        voice.release()
        val playing = player.state.value.key
        if (playing != null && item?.voiceNotes?.any { it.id == playing } == true) player.stop()
    }

    private companion object {
        const val MAX_RECORDING_MS = 120_000L
    }
}
