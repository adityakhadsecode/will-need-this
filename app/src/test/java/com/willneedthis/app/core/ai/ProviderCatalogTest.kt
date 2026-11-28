package com.willneedthis.app.core.ai

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderCatalogTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `normalizeBaseUrl keeps the API root of a pasted request URL`() {
        assertEquals("https://api.example.com/v1", ProviderCatalog.normalizeBaseUrl(" https://api.example.com/v1/chat/completions/ "))
        assertEquals("https://openrouter.ai/api/v1", ProviderCatalog.normalizeBaseUrl("openrouter.ai/api/v1/models"))
        assertEquals("https://proxy.example.dev/v1", ProviderCatalog.normalizeBaseUrl("https://proxy.example.dev/v1/messages"))
        assertEquals("http://192.168.1.20:1234/v1", ProviderCatalog.normalizeBaseUrl("http://192.168.1.20:1234/v1/"))
        assertEquals("", ProviderCatalog.normalizeBaseUrl("   "))
    }

    @Test
    fun `isValidBaseUrl needs an http scheme and a host`() {
        assertTrue(ProviderCatalog.isValidBaseUrl("https://api.together.xyz/v1"))
        assertTrue(ProviderCatalog.isValidBaseUrl("api.deepseek.com"))
        assertTrue(ProviderCatalog.isValidBaseUrl("http://10.0.2.2:11434/v1"))
        assertFalse(ProviderCatalog.isValidBaseUrl(""))
        assertFalse(ProviderCatalog.isValidBaseUrl("ftp://files.example.com"))
        assertFalse(ProviderCatalog.isValidBaseUrl("not a url"))
    }

    @Test
    fun `endpoint base URL is normalized and Ollama falls back to its default`() {
        assertEquals("https://api.example.com/v1", ProviderCatalog.baseUrl(ProviderId.ENDPOINT, "", "api.example.com/v1/chat/completions"))
        assertEquals("http://10.0.2.2:11434/v1", ProviderCatalog.baseUrl(ProviderId.CUSTOM, " http://10.0.2.2:11434/v1/ "))
    }

    @Test
    fun `pickModel keeps a still-offered pick, then prefers defaults and well-known models`() {
        val openAi = listOf("gpt-4o", "gpt-5", "gpt-5-mini", "gpt-5-nano")
        assertEquals("gpt-5", ProviderCatalog.pickModel(ProviderId.OPENAI, "gpt-5", openAi))
        assertEquals("gpt-5-mini", ProviderCatalog.pickModel(ProviderId.OPENAI, "gpt-3.5-turbo", openAi))

        // Gateways prefix ids and list dated variants: the plain name wins.
        val gateway = listOf(
            "01-ai/yi-large",
            "anthropic/claude-sonnet-4.5",
            "deepseek/deepseek-chat",
            "openai/gpt-5-mini",
            "openai/gpt-5-mini-2025-08-07",
        )
        assertEquals("openai/gpt-5-mini", ProviderCatalog.pickModel(ProviderId.ENDPOINT, null, gateway))
        assertEquals("qwen2.5-7b-instruct", ProviderCatalog.pickModel(ProviderId.ENDPOINT, "", listOf("aaa-tiny", "qwen2.5-7b-instruct", "zz-model")))
        assertEquals("first-model", ProviderCatalog.pickModel(ProviderId.ENDPOINT, null, listOf("first-model", "second-model")))

        // No list (yet): a model the person typed stays.
        assertEquals("typed-model", ProviderCatalog.pickModel(ProviderId.ENDPOINT, "typed-model", emptyList()))
        assertNull(ProviderCatalog.pickModel(ProviderId.ENDPOINT, " ", emptyList()))
    }

    @Test
    fun `modelIds reads OpenAI, Gemini, Ollama and bare-array model lists`() {
        val openAi = json.parseToJsonElement("""{"object":"list","data":[{"id":"gpt-5-mini"},{"id":"gpt-5"},{"id":"gpt-5"}]}""")
        assertEquals(listOf("gpt-5", "gpt-5-mini"), modelIds(openAi))

        val gemini = json.parseToJsonElement("""{"models":[{"name":"models/gemini-2.5-pro"},{"name":"models/gemini-2.5-flash"}]}""")
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-pro"), modelIds(gemini))

        val ollama = json.parseToJsonElement("""{"models":[{"model":"llama3.2:latest"},{"name":"qwen3:8b"}]}""")
        assertEquals(listOf("llama3.2:latest", "qwen3:8b"), modelIds(ollama))

        val bare = json.parseToJsonElement("""["model-b", " model-a ", "", {"id":"model-c"}]""")
        assertEquals(listOf("model-a", "model-b", "model-c"), modelIds(bare))

        assertEquals(emptyList<String>(), modelIds(json.parseToJsonElement("""{"error":"nope"}""")))
        assertEquals(emptyList<String>(), modelIds(json.parseToJsonElement("\"text\"")))
    }
}
