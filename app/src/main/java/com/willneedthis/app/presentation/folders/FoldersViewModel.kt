package com.willneedthis.app.presentation.folders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.ItemPreviewRow
import com.willneedthis.app.core.database.entities.TagCount
import com.willneedthis.app.data.repository.FolderMatcher
import com.willneedthis.app.data.repository.FolderRepository
import com.willneedthis.app.data.repository.ItemRepository
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.presentation.components.folderTones
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/** One tile in the folder grid. */
data class FolderTile(
    val folder: FolderEntity,
    /** Smoke colour, from [folderTones]. */
    val tone: Int,
    val count: Int,
    /** Up to two images for the collage (local files first, then remote thumbnails). */
    val images: List<Any>,
    /** Most common item type, for the placeholder art when there are no images. */
    val dominantType: ItemType?,
    /** Holds the most recent save, so its icon is highlighted. */
    val latest: Boolean,
)

@HiltViewModel
class FoldersViewModel @Inject constructor(
    private val folderRepo: FolderRepository,
    repo: ItemRepository,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** null until the first load, so the grid shows placeholders instead of an empty state. */
    val tiles: StateFlow<List<FolderTile>?> =
        combine(folderRepo.observeWithCounts(), repo.observePreviews(), _query) { folders, previews, query ->
            val byFolder = previews.filter { it.folderId != null }.groupBy { it.folderId }
            val latestFolder = previews.firstOrNull { it.folderId != null }?.folderId
            // From every folder, before the filter, so a colour doesn't change while searching.
            val tones = folderTones(folders.map { it.folder })
            folders
                .filter { query.isBlank() || matches(it.folder.name, query) }
                .map { row ->
                    val rows = byFolder[row.folder.id].orEmpty()
                    FolderTile(
                        folder = row.folder,
                        tone = tones[row.folder.id] ?: 0,
                        count = row.itemCount,
                        images = rows.asSequence().mapNotNull { it.imageModel() }.take(2).toList(),
                        dominantType = rows.groupingBy { it.type }.eachCount().maxByOrNull { it.value }?.key,
                        latest = row.folder.id == latestFolder,
                    )
                }
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unsortedCount: StateFlow<Int> =
        repo.observeUnsortedCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val topics: StateFlow<List<TagCount>> =
        combine(repo.observeTopTags(limit = 12, minCount = 2), _query) { tags, query ->
            tags.filter { query.isBlank() || matches(it.tag, query) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())


    fun setQuery(text: String) {
        _query.value = text
    }

    fun create(name: String) {
        viewModelScope.launch {
            val existing = folderRepo.all().firstOrNull { FolderMatcher.key(it.name) == FolderMatcher.key(name) }
            if (existing != null) {
                _message.value = "“${existing.name}” already exists."
            } else {
                folderRepo.findOrCreate(name, aiGenerated = false)
            }
        }
    }

    fun rename(folder: FolderEntity, name: String) {
        viewModelScope.launch {
            if (!folderRepo.rename(folder.id, name)) _message.value = "A folder called “${name.trim()}” already exists."
        }
    }

    fun delete(folder: FolderEntity) {
        viewModelScope.launch { folderRepo.delete(folder.id) }
    }

    fun dismissMessage() {
        _message.value = null
    }

    private fun matches(text: String, query: String): Boolean =
        text.contains(query.trim(), ignoreCase = true) || FolderMatcher.loose(text).contains(FolderMatcher.loose(query))

    private fun ItemPreviewRow.imageModel(): Any? = when {
        thumbnailPath != null && File(thumbnailPath).exists() -> File(thumbnailPath)
        type == ItemType.IMAGE && mediaPath != null && File(mediaPath).exists() -> File(mediaPath)
        thumbnailUrl != null -> thumbnailUrl
        else -> null
    }
}
