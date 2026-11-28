package com.willneedthis.app.presentation.ask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.willneedthis.app.core.ai.AiGateway
import com.willneedthis.app.core.ai.AskTurn
import com.willneedthis.app.core.audio.VoicePlayer
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import com.willneedthis.app.data.repository.FolderRepository
import com.willneedthis.app.data.repository.ItemRepository
import com.willneedthis.app.domain.usecase.AskBrainUseCase
import com.willneedthis.app.presentation.common.VoiceInput
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AskViewModel @Inject constructor(
    private val askBrain: AskBrainUseCase,
    private val player: VoicePlayer,
    repo: ItemRepository,
    folderRepo: FolderRepository,
    ai: AiGateway,
    val voice: VoiceInput,
) : ViewModel() {

    data class Turn(
        val id: Long,
        val question: String,
        val answer: AskBrainUseCase.Answer? = null,
        /** Set when the search itself crashed (not an AI error, which comes back as an answer). */
        val failure: String? = null,
    ) {
        val pending: Boolean get() = answer == null && failure == null
    }

    private val _turns = MutableStateFlow<List<Turn>>(emptyList())
    val turns: StateFlow<List<Turn>> = _turns.asStateFlow()

    private val _input = MutableStateFlow("")
    val input: StateFlow<String> = _input.asStateFlow()

    val chatTarget: StateFlow<AiGateway.ChatTarget?> =
        ai.chatTargetFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val semanticReady: StateFlow<Boolean> =
        ai.embeddingTargetFlow.map { it != null }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val itemCount: StateFlow<Int> = repo.observeCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Starter questions built from what's actually in the vault. */
    val suggestions: StateFlow<List<String>> =
        combine(repo.observeTopTags(limit = 4, minCount = 2), folderRepo.observeWithCounts()) { tags, folders ->
            buildList {
                add("What did I save this week?")
                folders.filter { it.itemCount > 0 }.maxByOrNull { it.itemCount }?.let { add("What's in ${it.folder.name}?") }
                tags.take(2).forEach { add("Saves about ${it.tag}") }
                add("Which saves have a reminder?")
            }.distinct().take(4)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), listOf("What did I save this week?"))

    val playerState: StateFlow<VoicePlayer.State> = player.state

    val voiceMessage: StateFlow<String?> = voice.state.map { state ->
        when (state) {
            is VoiceInput.State.Failed -> state.message
            is VoiceInput.State.Done -> when {
                state.result.noModel -> "Download a speech model in Settings to ask by voice."
                state.result.error != null -> state.result.error
                state.result.text == null -> "Didn't catch that. Try again a little closer to the mic."
                else -> null
            }
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var nextId = 1L
    private var askJob: Job? = null

    fun setInput(text: String) {
        _input.value = text
    }

    fun send(text: String = _input.value) {
        val question = text.trim()
        if (question.isEmpty() || _turns.value.lastOrNull()?.pending == true) return
        _input.value = ""
        val turn = Turn(id = nextId++, question = question)
        _turns.update { it + turn }
        run(turn)
    }

    fun retry(turnId: Long) {
        val turn = _turns.value.firstOrNull { it.id == turnId } ?: return
        if (turn.pending) return
        val reset = turn.copy(answer = null, failure = null)
        _turns.update { list -> list.map { if (it.id == turnId) reset else it } }
        run(reset)
    }

    private fun run(turn: Turn) {
        val history = _turns.value
            .takeWhile { it.id != turn.id }
            .mapNotNull { previous ->
                previous.answer?.takeIf { it.usedAi }?.let { AskTurn(previous.question, it.text) }
            }
            .takeLast(HISTORY_TURNS)
        askJob = viewModelScope.launch {
            val updated = try {
                turn.copy(answer = askBrain.ask(turn.question, history))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                turn.copy(failure = e.message ?: "Search failed")
            }
            _turns.update { list -> list.map { if (it.id == turn.id) updated else it } }
        }
    }

    fun newConversation() {
        askJob?.cancel()
        player.stop()
        _turns.value = emptyList()
        _input.value = ""
    }

    /** Mic in the input: tap to start, tap again to stop; the transcript is asked right away. */
    fun onMic() {
        when (voice.state.value) {
            is VoiceInput.State.Listening -> voice.stop(viewModelScope, ::onVoiceResult)
            is VoiceInput.State.Transcribing -> Unit
            else -> {
                player.stop()
                voice.start(viewModelScope, maxDurationMs = 45_000, prefix = "ask", onResult = ::onVoiceResult)
            }
        }
    }

    private fun onVoiceResult(result: VoiceInput.Result) {
        result.recording.file.delete()
        val text = result.text?.trim()
        if (!text.isNullOrEmpty()) {
            voice.reset()
            send(text)
        }
    }

    fun dismissVoiceMessage() = voice.reset()

    fun toggleVoiceNote(note: VoiceNoteEntity) = player.toggle(note.id, note.audioPath)

    override fun onCleared() {
        voice.release()
    }

    private companion object {
        const val HISTORY_TURNS = 3
    }
}
