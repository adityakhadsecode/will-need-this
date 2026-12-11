package com.willneedthis.app.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import com.willneedthis.app.core.database.dao.AskDao
import com.willneedthis.app.core.database.dao.EmbeddingDao
import com.willneedthis.app.core.database.dao.FolderDao
import com.willneedthis.app.core.database.dao.ItemDao
import com.willneedthis.app.core.database.dao.TagDao
import com.willneedthis.app.core.database.dao.VoiceNoteDao
import com.willneedthis.app.core.database.entities.AskConversationEntity
import com.willneedthis.app.core.database.entities.AskTurnEntity
import com.willneedthis.app.core.database.entities.EmbeddingEntity
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.SavedItemEntity
import com.willneedthis.app.core.database.entities.SavedItemFts
import com.willneedthis.app.core.database.entities.TagEntity
import com.willneedthis.app.core.database.entities.VoiceNoteEntity

/**
 * Version history:
 * 1. First release.
 * 2. Ask chat history (ask_conversations, ask_turns) and reel transcripts on saved_items.
 */
@Database(
    entities = [
        FolderEntity::class,
        SavedItemEntity::class,
        SavedItemFts::class,
        VoiceNoteEntity::class,
        TagEntity::class,
        EmbeddingEntity::class,
        AskConversationEntity::class,
        AskTurnEntity::class,
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun items(): ItemDao
    abstract fun folders(): FolderDao
    abstract fun voiceNotes(): VoiceNoteDao
    abstract fun tags(): TagDao
    abstract fun embeddings(): EmbeddingDao
    abstract fun ask(): AskDao

    companion object {
        const val NAME = "wnt.db"
    }
}
