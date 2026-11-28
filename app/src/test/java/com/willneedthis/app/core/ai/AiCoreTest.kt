package com.willneedthis.app.core.ai

import com.willneedthis.app.domain.model.ItemType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class AiCoreTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `JsonExtract reads raw, fenced, and prose-wrapped JSON with nested braces in strings`() {
        val raw = "\uFEFF{\"folder\":\"Video Ideas\",\"tags\":[\"lighting\",\"desk\"]}"
        assertEquals("Video Ideas", JsonExtract.objectFrom(raw, json).string("folder"))

        val fenced = "Here you go:\n```json\n{\"answer\":\"Use {curly} braces in \\\"quotes\\\"\",\"item_ids\":[\"i1\"]}\n```"
        val extracted = JsonExtract.objectFrom(fenced, json)
        assertEquals("""Use {curly} braces in "quotes"""", extracted.string("answer"))
        assertEquals(listOf("i1"), extracted.stringList("item_ids"))
    }

    @Test(expected = AiException::class)
    fun `JsonExtract throws BAD_RESPONSE when no object exists`() {
        JsonExtract.objectFrom("No JSON here at all.", json)
    }

    @Test
    fun `JsonObject tolerant helpers handle nulls, strings, booleans, and comma lists`() {
        val obj = JsonExtract.objectFrom(
            """{"s":"  hello  ","n":null,"nullStr":"null","bTrue":"yes","listStr":"a, b , , c"}""",
            json,
        )
        assertEquals("hello", obj.string("s"))
        assertNull(obj.string("n"))
        assertNull(obj.string("nullStr"))
        assertEquals(true, obj.bool("bTrue"))
        assertEquals(listOf("a", "b", "c"), obj.stringList("listStr"))
    }

    @Test
    fun `Prompts cleanFolderName and parseLocalDateTime normalize edge cases`() {
        assertEquals("Video Ideas", Prompts.cleanFolderName("  \"Video   Ideas/\"  "))
        assertNull(Prompts.cleanFolderName("none"))
        assertNull(Prompts.cleanFolderName("null"))
        assertEquals(40, Prompts.cleanFolderName("A".repeat(55))?.length)

        val zone = ZoneId.of("UTC")
        val exact = Prompts.parseLocalDateTime("2026-12-01T14:30", zone)
        assertEquals(ZonedDateTime.of(2026, 12, 1, 14, 30, 0, 0, zone).toInstant().toEpochMilli(), exact)

        val dateOnly = Prompts.parseLocalDateTime("2026-12-01", zone)
        assertEquals(ZonedDateTime.of(2026, 12, 1, 9, 0, 0, 0, zone).toInstant().toEpochMilli(), dateOnly)

        assertNull(Prompts.parseLocalDateTime("tomorrow morning", zone))
    }

    @Test
    fun `Prompts parseOrganize honors lockedFolder, cleans tags, and drops past reminders`() {
        val now = ZonedDateTime.of(2026, 11, 28, 12, 0, 0, 0, ZoneId.of("UTC"))
        val input = OrganizeInput(
            type = ItemType.INSTAGRAM_REEL,
            lockedFolder = "Pinned Folder",
            now = now,
        )
        val obj = JsonExtract.objectFrom(
            """{
              "folder": "AI Suggested",
              "title": "Desk Lighting",
              "summary": "Warm key light setup.",
              "intent": "Recreate this",
              "action": "Recreate",
              "tags": ["#Lighting", "lighting", "Desk-Tour", "A", "B", "C", "D", "E"],
              "remind_at": "2026-11-29T09:00"
            }""",
            json,
        )
        val result = Prompts.parseOrganize(obj, input, "Gemini · gemini-2.5-flash")
        assertEquals("Pinned Folder", result.folder)
        assertEquals(listOf("lighting", "desk-tour", "a", "b", "c", "d"), result.tags)
        assertEquals(
            ZonedDateTime.of(2026, 11, 29, 9, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(),
            result.remindAt,
        )

        val pastObj = JsonExtract.objectFrom("""{"folder":"Work","remind_at":"2026-11-27T09:00"}""", json)
        assertNull(Prompts.parseOrganize(pastObj, input.copy(lockedFolder = null), "m").remindAt)
    }

    @Test
    fun `Prompts parseAsk maps short bracketed, bare, numeric, and direct item ids`() {
        val candidates = listOf(
            AskCandidate("uuid-1", "Reel one"),
            AskCandidate("uuid-2", "Note two"),
            AskCandidate("uuid-3", "Channel three"),
        )
        val obj = JsonExtract.objectFrom(
            """{"answer":"Found them.","item_ids":["[i2]","i1","3","uuid-2","unknown"]}""",
            json,
        )
        val parsed = Prompts.parseAsk(obj, candidates, "OpenAI · gpt-5-mini")
        assertEquals("Found them.", parsed.answer)
        assertEquals(listOf("uuid-2", "uuid-1", "uuid-3"), parsed.itemIds)
    }

    @Test
    fun `ClaudeModels detects structured output, effort, and fallback support by family`() {
        val opus55 = ClaudeModels.features("claude-opus-5-5")
        assertTrue(opus55.structuredOutputs && opus55.effort && opus55.serverFallback)

        val haiku55 = ClaudeModels.features("claude-haiku-5-5-20261001")
        assertTrue(haiku55.structuredOutputs && haiku55.effort)
        assertFalse(haiku55.serverFallback)

        val sonnet46 = ClaudeModels.features("claude-sonnet-4-6")
        assertTrue(sonnet46.structuredOutputs && sonnet46.effort)
        assertFalse(sonnet46.serverFallback)

        assertEquals(ClaudeModels.Features.NONE, ClaudeModels.features("claude-3-haiku-20240307"))
    }

    @Test
    fun `AiException maps HTTP codes and retryability accurately`() {
        val auth = AiException.forHttp(401, "Bad key")
        assertEquals(AiException.Kind.AUTH, auth.kind)
        assertFalse(auth.retryable)

        val rate = AiException.forHttp(429, null)
        assertEquals(AiException.Kind.RATE_LIMIT, rate.kind)
        assertTrue(rate.retryable)

        val server = AiException.forHttp(503, null)
        assertEquals(AiException.Kind.SERVER, server.kind)
        assertTrue(server.retryable)

        val bad = AiException.forHttp(404, "No model")
        assertEquals(AiException.Kind.BAD_REQUEST, bad.kind)
        assertFalse(bad.retryable)
    }

    @Test
    fun `ProviderCatalog filters non-chat models cleanly`() {
        assertTrue(ProviderCatalog.isChatModel(ProviderId.GEMINI, "gemini-2.5-flash"))
        assertFalse(ProviderCatalog.isChatModel(ProviderId.GEMINI, "gemini-embedding-001"))
        assertFalse(ProviderCatalog.isChatModel(ProviderId.GEMINI, "imagen-3.0"))
        assertTrue(ProviderCatalog.isChatModel(ProviderId.OPENAI, "gpt-5-mini"))
        assertFalse(ProviderCatalog.isChatModel(ProviderId.OPENAI, "text-embedding-3-small"))
        assertFalse(ProviderCatalog.isChatModel(ProviderId.OPENAI, "whisper-1"))
        assertTrue(ProviderCatalog.isChatModel(ProviderId.ANTHROPIC, "claude-opus-5-5"))
        assertTrue(ProviderCatalog.isChatModel(ProviderId.CUSTOM, "llama3.2"))
    }
}
