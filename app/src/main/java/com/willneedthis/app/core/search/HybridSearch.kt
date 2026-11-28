package com.willneedthis.app.core.search

import android.util.Log
import com.willneedthis.app.core.ai.AiGateway
import com.willneedthis.app.core.database.dao.ItemDao
import com.willneedthis.app.core.database.entities.FtsCandidate
import com.willneedthis.app.core.vector.VectorStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln

/**
 * Finds items for a natural-language question by fusing keyword hits (FTS4) with semantic
 * hits (embeddings) using reciprocal rank fusion. Works keyword-only when no embedding
 * provider is set up or the device is offline.
 */
@Singleton
class HybridSearch @Inject constructor(
    private val items: ItemDao,
    private val vectors: VectorStore,
    private val ai: AiGateway,
) {

    data class Hit(val itemId: String, val score: Double, val keyword: Boolean, val semantic: Boolean)

    data class Outcome(val hits: List<Hit>, val usedSemantic: Boolean)

    suspend fun search(query: String, limit: Int = 25): Outcome {
        val keywordRanked = keywordRank(query)
        val semanticRanked = semanticRank(query)

        val fused = HashMap<String, Double>()
        keywordRanked.forEachIndexed { rank, id -> fused.merge(id, 1.0 / (RRF_K + rank), Double::plus) }
        semanticRanked?.forEachIndexed { rank, id -> fused.merge(id, 1.0 / (RRF_K + rank), Double::plus) }

        val keywordSet = keywordRanked.toSet()
        val semanticSet = semanticRanked.orEmpty().toSet()
        var hits = fused.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { Hit(it.key, it.value, it.key in keywordSet, it.key in semanticSet) }

        // Nothing matched at all: hand the model the most recent saves so it can still help
        // ("that reel from yesterday").
        if (hits.isEmpty()) {
            hits = items.recent(RECENT_FALLBACK).map { Hit(it.id, 0.0, keyword = false, semantic = false) }
        }
        return Outcome(hits, usedSemantic = semanticRanked != null)
    }

    private suspend fun keywordRank(query: String): List<String> {
        val match = FtsQuery.build(query, matchAll = false) ?: return emptyList()
        val terms = FtsQuery.terms(query).ifEmpty { FtsQuery.terms(query, dropStopwords = false) }
        val candidates = runCatching { items.ftsCandidates(match, KEYWORD_POOL) }
            .onFailure { Log.w(TAG, "FTS query failed for '$match'", it) }
            .getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        return candidates
            .map { it.id to relevance(it, terms, now) }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    /** Term coverage first (how many distinct words matched), then frequency, title hits and recency. */
    private fun relevance(candidate: FtsCandidate, terms: List<String>, now: Long): Double {
        val text = candidate.searchText.lowercase()
        val title = candidate.title.orEmpty().lowercase()
        var covered = 0
        var frequency = 0.0
        var titleHits = 0
        for (term in terms) {
            val count = countPrefixMatches(text, term)
            if (count > 0) covered++
            frequency += ln(1.0 + count)
            if (countPrefixMatches(title, term) > 0) titleHits++
        }
        val ageDays = ((now - candidate.createdAt).coerceAtLeast(0) / 86_400_000.0)
        val recency = 1.0 / (1.0 + ageDays / 30.0)
        return covered * 10.0 + frequency * 2.0 + titleHits * 3.0 + recency
    }

    private fun countPrefixMatches(text: String, term: String): Int {
        var count = 0
        var index = text.indexOf(term)
        while (index >= 0) {
            val atWordStart = index == 0 || !text[index - 1].isLetterOrDigit()
            if (atWordStart) count++
            index = text.indexOf(term, index + term.length)
        }
        return count
    }

    private suspend fun semanticRank(query: String): List<String>? {
        val target = ai.embeddingTarget() ?: return null
        return runCatching {
            val vector = ai.embed(target, listOf(query), isQuery = true).firstOrNull() ?: return null
            vectors.search(vector, target.modelKey, SEMANTIC_POOL, MIN_SIMILARITY).map { it.itemId }
        }.onFailure { Log.w(TAG, "Semantic search unavailable", it) }.getOrNull()
    }

    private companion object {
        const val TAG = "HybridSearch"
        const val RRF_K = 60.0
        const val KEYWORD_POOL = 200
        const val SEMANTIC_POOL = 40
        const val RECENT_FALLBACK = 15
        const val MIN_SIMILARITY = 0.2f
    }
}
