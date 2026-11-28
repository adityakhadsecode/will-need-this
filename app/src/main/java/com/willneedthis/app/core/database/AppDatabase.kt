package com.willneedthis.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.willneedthis.app.core.database.dao.EmbeddingDao
import com.willneedthis.app.core.database.dao.FolderDao
import com.willneedthis.app.core.database.dao.ItemDao
import com.willneedthis.app.core.database.dao.TagDao
import com.willneedthis.app.core.database.dao.VoiceNoteDao
import com.willneedthis.app.core.database.entities.EmbeddingEntity
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.SavedItemEntity
import com.willneedthis.app.core.database.entities.SavedItemFts
import com.willneedthis.app.core.database.entities.TagEntity
import com.willneedthis.app.core.database.entities.VoiceNoteEntity

@Database(
    entities = [
        FolderEntity::class,
        SavedItemEntity::class,
        SavedItemFts::class,
        VoiceNoteEntity::class,
        TagEntity::class,
        EmbeddingEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun items(): ItemDao
    abstract fun folders(): FolderDao
    abstract fun voiceNotes(): VoiceNoteDao
    abstract fun tags(): TagDao
    abstract fun embeddings(): EmbeddingDao

    companion object {
        const val NAME = "wnt.db"
    }
}
