package com.willneedthis.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.willneedthis.app.core.database.entities.EmbeddingEntity
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.FolderWithCount
import com.willneedthis.app.core.database.entities.FtsCandidate
import com.willneedthis.app.core.database.entities.ItemPreviewRow
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.database.entities.SavedItemEntity
import com.willneedthis.app.core.database.entities.TagCount
import com.willneedthis.app.core.database.entities.TagEntity
import com.willneedthis.app.core.database.entities.VectorRow
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {
    @Insert
    suspend fun insert(item: SavedItemEntity)

    @Update
    suspend fun update(item: SavedItemEntity)

    @Query("SELECT * FROM saved_items WHERE id = :id")
    suspend fun get(id: String): SavedItemEntity?

    @Transaction
    @Query("SELECT * FROM saved_items WHERE id = :id")
    suspend fun getWithRelations(id: String): ItemWithRelations?

    @Transaction
    @Query("SELECT * FROM saved_items WHERE id = :id")
    fun observeWithRelations(id: String): Flow<ItemWithRelations?>

    @Transaction
    @Query("SELECT * FROM saved_items WHERE id IN (:ids)")
    suspend fun getManyWithRelations(ids: List<String>): List<ItemWithRelations>

    @Transaction
    @Query(
        "SELECT * FROM saved_items WHERE is_archived = 0 AND type IN (:types) " +
            "ORDER BY created_at DESC",
    )
    fun observeByTypes(types: List<String>): Flow<List<ItemWithRelations>>

    @Transaction
    @Query(
        "SELECT saved_items.* FROM saved_items " +
            "JOIN saved_items_fts ON saved_items.rowid = saved_items_fts.rowid " +
            "WHERE saved_items_fts MATCH :match AND saved_items.is_archived = 0 " +
            "AND saved_items.type IN (:types) ORDER BY saved_items.created_at DESC",
    )
    fun observeSearch(match: String, types: List<String>): Flow<List<ItemWithRelations>>

    @Transaction
    @Query("SELECT * FROM saved_items WHERE folder_id = :folderId AND is_archived = 0 ORDER BY created_at DESC")
    fun observeInFolder(folderId: String): Flow<List<ItemWithRelations>>

    @Transaction
    @Query("SELECT * FROM saved_items WHERE folder_id IS NULL AND is_archived = 0 ORDER BY created_at DESC")
    fun observeUnsorted(): Flow<List<ItemWithRelations>>

    @Transaction
    @Query(
        "SELECT saved_items.* FROM saved_items JOIN item_tags ON item_tags.item_id = saved_items.id " +
            "WHERE item_tags.tag = :tag AND saved_items.is_archived = 0 ORDER BY saved_items.created_at DESC",
    )
    fun observeWithTag(tag: String): Flow<List<ItemWithRelations>>

    @Query("SELECT COUNT(*) FROM saved_items WHERE is_archived = 0")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM saved_items WHERE folder_id IS NULL AND is_archived = 0")
    fun observeUnsortedCount(): Flow<Int>

    @Query(
        "SELECT id, folder_id, type, thumbnail_path, thumbnail_url, media_path, created_at " +
            "FROM saved_items WHERE is_archived = 0 ORDER BY created_at DESC",
    )
    fun observePreviews(): Flow<List<ItemPreviewRow>>

    @Query(
        "SELECT saved_items.id AS id, saved_items.search_text AS search_text, saved_items.title AS title, " +
            "saved_items.created_at AS created_at FROM saved_items " +
            "JOIN saved_items_fts ON saved_items.rowid = saved_items_fts.rowid " +
            "WHERE saved_items_fts MATCH :match AND saved_items.is_archived = 0 LIMIT :limit",
    )
    suspend fun ftsCandidates(match: String, limit: Int): List<FtsCandidate>

    @Query("SELECT * FROM saved_items WHERE is_archived = 0 ORDER BY created_at DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<SavedItemEntity>

    @Query("SELECT id FROM saved_items WHERE normalized_url = :normalizedUrl AND id != :excludeId LIMIT 1")
    suspend fun findDuplicate(normalizedUrl: String, excludeId: String): String?

    @Query("SELECT id FROM saved_items")
    suspend fun allIds(): List<String>

    @Query("SELECT id FROM saved_items WHERE folder_id IS NULL AND is_archived = 0")
    suspend fun unsortedIds(): List<String>

    @Query("SELECT id FROM saved_items WHERE ai_status IN ('PENDING','FAILED','SKIPPED')")
    suspend fun idsNeedingAi(): List<String>

    @Query("SELECT COUNT(*) FROM saved_items")
    suspend fun count(): Int

    @Query("UPDATE saved_items SET processing_step = :step WHERE id = :id")
    suspend fun setStep(id: String, step: String?)

    @Query("UPDATE saved_items SET processing_step = NULL WHERE processing_step IS NOT NULL")
    suspend fun clearStaleSteps()

    @Query("UPDATE saved_items SET folder_id = :folderId, folder_locked = :locked, updated_at = :now WHERE id = :id")
    suspend fun setFolder(id: String, folderId: String?, locked: Boolean, now: Long)

    @Query("DELETE FROM saved_items WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface FolderDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(folder: FolderEntity)

    @Update
    suspend fun update(folder: FolderEntity)

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE")
    suspend fun all(): List<FolderEntity>

    @Query(
        "SELECT folders.*, (SELECT COUNT(*) FROM saved_items WHERE saved_items.folder_id = folders.id " +
            "AND saved_items.is_archived = 0) AS item_count FROM folders " +
            "ORDER BY item_count DESC, name COLLATE NOCASE",
    )
    fun observeWithCounts(): Flow<List<FolderWithCount>>

    @Query("SELECT * FROM folders WHERE name_key = :key LIMIT 1")
    suspend fun findByKey(key: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun get(id: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE id = :id")
    fun observe(id: String): Flow<FolderEntity?>

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface VoiceNoteDao {
    @Insert
    suspend fun insert(note: VoiceNoteEntity)

    @Update
    suspend fun update(note: VoiceNoteEntity)

    @Query("SELECT * FROM voice_notes WHERE item_id = :itemId ORDER BY created_at")
    suspend fun forItem(itemId: String): List<VoiceNoteEntity>

    @Query("SELECT DISTINCT item_id FROM voice_notes WHERE transcript_status IN ('PENDING','NO_MODEL')")
    suspend fun itemsAwaitingTranscript(): List<String>
}

@Dao
interface TagDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(tags: List<TagEntity>)

    @Query("DELETE FROM item_tags WHERE item_id = :itemId")
    suspend fun clear(itemId: String)

    @Query("DELETE FROM item_tags WHERE item_id = :itemId AND tag = :tag")
    suspend fun remove(itemId: String, tag: String)

    @Query(
        "SELECT item_tags.tag AS tag, COUNT(*) AS count FROM item_tags " +
            "JOIN saved_items ON saved_items.id = item_tags.item_id WHERE saved_items.is_archived = 0 " +
            "GROUP BY item_tags.tag HAVING COUNT(*) >= :minCount ORDER BY count DESC, tag ASC LIMIT :limit",
    )
    fun observeTopTags(limit: Int, minCount: Int): Flow<List<TagCount>>
}

@Dao
interface EmbeddingDao {
    @Upsert
    suspend fun upsert(embedding: EmbeddingEntity)

    @Query("SELECT * FROM item_embeddings WHERE item_id = :itemId")
    suspend fun get(itemId: String): EmbeddingEntity?

    @Query("SELECT item_id, vector FROM item_embeddings WHERE model = :model")
    suspend fun allForModel(model: String): List<VectorRow>

    @Query("SELECT COUNT(*) FROM item_embeddings WHERE model = :model")
    fun observeCount(model: String): Flow<Int>

    @Query("DELETE FROM item_embeddings WHERE model != :model")
    suspend fun deleteOtherModels(model: String)
}
