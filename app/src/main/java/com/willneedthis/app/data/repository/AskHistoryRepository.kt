package com.willneedthis.app.data.repository

import androidx.room.withTransaction
import com.willneedthis.app.core.database.AppDatabase
import com.willneedthis.app.core.database.entities.AskConversationEntity
import com.willneedthis.app.core.database.entities.AskConversationSummary
import com.willneedthis.app.core.database.entities.AskTurnEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import javax.inject.Inject
import javax.inject.Singleton

/** Past Ask conversations, so the person can reopen one from the history list. */
@Singleton
class AskHistoryRepository @Inject constructor(private val db: AppDatabase) {

    private val dao = db.ask()

    fun observeConversations(): Flow<List<AskConversationSummary>> =
        dao.observeConversations().catch { emit(emptyList()) }

    suspend fun turns(conversationId: String): List<AskTurnEntity> = dao.turns(conversationId)

    /**
     * Saves [turn] and bumps its conversation to the top of the history. The conversation
     * is created on its first turn and named after the first question.
     */
    suspend fun saveTurn(turn: AskTurnEntity) {
        db.withTransaction {
            val now = System.currentTimeMillis()
            val existing = dao.conversation(turn.conversationId)
            dao.upsertConversation(
                existing?.copy(updatedAt = now) ?: AskConversationEntity(
                    id = turn.conversationId,
                    title = titleFor(turn.question),
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            dao.upsertTurn(turn)
        }
    }

    suspend fun delete(conversationId: String) = dao.deleteConversation(conversationId)

    suspend fun deleteAll() = dao.deleteAll()

    companion object {
        fun titleFor(question: String): String {
            val clean = question.replace(Regex("\\s+"), " ").trim()
            return if (clean.length <= 80) clean else clean.take(79).trimEnd() + "…"
        }

        /** Matched saves as "itemId:KIND" pairs, best first. Ids are UUIDs, so ':' and ',' are safe. */
        fun encodeMatches(matches: List<Pair<String, String>>): String =
            matches.joinToString(",") { (id, kind) -> "$id:$kind" }

        fun decodeMatches(raw: String): List<Pair<String, String>> =
            raw.split(',').mapNotNull { part ->
                val id = part.substringBefore(':').trim()
                if (id.isEmpty()) null else id to part.substringAfter(':', "").trim()
            }
    }
}
