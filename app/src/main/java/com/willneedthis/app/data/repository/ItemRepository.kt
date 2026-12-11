package com.willneedthis.app.data.repository

import androidx.room.withTransaction
import com.willneedthis.app.core.database.AppDatabase
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.ItemPreviewRow
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.database.entities.SavedItemEntity
import com.willneedthis.app.core.database.entities.TagCount
import com.willneedthis.app.core.database.entities.TagEntity
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import com.willneedthis.app.core.files.FileStore
import com.willneedthis.app.core.search.FtsQuery
import com.willneedthis.app.core.vector.VectorStore
import com.willneedthis.app.domain.model.AiStatus
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.domain.model.cleanHashtag
import com.willneedthis.app.domain.model.typedHashtags
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ItemRepository @Inject constructor(
    private val db: AppDatabase,
    private val vectors: VectorStore,
    private val files: FileStore,
) {
    private val items = db.items()
    private val voiceNotes = db.voiceNotes()
    private val tags = db.tags()

    // ---- Observation -------------------------------------------------------------------

    /** The Vault list: an optional hashtag plus the search box (every word must match, as a prefix). */
    fun observeVault(tag: String?, query: String): Flow<List<ItemWithRelations>> {
        val match = query.takeIf { it.isNotBlank() }?.let { FtsQuery.build(it, matchAll = true) }?.takeIf { it.isNotBlank() }
        val source = when {
            match == null && tag == null -> items.observeAll()
            match == null -> items.observeWithTag(tag!!)
            tag == null -> items.observeSearch(match)
            else -> items.observeSearchWithTag(match, tag)
        }
        return source.catch { emit(emptyList()) }
    }

    fun observeItem(id: String): Flow<ItemWithRelations?> = items.observeWithRelations(id)

    fun observeInFolder(folderId: String): Flow<List<ItemWithRelations>> = items.observeInFolder(folderId)

    fun observeUnsorted(): Flow<List<ItemWithRelations>> = items.observeUnsorted()

    fun observeWithTag(tag: String): Flow<List<ItemWithRelations>> = items.observeWithTag(tag)

    fun observeCount(): Flow<Int> = items.observeCount()

    fun observeUnsortedCount(): Flow<Int> = items.observeUnsortedCount()

    fun observePreviews(): Flow<List<ItemPreviewRow>> = items.observePreviews()

    fun observeTopTags(limit: Int = 12, minCount: Int = 2): Flow<List<TagCount>> = tags.observeTopTags(limit, minCount)

    // ---- Reads -------------------------------------------------------------------------

    suspend fun get(id: String): SavedItemEntity? = items.get(id)

    suspend fun getWithRelations(id: String): ItemWithRelations? = items.getWithRelations(id)

    /** Rows for [ids], returned in the same order as [ids]. */
    suspend fun getManyOrdered(ids: List<String>): List<ItemWithRelations> {
        if (ids.isEmpty()) return emptyList()
        val byId = ids.chunked(500).flatMap { items.getManyWithRelations(it) }.associateBy { it.item.id }
        return ids.mapNotNull { byId[it] }
    }

    suspend fun findDuplicate(normalizedUrl: String, excludeId: String = ""): SavedItemEntity? =
        items.findDuplicate(normalizedUrl, excludeId)?.let { items.get(it) }

    suspend fun allIds(): List<String> = items.allIds()

    suspend fun idsNeedingAi(): List<String> = items.idsNeedingAi()

    suspend fun unsortedIds(): List<String> = items.unsortedIds()

    /** Queues unsorted items for another AI filing pass (the sweep picks them up). */
    suspend fun markUnsortedForFiling(): Int {
        val ids = items.unsortedIds()
        ids.forEach { id -> update(id) { it.copy(aiStatus = AiStatus.PENDING, aiError = null) } }
        return ids.size
    }

    suspend fun itemsAwaitingTranscript(): List<String> = voiceNotes.itemsAwaitingTranscript()

    suspend fun idsAwaitingMediaTranscript(): List<String> = items.idsAwaitingMediaTranscript()

    suspend fun voiceNotesFor(itemId: String): List<VoiceNoteEntity> = voiceNotes.forItem(itemId)

    // ---- Writes ------------------------------------------------------------------------

    suspend fun insert(item: SavedItemEntity, voiceNote: VoiceNoteEntity? = null) {
        db.withTransaction {
            items.insert(item)
            voiceNote?.let { voiceNotes.insert(it) }
            addTypedTags(item.id, if (item.type == ItemType.NOTE) item.sharedText else null, item.userNote)
        }
        refreshSearchText(item.id)
    }

    /** "#health" typed in a note becomes a tag right away, without waiting for the AI. */
    private suspend fun addTypedTags(itemId: String, vararg texts: String?) {
        val found = texts.flatMap { typedHashtags(it) }.distinct()
        if (found.isNotEmpty()) tags.insertAll(found.map { TagEntity(itemId, it) })
    }

    /** Applies [change] to the latest row (read-modify-write in one transaction). */
    suspend fun update(id: String, change: (SavedItemEntity) -> SavedItemEntity): SavedItemEntity? =
        db.withTransaction {
            val current = items.get(id) ?: return@withTransaction null
            val next = change(current).copy(updatedAt = System.currentTimeMillis())
            if (next != current) items.update(next)
            next
        }

    suspend fun setStep(id: String, step: String?) = items.setStep(id, step)

    suspend fun clearStaleSteps() = items.clearStaleSteps()

    suspend fun addVoiceNote(note: VoiceNoteEntity) {
        voiceNotes.insert(note)
        // A new note may carry new instructions; let the organizer look again.
        update(note.itemId) { it.copy(aiStatus = AiStatus.PENDING, aiError = null) }
    }

    suspend fun updateVoiceNote(note: VoiceNoteEntity) = voiceNotes.update(note)

    /** Deletes a transcribed note's recording and keeps its text (Settings: keep voice recordings off). */
    suspend fun dropRecording(note: VoiceNoteEntity) {
        if (!note.hasAudio) return
        files.deleteQuietly(note.audioPath)
        voiceNotes.update(note.copy(audioPath = ""))
    }

    /** Applies "don't keep recordings" to every voice note that's already transcribed. Returns how many. */
    suspend fun dropTranscribedRecordings(): Int {
        val notes = voiceNotes.transcribedWithAudio().filter { !it.transcript.isNullOrBlank() }
        notes.forEach { dropRecording(it) }
        return notes.size
    }

    suspend fun setTags(itemId: String, names: List<String>) {
        db.withTransaction {
            tags.clear(itemId)
            tags.insertAll(names.map { TagEntity(itemId, it) })
        }
    }

    suspend fun addTag(itemId: String, tag: String) {
        val clean = cleanHashtag(tag)
        if (clean.isEmpty()) return
        tags.insertAll(listOf(TagEntity(itemId, clean)))
        refreshSearchText(itemId)
    }

    suspend fun removeTag(itemId: String, tag: String) {
        tags.remove(itemId, tag)
        refreshSearchText(itemId)
    }

    /** A folder the person picks is locked: the AI never moves the item afterwards. */
    suspend fun moveToFolder(itemId: String, folderId: String?, locked: Boolean = true) {
        items.setFolder(itemId, folderId, locked, System.currentTimeMillis())
        refreshSearchText(itemId)
    }

    suspend fun setNote(itemId: String, note: String?) {
        update(itemId) { it.copy(userNote = note?.trim()?.ifEmpty { null }, aiStatus = AiStatus.PENDING, aiError = null) }
        addTypedTags(itemId, note)
        refreshSearchText(itemId)
    }

    /** The user's own title. Blank clears it, so the title falls back to the content again. */
    suspend fun setTitle(itemId: String, title: String?) {
        val clean = title?.trim()?.ifEmpty { null }
        update(itemId) { it.copy(title = clean, titleLocked = clean != null) }
        refreshSearchText(itemId)
    }

    /** Edits a written note's text; the AI files it again since the content changed. */
    suspend fun setText(itemId: String, text: String) {
        update(itemId) { it.copy(sharedText = text.trim().ifEmpty { null }, aiStatus = AiStatus.PENDING, aiError = null) }
        addTypedTags(itemId, text)
        refreshSearchText(itemId)
    }

    suspend fun setFavorite(itemId: String, favorite: Boolean) {
        update(itemId) { it.copy(isFavorite = favorite) }
    }

    suspend fun setArchived(itemId: String, archived: Boolean) {
        update(itemId) { it.copy(isArchived = archived) }
    }

    suspend fun setReminder(itemId: String, at: Long?) {
        update(itemId) { it.copy(reminderAt = at) }
    }

    /** Deletes the item, its voice notes, files and vector. */
    suspend fun delete(itemId: String) {
        val full = items.getWithRelations(itemId) ?: return
        items.delete(itemId)
        vectors.forget(itemId)
        files.deleteQuietly(full.item.mediaPath)
        files.deleteQuietly(full.item.thumbnailPath)
        full.voiceNotes.forEach { files.deleteQuietly(it.audioPath) }
        files.clearMediaScratch(itemId)
    }

    /** Rebuilds the denormalised text that keyword search covers. Returns it. */
    suspend fun refreshSearchText(itemId: String): String? {
        val full = items.getWithRelations(itemId) ?: return null
        val text = SearchText.forIndex(full)
        if (text != full.item.searchText) {
            db.withTransaction {
                items.get(itemId)?.let { items.update(it.copy(searchText = text)) }
            }
        }
        return text
    }

    suspend fun folderOf(item: SavedItemEntity): FolderEntity? = item.folderId?.let { db.folders().get(it) }
}

