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
        label = "Ollama",
        supportsEmbeddings = true,
        requiresKey = false,
        keyHint = "Optional",
        consoleUrl = null,
        blurb = "Ollama, LM Studio or any OpenAI-compatible server on your network. No key needed unless your server asks for one.",
    );

    /** Name of this provider's API key inside [com.willneedthis.app.core.security.SecretStore]. */
    val secretName: String get() = "api_key_${name.lowercase()}"
}

object ProviderCatalog {
    const val DEFAULT_CUSTOM_BASE_URL = "http://localhost:11434/v1"
    const val GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta"
    const val OPENAI_BASE = "https://api.openai.com/v1"
    const val GROQ_BASE = "https://api.groq.com/openai/v1"
    const val ANTHROPIC_BASE = "https://api.anthropic.com/v1"

    data class ModelOption(val id: String, val note: String)

    fun defaultModel(provider: ProviderId): String = when (provider) {
        ProviderId.GEMINI -> "gemini-2.5-flash"
        ProviderId.OPENAI -> "gpt-5-mini"
        ProviderId.ANTHROPIC -> "claude-opus-5-5"
        ProviderId.GROQ -> "llama-3.3-70b-versatile"
        ProviderId.CUSTOM -> "llama3.2"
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
    }

    fun defaultEmbeddingModel(provider: ProviderId): String? = when (provider) {
        ProviderId.GEMINI -> "gemini-embedding-001"
        ProviderId.OPENAI -> "text-embedding-3-small"
        ProviderId.CUSTOM -> "nomic-embed-text"
        ProviderId.ANTHROPIC, ProviderId.GROQ -> null
    }

    fun baseUrl(provider: ProviderId, customBaseUrl: String): String = when (provider) {
        ProviderId.GEMINI -> GEMINI_BASE
        ProviderId.OPENAI -> OPENAI_BASE
        ProviderId.ANTHROPIC -> ANTHROPIC_BASE
        ProviderId.GROQ -> GROQ_BASE
        ProviderId.CUSTOM -> customBaseUrl.trim().trimEnd('/').ifEmpty { DEFAULT_CUSTOM_BASE_URL }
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
            ProviderId.GROQ, ProviderId.CUSTOM -> true
        }
    }
}
