package com.willneedthis.app.presentation.collection

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.willneedthis.app.core.ai.AiGateway
import com.willneedthis.app.core.audio.VoicePlayer
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import com.willneedthis.app.data.repository.FolderRepository
import com.willneedthis.app.data.repository.ItemRepository
import com.willneedthis.app.presentation.components.folderTones
import com.willneedthis.app.presentation.navigation.CollectionRoute
import com.willneedthis.app.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CollectionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: ItemRepository,
    private val folderRepo: FolderRepository,
    private val player: VoicePlayer,
    private val scheduler: WorkScheduler,
    ai: AiGateway,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<CollectionRoute>()
    val kind: String = route.kind
    val key: String = route.key

    /** The folder being shown; null for Unsorted and topics, or once the folder is deleted. */
    val folder: StateFlow<FolderEntity?> =
        (if (kind == CollectionRoute.FOLDER) folderRepo.observe(key) else flowOf(null))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Set once the shown folder has been loaded at least once, so a later null means "deleted". */
    private val _folderSeen = MutableStateFlow(false)
    val folderSeen: StateFlow<Boolean> = _folderSeen.asStateFlow()

    val items: StateFlow<List<ItemWithRelations>?> = when (kind) {
        CollectionRoute.FOLDER -> repo.observeInFolder(key)
        CollectionRoute.TAG -> repo.observeWithTag(key)
        else -> repo.observeUnsorted()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val folders: StateFlow<List<FolderEntity>> =
        folderRepo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The shown folder's smoke colour, matching its tile; null until both have loaded. */
    val folderTone: StateFlow<Int?> =
        combine(folder, folders) { shown, all -> shown?.let { folderTones(all)[it.id] } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val aiReady: StateFlow<Boolean> =
        ai.chatTargetFlow.map { it != null }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** The AI filing pass started from Unsorted is still running. */
    val filing: StateFlow<Boolean> =
        scheduler.observeSweepRunning().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val playerState: StateFlow<VoicePlayer.State> = player.state

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        if (kind == CollectionRoute.FOLDER) {
            viewModelScope.launch {
                folder.collect { if (it != null) _folderSeen.value = true }
            }
        }
    }

    fun toggleVoiceNote(note: VoiceNoteEntity) = player.toggle(note.id, note.audioPath)

    fun moveToFolder(itemId: String, folder: FolderEntity?) {
        viewModelScope.launch { repo.moveToFolder(itemId, folder?.id, locked = folder != null) }
    }

    fun createFolderAndMove(itemId: String, name: String) {
        viewModelScope.launch {
            val created = folderRepo.findOrCreate(name, aiGenerated = false)
            repo.moveToFolder(itemId, created.id, locked = true)
        }
    }

    fun delete(itemId: String) {
        viewModelScope.launch {
            if (player.state.value.key != null) player.stop()
            repo.delete(itemId)
        }
    }

    fun renameFolder(name: String) {
        val current = folder.value ?: return
        viewModelScope.launch {
            if (!folderRepo.rename(current.id, name)) _message.value = "A folder called “${name.trim()}” already exists."
        }
    }

    fun deleteFolder() {
        val current = folder.value ?: return
        viewModelScope.launch { folderRepo.delete(current.id) }
    }

    /** Unsorted: hand everything here back to the AI for another filing pass. */
    fun fileWithAi() {
        viewModelScope.launch {
            val queued = repo.markUnsortedForFiling()
            if (queued > 0) scheduler.sweep(replace = true)
        }
    }

    fun dismissMessage() {
        _message.value = null
    }

    override fun onCleared() {
        val key = player.state.value.key
        if (key != null && items.value.orEmpty().any { full -> full.voiceNotes.any { it.id == key } }) player.stop()
    }
}
