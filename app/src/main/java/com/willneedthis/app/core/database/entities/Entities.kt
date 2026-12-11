package com.willneedthis.app.core.database.entities

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.willneedthis.app.domain.model.AiStatus
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.domain.model.MediaTranscriptStatus
import com.willneedthis.app.domain.model.TranscriptStatus

@Entity(
    tableName = "folders",
    indices = [Index(value = ["name_key"], unique = true)],
)
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** Lower-cased, trimmed name; enforces case-insensitive uniqueness. */
    @ColumnInfo(name = "name_key") val nameKey: String,
    @ColumnInfo(name = "is_ai_generated") val isAiGenerated: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
    tableName = "saved_items",
    indices = [
        Index("folder_id"),
        Index("created_at"),
        Index("type"),
        Index("normalized_url"),
    ],
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folder_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
)
data class SavedItemEntity(
    @PrimaryKey val id: String,
    val type: ItemType,
    val url: String? = null,
    @ColumnInfo(name = "normalized_url") val normalizedUrl: String? = null,
    val title: String? = null,
    val author: String? = null,
    val description: String? = null,
    @ColumnInfo(name = "site_name") val siteName: String? = null,
    @ColumnInfo(name = "thumbnail_url") val thumbnailUrl: String? = null,
    @ColumnInfo(name = "thumbnail_path") val thumbnailPath: String? = null,
    @ColumnInfo(name = "media_path") val mediaPath: String? = null,
    @ColumnInfo(name = "media_mime") val mediaMime: String? = null,
    @ColumnInfo(name = "media_duration_ms") val mediaDurationMs: Long? = null,
    @ColumnInfo(name = "file_name") val fileName: String? = null,
    @ColumnInfo(name = "file_size") val fileSize: Long? = null,
    @ColumnInfo(name = "shared_text") val sharedText: String? = null,
    @ColumnInfo(name = "folder_id") val folderId: String? = null,
    /** True when the user picked the folder; the AI never moves it then. */
    @ColumnInfo(name = "folder_locked") val folderLocked: Boolean = false,
    /** True when the user renamed the save; the AI keeps their title then. */
    @ColumnInfo(name = "title_locked", defaultValue = "0") val titleLocked: Boolean = false,
    @ColumnInfo(name = "user_note") val userNote: String? = null,
    @ColumnInfo(name = "ai_intent") val aiIntent: String? = null,
    @ColumnInfo(name = "ai_summary") val aiSummary: String? = null,
    @ColumnInfo(name = "ai_action") val aiAction: String? = null,
    @ColumnInfo(name = "ai_model") val aiModel: String? = null,
    @ColumnInfo(name = "ai_status") val aiStatus: AiStatus = AiStatus.PENDING,
    @ColumnInfo(name = "ai_error") val aiError: String? = null,
    @ColumnInfo(name = "ocr_text") val ocrText: String? = null,
    @ColumnInfo(name = "ocr_done") val ocrDone: Boolean = false,
    /** What is said in the item's video (e.g. an Instagram reel's audio), transcribed on this phone. */
    @ColumnInfo(name = "media_transcript") val mediaTranscript: String? = null,
    /** Null when nobody asked for the audio to be transcribed. */
    @ColumnInfo(name = "media_transcript_status") val mediaTranscriptStatus: MediaTranscriptStatus? = null,
    @ColumnInfo(name = "metadata_done") val metadataDone: Boolean = false,
    @ColumnInfo(name = "processing_step") val processingStep: String? = null,
    @ColumnInfo(name = "reminder_at") val reminderAt: Long? = null,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean = false,
    @ColumnInfo(name = "is_archived") val isArchived: Boolean = false,
    /** Denormalised text the FTS index covers (title, notes, transcript, tags, OCR...). */
    @ColumnInfo(name = "search_text") val searchText: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** External-content FTS4 table; Room keeps it in sync with saved_items via triggers. */
@Fts4(contentEntity = SavedItemEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "saved_items_fts")
data class SavedItemFts(
    @ColumnInfo(name = "search_text") val searchText: String,
)

@Entity(
    tableName = "voice_notes",
    indices = [Index("item_id")],
    foreignKeys = [
        ForeignKey(
            entity = SavedItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class VoiceNoteEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "audio_path") val audioPath: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val transcript: String? = null,
    val language: String? = null,
    @ColumnInfo(name = "transcribed_with") val transcribedWith: String? = null,
    @ColumnInfo(name = "transcript_status") val transcriptStatus: TranscriptStatus = TranscriptStatus.PENDING,
    /** Comma-separated 0..100 bar heights captured while recording. */
    val waveform: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
) {
    val waveformLevels: List<Float>
        get() = waveform.split(',').mapNotNull { it.trim().toIntOrNull()?.div(100f) }

    /** False once the recording was deleted after transcription (Settings: keep voice recordings off). */
    val hasAudio: Boolean get() = audioPath.isNotBlank()
}

/** One conversation on the Ask tab, kept so it can be reopened from history. */
@Entity(tableName = "ask_conversations", indices = [Index("updated_at")])
data class AskConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** A question and the answer it got. Matched saves are stored by id and re-read when shown. */
@Entity(
    tableName = "ask_turns",
    indices = [Index("conversation_id")],
    foreignKeys = [
        ForeignKey(
            entity = AskConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class AskTurnEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "conversation_id") val conversationId: String,
    val question: String,
    val answer: String? = null,
    /** "itemId:KIND" pairs, best match first, joined with commas. */
    val matches: String = "",
    @ColumnInfo(name = "used_ai") val usedAi: Boolean = false,
    @ColumnInfo(name = "used_semantic") val usedSemantic: Boolean = false,
    @ColumnInfo(name = "searched_count") val searchedCount: Int = 0,
    @ColumnInfo(name = "elapsed_ms") val elapsedMs: Long = 0,
    val model: String? = null,
    val error: String? = null,
    /** The search itself crashed (no answer at all). */
    val failure: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

data class AskConversationSummary(
    @Embedded val conversation: AskConversationEntity,
    @ColumnInfo(name = "turn_count") val turnCount: Int,
)

@Entity(
    tableName = "item_tags",
    primaryKeys = ["item_id", "tag"],
    indices = [Index("tag")],
    foreignKeys = [
        ForeignKey(
            entity = SavedItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class TagEntity(
    @ColumnInfo(name = "item_id") val itemId: String,
    val tag: String,
)

@Entity(
    tableName = "item_embeddings",
    foreignKeys = [
        ForeignKey(
            entity = SavedItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
class EmbeddingEntity(
    @PrimaryKey @ColumnInfo(name = "item_id") val itemId: String,
    /** "<PROVIDER>:<model>" - vectors from different models are never compared. */
    val model: String,
    val dims: Int,
    /** Little-endian float32 vector. */
    val vector: ByteArray,
    @ColumnInfo(name = "text_hash") val textHash: Int,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

data class ItemWithRelations(
    @Embedded val item: SavedItemEntity,
    @Relation(parentColumn = "folder_id", entityColumn = "id")
    val folder: FolderEntity?,
    @Relation(parentColumn = "id", entityColumn = "item_id")
    val voiceNotes: List<VoiceNoteEntity>,
    @Relation(parentColumn = "id", entityColumn = "item_id")
    val tags: List<TagEntity>,
) {
    val voiceNote: VoiceNoteEntity? get() = voiceNotes.maxByOrNull { it.createdAt }
    val tagNames: List<String> get() = tags.map { it.tag }.sorted()
}

data class FolderWithCount(
    @Embedded val folder: FolderEntity,
    @ColumnInfo(name = "item_count") val itemCount: Int,
)

data class ItemPreviewRow(
    val id: String,
    @ColumnInfo(name = "folder_id") val folderId: String?,
    val type: ItemType,
    @ColumnInfo(name = "thumbnail_path") val thumbnailPath: String?,
    @ColumnInfo(name = "thumbnail_url") val thumbnailUrl: String?,
    @ColumnInfo(name = "media_path") val mediaPath: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

data class FtsCandidate(
    val id: String,
    @ColumnInfo(name = "search_text") val searchText: String,
    val title: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

data class TagCount(
    val tag: String,
    val count: Int,
)

class VectorRow(
    @ColumnInfo(name = "item_id") val itemId: String,
    val vector: ByteArray,
)
