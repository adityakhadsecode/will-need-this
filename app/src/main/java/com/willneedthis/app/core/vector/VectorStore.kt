package com.willneedthis.app.core.vector

import com.willneedthis.app.core.database.dao.EmbeddingDao
import com.willneedthis.app.core.database.entities.EmbeddingEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Semantic index: unit vectors stored in Room, scored by brute-force dot product.
 * A personal vault holds thousands of items, not millions, so an exact scan over an
 * in-memory copy takes a few milliseconds and needs no native ANN index.
 */
@Singleton
class VectorStore @Inject constructor(private val dao: EmbeddingDao) {

    data class Scored(val itemId: String, val score: Float)

    private val mutex = Mutex()
    private var cachedModel: String? = null
    private var cache: HashMap<String, FloatArray>? = null

    suspend fun put(itemId: String, modelKey: String, vector: FloatArray, textHash: Int) {
        val unit = VectorMath.normalize(vector)
        dao.upsert(
            EmbeddingEntity(
                itemId = itemId,
                model = modelKey,
                dims = unit.size,
                vector = VectorMath.toBytes(unit),
                textHash = textHash,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        mutex.withLock {
            if (cachedModel == modelKey) cache?.put(itemId, unit)
        }
    }

    /** True when [itemId] already has a vector for this model built from the same text. */
    suspend fun isCurrent(itemId: String, modelKey: String, textHash: Int): Boolean {
        val existing = dao.get(itemId) ?: return false
        return existing.model == modelKey && existing.textHash == textHash
    }

    suspend fun forget(itemId: String) = mutex.withLock { cache?.remove(itemId) }

    suspend fun invalidate() = mutex.withLock {
        cache = null
        cachedModel = null
    }

    /** Removes vectors made by any other embedding model (after switching provider). */
    suspend fun dropOtherModels(modelKey: String) {
        dao.deleteOtherModels(modelKey)
        mutex.withLock {
            if (cachedModel != modelKey) {
                cache = null
                cachedModel = null
            }
        }
    }

    suspend fun search(query: FloatArray, modelKey: String, limit: Int, minScore: Float): List<Scored> {
        val vectors = vectorsFor(modelKey)
        if (vectors.isEmpty()) return emptyList()
        val unit = VectorMath.normalize(query)
        return withContext(Dispatchers.Default) {
            vectors.entries.asSequence()
                .filter { it.value.size == unit.size }
                .map { Scored(it.key, VectorMath.dot(unit, it.value)) }
                .filter { it.score >= minScore }
                .sortedByDescending { it.score }
                .take(limit)
                .toList()
        }
    }

    private suspend fun vectorsFor(modelKey: String): Map<String, FloatArray> = mutex.withLock {
        val current = cache
        if (current != null && cachedModel == modelKey) return@withLock current
        val loaded = HashMap<String, FloatArray>()
        dao.allForModel(modelKey).forEach { row -> loaded[row.itemId] = VectorMath.fromBytes(row.vector) }
        cache = loaded
        cachedModel = modelKey
        loaded
    }
}
