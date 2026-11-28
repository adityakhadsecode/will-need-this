package com.willneedthis.app.presentation.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import com.willneedthis.app.core.audio.VoicePlayer
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import com.willneedthis.app.core.settings.SettingsRepository
import com.willneedthis.app.core.settings.VaultLayout
import com.willneedthis.app.data.repository.FolderRepository
import com.willneedthis.app.data.repository.ItemRepository
import com.willneedthis.app.domain.model.HashtagChip
import com.willneedthis.app.domain.model.cleanHashtag
import com.willneedthis.app.presentation.common.VoiceInput
import com.willneedthis.app.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SyncBadge { LOCAL_ONLY, NOT_SYNCED, SYNCING, SYNCED, FAILED }

@HiltViewModel
class VaultViewModel @Inject constructor(
    private val repo: ItemRepository,
    private val folderRepo: FolderRepository,
    private val settings: SettingsRepository,
    private val player: VoicePlayer,
    scheduler: WorkScheduler,
    val voice: VoiceInput,
) : ViewModel() {

    /** The hashtag picked on the row, or null for everything. */
    private val _tag = MutableStateFlow<String?>(null)
    val selectedTag: StateFlow<String?> = _tag.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _newestFirst = MutableStateFlow(true)
    val newestFirst: StateFlow<Boolean> = _newestFirst.asStateFlow()

    /** null until the first query returns, so the screen can show skeletons instead of "empty". */
    val items: StateFlow<List<ItemWithRelations>?> =
        combine(_tag, _query.debounce(180)) { tag, q -> tag to q.trim() }
            .flatMapLatest { (tag, q) -> repo.observeVault(tag, q) }
            .combine(_newestFirst) { list, newest -> if (newest) list else list.reversed() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The hashtag row under the search box: the person's own hashtags, then popular ones. */
    val hashtags: StateFlow<List<HashtagChip>> =
        combine(settings.settings, repo.observeTopTags(limit = POPULAR_TAGS, minCount = 1)) { s, top ->
            HashtagChip.row(s.pinnedTags, s.hiddenTags, top.map { it.tag to it.count })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val total: StateFlow<Int> = repo.observeCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val folders: StateFlow<List<FolderEntity>> =
        folderRepo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val layout: StateFlow<VaultLayout> = settings.settings.map { it.vaultLayout }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VaultLayout.LIST)

    val sync: StateFlow<SyncBadge> = combine(settings.settings, scheduler.observeManualBackup()) { s, work ->
        when {
            s.driveEmail == null -> SyncBadge.LOCAL_ONLY
            work?.state == WorkInfo.State.RUNNING -> SyncBadge.SYNCING
            s.lastBackupError != null -> SyncBadge.FAILED
            s.lastBackupAt != null -> SyncBadge.SYNCED
            else -> SyncBadge.NOT_SYNCED
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncBadge.LOCAL_ONLY)

    val playerState: StateFlow<VoicePlayer.State> = player.state

    /** Tapping the picked hashtag again shows everything. */
    fun selectTag(tag: String?) {
        _tag.value = if (tag == null || _tag.value == tag) null else tag
    }

    /** Adds a hashtag to the end of the row (typed with or without "#"). */
    fun addHashtag(raw: String) {
        val tag = cleanHashtag(raw)
        if (tag.isEmpty()) return
        viewModelScope.launch { settings.pinTag(tag) }
    }

    /** Takes a hashtag off the row; its saves keep the tag. */
    fun removeHashtag(tag: String) {
        if (_tag.value == tag) _tag.value = null
        viewModelScope.launch { settings.removeTag(tag) }
    }

    fun setQuery(text: String) {
        _query.value = text
    }

    fun toggleSort() {
        _newestFirst.value = !_newestFirst.value
    }

    fun toggleLayout() {
        viewModelScope.launch {
            settings.setVaultLayout(if (layout.value == VaultLayout.LIST) VaultLayout.GRID else VaultLayout.LIST)
        }
    }

    fun toggleVoiceNote(note: VoiceNoteEntity) {
        if (note.hasAudio) player.toggle(note.id, note.audioPath)
    }

    /** Mic in the search field: tap to start, tap again to stop and search what was said. */
    fun onMic() {
        when (voice.state.value) {
            is VoiceInput.State.Listening -> voice.stop(viewModelScope, ::onVoiceResult)
            is VoiceInput.State.Transcribing -> Unit
            else -> {
                player.stop()
                voice.start(viewModelScope, maxDurationMs = 30_000, prefix = "search", onResult = ::onVoiceResult)
            }
        }
    }

    private fun onVoiceResult(result: VoiceInput.Result) {
        result.recording.file.delete()
        result.text?.let { _query.value = it.trim().trimEnd('.', '?', '!') }
        voice.reset()
    }

    val voiceMessage: StateFlow<String?> = voice.state.map { state ->
        when (state) {
            is VoiceInput.State.Failed -> state.message
            is VoiceInput.State.Done -> when {
                state.result.noModel -> "Download a speech model in Settings to search by voice."
                state.result.error != null -> state.result.error
                state.result.text == null -> "Didn't catch that. Try again a little closer to the mic."
                else -> null
            }
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun dismissVoiceMessage() = voice.reset()

    fun moveToFolder(itemId: String, folder: FolderEntity?) {
        viewModelScope.launch { repo.moveToFolder(itemId, folder?.id, locked = folder != null) }
    }

    fun createFolderAndMove(itemId: String, name: String) {
        viewModelScope.launch {
            val folder = folderRepo.findOrCreate(name, aiGenerated = false)
            repo.moveToFolder(itemId, folder.id, locked = true)
        }
    }

    fun delete(itemId: String) {
        viewModelScope.launch {
            if (player.state.value.key != null) player.stop()
            repo.delete(itemId)
        }
    }

    override fun onCleared() {
        voice.release()
    }

    private companion object {
        const val POPULAR_TAGS = 20
    }
}