/** What gets indexed (keyword) and embedded (semantic) for an item. */
object SearchText {

    fun forIndex(full: ItemWithRelations): String {
        val item = full.item
        return listOfNotNull(
            item.title,
            item.author,
            item.siteName,
            item.description,
            item.fileName,
            host(item.url),
            item.userNote,
            item.aiIntent,
            item.aiSummary,
            item.aiAction,
            full.folder?.name,
            full.tagNames.joinToString(" ").ifEmpty { null },
            full.voiceNotes.mapNotNull { it.transcript }.joinToString(" ").ifEmpty { null },
            item.mediaTranscript,
            item.ocrText,
            item.sharedText?.takeIf { it != item.url },
            item.type.label,
        )
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n")
            .take(MAX_INDEX_CHARS)
    }

    /** Most meaningful fields first; embedding models weight the beginning of the text. */
    fun forEmbedding(full: ItemWithRelations): String {
        val item = full.item
        val parts = listOfNotNull(
            "${item.type.label}: ${item.title ?: item.fileName ?: ""}".trim().trimEnd(':'),
            item.author?.let { "By $it" },
            full.folder?.name?.let { "Folder: $it" },
            item.userNote?.let { "Note: $it" },
            full.voiceNotes.mapNotNull { it.transcript }.joinToString(" ").ifEmpty { null }?.let { "Voice note: $it" },
            item.aiIntent?.let { "Intent: $it" },
            item.aiSummary,
            full.tagNames.takeIf { it.isNotEmpty() }?.joinToString(", ")?.let { "Tags: $it" },
            item.description?.take(800),
            item.mediaTranscript?.take(1_500)?.let { "Said in the video: $it" },
            item.ocrText?.take(1_200)?.let { "Text in image: $it" },
            item.sharedText?.takeIf { it != item.url }?.take(800),
        )
        return parts.filter { it.isNotBlank() }.joinToString("\n").take(MAX_EMBED_CHARS)
    }

    private fun host(url: String?): String? = url?.let { runCatching { URI(it).host?.removePrefix("www.") }.getOrNull() }

    private const val MAX_INDEX_CHARS = 20_000
    private const val MAX_EMBED_CHARS = 4_000
}
