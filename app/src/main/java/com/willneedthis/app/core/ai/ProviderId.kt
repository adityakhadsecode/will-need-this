package com.willneedthis.app.core.ai

/** Bring-your-own-key providers. Stored by name, so never rename an entry. */
enum class ProviderId(
    val label: String,
    /** Whether this provider can also produce embeddings for semantic search. */
    val supportsEmbeddings: Boolean,
    val requiresKey: Boolean,
    val keyHint: String,
    val consoleUrl: String?,
    val blurb: String,
) {
    GEMINI(
        label = "Gemini",
        supportsEmbeddings = true,
        requiresKey = true,
        keyHint = "AIza…",
        consoleUrl = "https://aistudio.google.com/apikey",
        blurb = "Google AI Studio key. Also powers semantic search.",
    ),
    OPENAI(
        label = "OpenAI",
        supportsEmbeddings = true,
        requiresKey = true,
        keyHint = "sk-…",
        consoleUrl = "https://platform.openai.com/api-keys",
        blurb = "OpenAI platform key. Also powers semantic search.",
    ),
    ANTHROPIC(
        label = "Claude",
        supportsEmbeddings = false,
        requiresKey = true,
        keyHint = "sk-ant-…",
        consoleUrl = "https://console.anthropic.com/settings/keys",
        blurb = "Anthropic API key. Pair with a Gemini or OpenAI key for semantic search.",
    ),
    GROQ(
        label = "Groq",
        supportsEmbeddings = false,
        requiresKey = true,
        keyHint = "gsk_…",
        consoleUrl = "https://console.groq.com/keys",
        blurb = "Fast open models. Pair with a Gemini or OpenAI key for semantic search.",
    ),
    CUSTOM(
        label = "Ollama (local)",
        supportsEmbeddings = true,
        requiresKey = false,
        keyHint = "Optional",
        consoleUrl = null,
        blurb = "Ollama, LM Studio or any OpenAI-compatible server on your network. No key needed unless your server asks for one.",
    ),

    /** A provider the person defines: any base URL speaking the OpenAI or Anthropic API. */
    ENDPOINT(
        label = "Custom endpoint",
        supportsEmbeddings = true,
        requiresKey = false,
        keyHint = "Optional",
        consoleUrl = null,
        blurb = "Any OpenAI- or Anthropic-compatible API, such as OpenRouter, Together, DeepSeek, Mistral or your own gateway. Enter its base URL and key; the models load automatically.",
    );

    /** Name of this provider's API key inside [com.willneedthis.app.core.security.SecretStore]. */
    val secretName: String get() = "api_key_${name.lowercase()}"
}

/** Wire protocol of a custom endpoint. Stored by name, so never rename an entry. */
enum class ApiFormat(val label: String, val example: String) {
    OPENAI("OpenAI-compatible", "https://openrouter.ai/api/v1"),
    ANTHROPIC("Anthropic-compatible", "https://api.example.com/v1"),
}

/** The person's own provider: a display name, a base URL and the API it speaks. */
data class EndpointConfig(
    val name: String = "",
    val baseUrl: String = "",
    val format: ApiFormat = ApiFormat.OPENAI,
) {
    val displayName: String get() = name.trim().ifEmpty { hostOf(baseUrl) ?: ProviderId.ENDPOINT.label }

    val isConfigured: Boolean get() = ProviderCatalog.isValidBaseUrl(baseUrl)

    private companion object {
        fun hostOf(url: String): String? = runCatching { java.net.URI(url.trim()).host?.removePrefix("www.")?.removePrefix("api.") }
            .getOrNull()?.takeIf { it.isNotBlank() }
    }
}

object ProviderCatalog {
    const val DEFAULT_CUSTOM_BASE_URL = "http://localhost:11434/v1"
    const val GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta"
    const val OPENAI_BASE = "https://api.openai.com/v1"
    const val GROQ_BASE = "https://api.groq.com/openai/v1"
    const val ANTHROPIC_BASE = "https://api.anthropic.com/v1"

    data class ModelOption(val id: String, val note: String)

    /** Empty for a custom endpoint: its models are only known once its list has been fetched. */
    fun defaultModel(provider: ProviderId): String = when (provider) {
        ProviderId.GEMINI -> "gemini-2.5-flash"
        ProviderId.OPENAI -> "gpt-5-mini"
        ProviderId.ANTHROPIC -> "claude-opus-5-5"
        ProviderId.GROQ -> "llama-3.3-70b-versatile"
        ProviderId.CUSTOM -> "llama3.2"
        ProviderId.ENDPOINT -> ""
    }

