package com.willneedthis.app.domain.usecase

import com.willneedthis.app.core.ai.AiException
import com.willneedthis.app.core.ai.AiGateway
import com.willneedthis.app.core.ai.AskCandidate
import com.willneedthis.app.core.ai.AskTurn
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.search.HybridSearch
import com.willneedthis.app.data.repository.ItemRepository
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** "Is there something I saved where I said...?" - retrieval first, then the BYOK model answers. */
@Singleton
class AskBrainUseCase @Inject constructor(
    private val search: HybridSearch,
    private val repo: ItemRepository,
    private val ai: AiGateway,
) {

    enum class MatchKind { SEMANTIC, KEYWORD, BOTH, RECENT }

    data class Match(val item: ItemWithRelations, val kind: MatchKind)

    data class Answer(
        val text: String,
        val matches: List<Match>,
        val usedAi: Boolean,
        val usedSemantic: Boolean,
        val searchedCount: Int,
        val elapsedMs: Long,
        val model: String?,
        val error: String?,
    )

    suspend fun ask(question: String, history: List<AskTurn>): Answer {
        val started = System.nanoTime()
        val outcome = search.search(question, limit = CANDIDATES)
        val kinds = outcome.hits.associate { hit ->
            hit.itemId to when {
                hit.keyword && hit.semantic -> MatchKind.BOTH
                hit.semantic -> MatchKind.SEMANTIC
                hit.keyword -> MatchKind.KEYWORD
                else -> MatchKind.RECENT
            }
        }
        val candidates = repo.getManyOrdered(outcome.hits.map { it.itemId })
        val searchMs = (System.nanoTime() - started) / 1_000_000

        fun matchesFor(items: List<ItemWithRelations>) = items.map { Match(it, kinds[it.item.id] ?: MatchKind.RECENT) }

        val target = ai.chatTarget()
        if (target == null) {
            val keywordOnly = candidates.filter { kinds[it.item.id] != MatchKind.RECENT }.take(FALLBACK_RESULTS)
            val text = if (keywordOnly.isEmpty()) {
                "Nothing matched those words. Add an AI provider in Settings and I can search by meaning too."
            } else {
                "Here's what matched your words. Add an AI provider in Settings for a direct answer."
            }
            return Answer(text, matchesFor(keywordOnly), false, outcome.usedSemantic, candidates.size, searchMs, null, null)
        }

        return try {
            val result = ai.ask(
                question = question,
                candidates = candidates.map { AskCandidate(it.item.id, describe(it)) },
                history = history,
            )
            val chosen = repo.getManyOrdered(result.itemIds)
            Answer(result.answer, matchesFor(chosen), true, outcome.usedSemantic, candidates.size, searchMs, result.model, null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiException) {
            val fallback = candidates.filter { kinds[it.item.id] != MatchKind.RECENT }.take(FALLBACK_RESULTS)
            Answer(e.userMessage, matchesFor(fallback), false, outcome.usedSemantic, candidates.size, searchMs, null, e.userMessage)
        }
    }

    private fun describe(full: ItemWithRelations): String = buildString {
        val item = full.item
        append(item.type.label)
        append(" · saved ")
        append(DATE.format(Instant.ofEpochMilli(item.createdAt).atZone(ZoneId.systemDefault())))
        full.folder?.let { append(" · folder: ").append(it.name) }
        appendLine()
        item.title?.let { appendLine("title: ${it.take(200)}") }
        item.author?.let { appendLine("by: $it") }
        item.userNote?.let { appendLine("note: ${it.take(400)}") }
        full.voiceNotes.mapNotNull { it.transcript }.joinToString(" ").takeIf { it.isNotBlank() }
            ?.let { appendLine("voice note: ${it.take(500)}") }
        item.aiIntent?.let { appendLine("intent: $it") }
        item.aiSummary?.let { appendLine("summary: $it") }
        full.tagNames.takeIf { it.isNotEmpty() }?.let { appendLine("tags: ${it.joinToString(", ")}") }
        item.description?.let { appendLine("caption: ${it.replace('\n', ' ').take(300)}") }
        item.mediaTranscript?.let { appendLine("said in the video: ${it.replace('\n', ' ').take(500)}") }
        item.ocrText?.let { appendLine("text in image: ${it.replace('\n', ' ').take(300)}") }
        item.fileName?.let { appendLine("file: $it") }
        item.url?.let { appendLine("link: ${it.take(120)}") }
    }

    private companion object {
        const val CANDIDATES = 25
        const val FALLBACK_RESULTS = 8
        val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    }
}
