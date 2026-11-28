package com.willneedthis.app.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.willneedthis.app.core.database.dao.FolderDao
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.FolderWithCount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FolderRepository @Inject constructor(private val dao: FolderDao) {

    /** Serialises find-or-create so two items filed at once can't create twin folders. */
    private val createLock = Mutex()

    fun observeWithCounts(): Flow<List<FolderWithCount>> = dao.observeWithCounts()

    fun observeAll(): Flow<List<FolderEntity>> = dao.observeAll()

    fun observe(id: String): Flow<FolderEntity?> = dao.observe(id)

    suspend fun all(): List<FolderEntity> = dao.all()

    suspend fun get(id: String): FolderEntity? = dao.get(id)

    /** Existing folder matching [name] (forgiving spelling, case and plurals), else a new one. */
    suspend fun findOrCreate(name: String, aiGenerated: Boolean): FolderEntity = createLock.withLock {
        val clean = name.trim().replace(Regex("\\s+"), " ").take(MAX_NAME)
        require(clean.isNotEmpty()) { "Folder name is empty" }
        FolderMatcher.match(clean, dao.all()) { it.name }?.let { return@withLock it }
        val folder = FolderEntity(
            id = UUID.randomUUID().toString(),
            name = clean,
            nameKey = FolderMatcher.key(clean),
            isAiGenerated = aiGenerated,
            createdAt = System.currentTimeMillis(),
        )
        try {
            dao.insert(folder)
            folder
        } catch (e: SQLiteConstraintException) {
            dao.findByKey(folder.nameKey) ?: throw e
        }
    }

    /** Renames; returns false when another folder already has that name. */
    suspend fun rename(id: String, newName: String): Boolean = createLock.withLock {
        val clean = newName.trim().replace(Regex("\\s+"), " ").take(MAX_NAME)
        if (clean.isEmpty()) return@withLock false
        val folder = dao.get(id) ?: return@withLock false
        val clash = dao.findByKey(FolderMatcher.key(clean))
        if (clash != null && clash.id != id) return@withLock false
        dao.update(folder.copy(name = clean, nameKey = FolderMatcher.key(clean), isAiGenerated = false))
        true
    }

    /** Items inside move to Unsorted (foreign key SET NULL). */
    suspend fun delete(id: String) = dao.delete(id)

    private companion object {
        const val MAX_NAME = 40
    }
}