    /** Shown before the key is verified; afterwards the provider's live model list is offered. */
    fun suggestedModels(provider: ProviderId): List<ModelOption> = when (provider) {
        ProviderId.GEMINI -> listOf(
            ModelOption("gemini-2.5-flash", "Fast, low cost"),
            ModelOption("gemini-2.5-flash-lite", "Cheapest"),
            ModelOption("gemini-2.5-pro", "Best quality"),
        )
        ProviderId.OPENAI -> listOf(
            ModelOption("gpt-5-mini", "Balanced"),
            ModelOption("gpt-5-nano", "Cheapest"),
            ModelOption("gpt-5", "Best quality"),
        )
        ProviderId.ANTHROPIC -> listOf(
            ModelOption("claude-opus-5-5", "Best quality"),
            ModelOption("claude-sonnet-5-5", "Balanced"),
            ModelOption("claude-haiku-5-5", "Fastest, lowest cost"),
            ModelOption("claude-fable-5-2", "Most capable, highest cost"),
        )
        ProviderId.GROQ -> listOf(
            ModelOption("llama-3.3-70b-versatile", "Balanced"),
            ModelOption("llama-3.1-8b-instant", "Fastest"),
            ModelOption("openai/gpt-oss-120b", "Best quality"),
        )
        ProviderId.CUSTOM -> listOf(
            ModelOption("llama3.2", "Ollama default"),
            ModelOption("qwen2.5", "Good at JSON"),
        )
        ProviderId.ENDPOINT -> emptyList()
    }

    fun defaultEmbeddingModel(provider: ProviderId): String? = when (provider) {
        ProviderId.GEMINI -> "gemini-embedding-001"
        ProviderId.OPENAI -> "text-embedding-3-small"
        ProviderId.CUSTOM -> "nomic-embed-text"
        ProviderId.ANTHROPIC, ProviderId.GROQ, ProviderId.ENDPOINT -> null
    }

    fun baseUrl(provider: ProviderId, customBaseUrl: String, endpointBaseUrl: String = ""): String = when (provider) {
        ProviderId.GEMINI -> GEMINI_BASE
        ProviderId.OPENAI -> OPENAI_BASE
        ProviderId.ANTHROPIC -> ANTHROPIC_BASE
        ProviderId.GROQ -> GROQ_BASE
        ProviderId.CUSTOM -> customBaseUrl.trim().trimEnd('/').ifEmpty { DEFAULT_CUSTOM_BASE_URL }
        ProviderId.ENDPOINT -> normalizeBaseUrl(endpointBaseUrl)
    }

    /**
     * People paste whatever their provider's docs show, often a full request URL. Keeps the
     * API root: "https://x.ai/v1/chat/completions/" becomes "https://x.ai/v1".
     */
    fun normalizeBaseUrl(raw: String): String {
        var url = raw.trim().trimEnd('/')
        if (url.isNotEmpty() && !url.contains("://")) url = "https://$url"
        val suffixes = listOf("/chat/completions", "/completions", "/messages", "/models", "/embeddings", "/responses")
        var changed = true
        while (changed) {
            changed = false
            for (suffix in suffixes) {
                if (url.endsWith(suffix, ignoreCase = true)) {
                    url = url.dropLast(suffix.length).trimEnd('/')
                    changed = true
                }
            }
        }
        return url
    }

    fun isValidBaseUrl(raw: String): Boolean {
        val url = normalizeBaseUrl(raw)
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) return false
        return runCatching { !java.net.URI(url).host.isNullOrBlank() }.getOrDefault(false)
    }

    /** Hides embedding, audio, image and moderation models from the chat-model picker. */
    fun isChatModel(provider: ProviderId, id: String): Boolean {
        val lower = id.lowercase()
        val excluded = listOf(
            "embed", "whisper", "tts", "audio", "image", "dall-e", "moderation", "transcribe",
            "realtime", "search", "guard", "aqa", "imagen", "veo", "computer-use", "davinci", "babbage",
        )
        if (excluded.any { it in lower }) return false
        return when (provider) {
            ProviderId.OPENAI -> lower.startsWith("gpt") || lower.startsWith("o1") || lower.startsWith("o3") ||
                lower.startsWith("o4") || lower.startsWith("chatgpt")
            ProviderId.GEMINI -> lower.startsWith("gemini")
            ProviderId.ANTHROPIC -> lower.startsWith("claude")
            ProviderId.GROQ, ProviderId.CUSTOM, ProviderId.ENDPOINT -> true
        }
    }

    /**
     * The model to use once a provider's live list is known: the current pick when it's
     * still offered, else the default or a suggested model on the list, else (for a custom
     * endpoint, whose models aren't known ahead) a well-known capable model, else the first.
     */
    fun pickModel(provider: ProviderId, current: String?, available: List<String>): String? {
        if (available.isEmpty()) return current?.takeIf { it.isNotBlank() }
        if (current != null && current.isNotBlank() && current in available) return current
        val default = defaultModel(provider)
        if (default.isNotBlank() && default in available) return default
        suggestedModels(provider).firstOrNull { it.id in available }?.let { return it.id }
        // Gateways prefix ids ("openai/gpt-5-mini") and add variants, so match by name.
        WELL_KNOWN_MODELS.firstNotNullOfOrNull { known ->
            available.filter { known in it.lowercase() }.minByOrNull { it.length }
        }?.let { return it }
        return available.first()
    }

    /** Capable, affordable chat models that many gateways offer, best first. */
    private val WELL_KNOWN_MODELS = listOf(
        "gpt-5-mini", "gemini-2.5-flash", "claude-sonnet", "claude-haiku", "gpt-4.1-mini", "gpt-4o-mini",
        "deepseek-chat", "deepseek-v3", "llama-3.3-70b", "qwen3", "qwen2.5", "mistral-small", "mistral-large",
    )
}
