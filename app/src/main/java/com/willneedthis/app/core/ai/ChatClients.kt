package com.willneedthis.app.core.ai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** How much thinking a task deserves. Filing an item is light; answering a question is standard. */
enum class Depth { LIGHT, STANDARD }

data class ChatRequest(
    val system: String,
    val user: String,
    /** JSON Schema of the expected reply; adapters enforce it natively where the provider can. */
    val schema: JsonObject? = null,
    val depth: Depth = Depth.LIGHT,
)

data class ChatReply(val text: String, val model: String)

internal interface ChatClient {
    suspend fun complete(request: ChatRequest): ChatReply
}

/**
 * Claude over the Messages API (raw HTTP, matching the rest of the BYOK stack).
 * No sampling parameters are sent - current Claude models reject them - and depth is
 * expressed through output_config.effort instead.
 */
internal class AnthropicChat(
    private val http: AiHttp,
    private val apiKey: String,
    private val model: String,
    private val baseUrl: String = ProviderCatalog.ANTHROPIC_BASE,
    /** A third-party Anthropic-compatible server: send only the widely supported core request. */
    private val compatible: Boolean = false,
) : ChatClient {

    override suspend fun complete(request: ChatRequest): ChatReply {
        val features = if (compatible) ClaudeModels.Features.NONE else ClaudeModels.features(model)
        return try {
            send(request, features)
        } catch (e: AiException) {
            // An older model, or an org without one of these features: retry with the plain request.
            if (e.kind == AiException.Kind.BAD_REQUEST && e.httpCode == 400 && features != ClaudeModels.Features.NONE) {
                send(request, ClaudeModels.Features.NONE)
            } else {
                throw e
            }
        }
    }

    private suspend fun send(request: ChatRequest, features: ClaudeModels.Features): ChatReply {
        val format = request.schema?.takeIf { features.structuredOutputs }
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", MAX_TOKENS)
            put("system", request.system)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    put("content", request.user)
                }
            }
            if (features.effort || format != null) {
                putJsonObject("output_config") {
                    if (features.effort) put("effort", if (request.depth == Depth.LIGHT) "low" else "medium")
                    if (format != null) {
                        putJsonObject("format") {
                            put("type", "json_schema")
                            put("schema", format)
                        }
                    }
                }
            }
            if (features.serverFallback) put("fallbacks", "default")
        }
        val headers = buildMap {
            if (apiKey.isNotBlank()) put("x-api-key", apiKey)
            put("anthropic-version", if (compatible) COMPAT_API_VERSION else API_VERSION)
            if (features.serverFallback) put("anthropic-beta", FALLBACK_BETA)
        }
        val response = http.postJson("$baseUrl/messages", headers, body)

        // A decline arrives as HTTP 200; check it before reading content.
        val stopReason = response.string("stop_reason")
        if (stopReason == "refusal") throw AiException(AiException.Kind.REFUSED, "The model declined this request")

        val text = (response["content"] as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { (it["type"] as? JsonPrimitive)?.contentOrNull == "text" }
            .joinToString("") { (it["text"] as? JsonPrimitive)?.contentOrNull.orEmpty() }
        if (text.isBlank()) {
            val who = if (compatible) "The model" else "Claude"
            val reason = if (stopReason == "max_tokens") "$who's reply was cut off" else "$who returned an empty reply"
            throw AiException(AiException.Kind.BAD_RESPONSE, reason)
        }
        return ChatReply(text, response.string("model") ?: model)
    }

    private companion object {
        const val API_VERSION = "2026-10-21"
        /** The original Messages API version; every Anthropic-compatible server accepts it. */
        const val COMPAT_API_VERSION = "2023-06-01"
        const val FALLBACK_BETA = "server-side-fallback-2026-07-01"
        const val MAX_TOKENS = 16_000
    }
}

/** Which Messages API features a Claude model id supports. Unknown ids get the plain request. */
internal object ClaudeModels {

    data class Features(val structuredOutputs: Boolean, val effort: Boolean, val serverFallback: Boolean) {
        companion object {
            val NONE = Features(structuredOutputs = false, effort = false, serverFallback = false)
        }
    }

    private val PATTERN = Regex("""^claude-(opus|sonnet|haiku|fable|mythos)-(\d+)(?:-(\d{1,2}))?(?:-\d{8})?$""")
    private val DATE_SUFFIX = Regex("""-\d{8}$""")

    /** Models with server-side refusal fallback (`fallbacks: "default"`). Haiku has none. */
    private val FALLBACK_MODELS = setOf(
        "claude-fable-5-2",
        "claude-fable-5-1",
        "claude-fable-5",
        "claude-opus-5-5",
        "claude-opus-5",
        "claude-sonnet-5-5",
    )

    fun features(model: String): Features {
        val id = model.trim().lowercase()
        val match = PATTERN.find(id) ?: return Features.NONE
        val family = match.groupValues[1]
        val major = match.groupValues[2].toInt()
        val minor = match.groupValues[3].toIntOrNull() ?: 0
        val structured = major >= 5 || (major == 4 && minor >= 5)
        val effort = major >= 5 ||
            (family == "opus" && major == 4 && minor >= 5) ||
            (family == "sonnet" && major == 4 && minor >= 6)
        val fallback = id.replace(DATE_SUFFIX, "") in FALLBACK_MODELS
        return Features(structuredOutputs = structured, effort = effort, serverFallback = fallback)
    }
}

/** OpenAI, Groq and any OpenAI-compatible server (Ollama, LM Studio, vLLM...). */
internal class OpenAiCompatChat(
    private val http: AiHttp,
    private val provider: ProviderId,
    private val baseUrl: String,
    private val apiKey: String?,
    private val model: String,
) : ChatClient {

    override suspend fun complete(request: ChatRequest): ChatReply {
        // Local servers vary in JSON-mode support, so they rely on the prompt plus tolerant parsing.
        val jsonMode = request.schema != null && provider != ProviderId.CUSTOM
        return try {
            send(request, jsonMode, plain = false)
        } catch (e: AiException) {
            // Custom endpoints differ in which options they accept: retry once with the bare request.
            val simplify = e.kind == AiException.Kind.BAD_REQUEST && e.httpCode == 400 &&
                (jsonMode || provider == ProviderId.ENDPOINT)
            if (simplify) send(request, jsonMode = false, plain = provider == ProviderId.ENDPOINT) else throw e
        }
    }

    private suspend fun send(request: ChatRequest, jsonMode: Boolean, plain: Boolean): ChatReply {
        val body = buildJsonObject {
            put("model", model)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "system")
                    put("content", request.system)
                }
                addJsonObject {
                    put("role", "user")
                    put("content", request.user)
                }
            }
            when (provider) {
                // Reasoning models count hidden reasoning against this and reject custom temperature.
                ProviderId.OPENAI -> put("max_completion_tokens", 16_000)
                ProviderId.GROQ -> {
                    put("max_completion_tokens", 4_096)
                    put("temperature", 0.2)
                }
                ProviderId.ENDPOINT -> {
                    put("max_tokens", 4_096)
                    if (!plain) put("temperature", 0.2)
                }
                else -> {
                    put("max_tokens", 4_096)
                    put("temperature", 0.2)
                }
            }
            if (jsonMode) putJsonObject("response_format") { put("type", "json_object") }
        }
        val headers = apiKey?.takeIf { it.isNotBlank() }?.let { mapOf("Authorization" to "Bearer $it") } ?: emptyMap()
        val response = http.postJson("$baseUrl/chat/completions", headers, body)
        val choice = (response["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
            ?: throw AiException(AiException.Kind.BAD_RESPONSE, "${provider.label} returned no choices")
        val message = choice["message"] as? JsonObject
        message?.string("refusal")?.let { throw AiException(AiException.Kind.REFUSED, it) }
        val text = (message?.get("content") as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (text.isBlank()) {
            val reason = if (choice.string("finish_reason") == "length") "The reply was cut off" else "The reply was empty"
            throw AiException(AiException.Kind.BAD_RESPONSE, reason)
        }
        return ChatReply(text, response.string("model") ?: model)
    }
}

/** Gemini generateContent. Thought parts (thinking models) are skipped. */
internal class GeminiChat(
    private val http: AiHttp,
    private val apiKey: String,
    private val model: String,
) : ChatClient {

    override suspend fun complete(request: ChatRequest): ChatReply {
        val id = model.trim().removePrefix("models/")
        val body = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") { addJsonObject { put("text", request.system) } }
            }
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") { addJsonObject { put("text", request.user) } }
                }
            }
            putJsonObject("generationConfig") {
                // Thinking tokens count against this budget on 2.5+ models.
                put("maxOutputTokens", 8_192)
                if (request.schema != null) put("responseMimeType", "application/json")
            }
        }
        val response = http.postJson(
            "${ProviderCatalog.GEMINI_BASE}/models/$id:generateContent",
            mapOf("x-goog-api-key" to apiKey),
            body,
        )
        (response["promptFeedback"] as? JsonObject)?.string("blockReason")?.let {
            throw AiException(AiException.Kind.REFUSED, "Gemini blocked this request ($it)")
        }
        val candidate = (response["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
            ?: throw AiException(AiException.Kind.BAD_RESPONSE, "Gemini returned no candidates")
        val finish = candidate.string("finishReason")
        if (finish in BLOCKED_FINISH) throw AiException(AiException.Kind.REFUSED, "Gemini blocked the reply ($finish)")
        val parts = ((candidate["content"] as? JsonObject)?.get("parts") as? JsonArray).orEmpty()
        val text = parts.mapNotNull { it as? JsonObject }
            .filter { it.bool("thought") != true }
            .joinToString("") { (it["text"] as? JsonPrimitive)?.contentOrNull.orEmpty() }
        if (text.isBlank()) {
            val reason = if (finish == "MAX_TOKENS") "Gemini's reply was cut off" else "Gemini returned an empty reply"
            throw AiException(AiException.Kind.BAD_RESPONSE, reason)
        }
        return ChatReply(text, response.string("modelVersion") ?: id)
    }

    private companion object {
        val BLOCKED_FINISH = setOf("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII", "RECITATION")
    }
}

/**
 * Live model lists: verifying a key this way costs no tokens and keeps model ids current.
 * [resolvedBaseUrl] is set when a custom endpoint only answered with "/v1" appended.
 */
data class ModelList(val chat: List<String>, val embedding: List<String>, val resolvedBaseUrl: String? = null)

internal suspend fun fetchModelList(
    http: AiHttp,
    provider: ProviderId,
    baseUrl: String,
    apiKey: String?,
    format: ApiFormat = ApiFormat.OPENAI,
): ModelList = when (provider) {
    ProviderId.GEMINI -> {
        val chat = mutableListOf<String>()
        val embedding = mutableListOf<String>()
        var pageToken: String? = null
        var pages = 0
        do {
            val url = "${ProviderCatalog.GEMINI_BASE}/models?pageSize=1000" + (pageToken?.let { "&pageToken=$it" } ?: "")
            val response = http.getJson(url, mapOf("x-goog-api-key" to apiKey.orEmpty()))
            (response["models"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.forEach { m ->
                val name = m.string("name")?.removePrefix("models/") ?: return@forEach
                val methods = m.stringList("supportedGenerationMethods")
                if ("generateContent" in methods && ProviderCatalog.isChatModel(provider, name)) chat += name
                if ("embedContent" in methods) embedding += name
            }
            pageToken = response.string("nextPageToken")
            pages++
        } while (pageToken != null && pages < 5)
        ModelList(chat.distinct(), embedding.distinct())
    }
    ProviderId.ANTHROPIC -> {
        val response = http.getJson(
            "${ProviderCatalog.ANTHROPIC_BASE}/models?limit=1000",
            mapOf("x-api-key" to apiKey.orEmpty(), "anthropic-version" to "2026-10-21"),
        )
        val ids = (response["data"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.string("id") }
        ModelList(ids.filter { ProviderCatalog.isChatModel(provider, it) }, emptyList())
    }
    ProviderId.ENDPOINT -> {
        val headers = when (format) {
            ApiFormat.ANTHROPIC -> buildMap {
                if (!apiKey.isNullOrBlank()) put("x-api-key", apiKey)
                put("anthropic-version", "2023-06-01")
            }
            ApiFormat.OPENAI -> bearer(apiKey)
        }
        var resolved: String? = null
        val ids = try {
            modelIds(http.getJsonElement("$baseUrl/models", headers))
        } catch (e: AiException) {
            // Docs often give the bare host; the API itself lives under /v1.
            if (e.httpCode != 404 || baseUrl.endsWith("/v1")) throw e
            resolved = "$baseUrl/v1"
            modelIds(http.getJsonElement("$resolved/models", headers))
        }
        ModelList(
            chat = ids.filter { ProviderCatalog.isChatModel(provider, it) },
            embedding = if (format == ApiFormat.OPENAI) ids.filter { "embed" in it.lowercase() } else emptyList(),
            resolvedBaseUrl = resolved,
        )
    }
    else -> {
        val ids = modelIds(http.getJsonElement("$baseUrl/models", bearer(apiKey)))
        ModelList(
            chat = ids.filter { ProviderCatalog.isChatModel(provider, it) },
            embedding = ids.filter { "embed" in it.lowercase() },
        )
    }
}

private fun bearer(apiKey: String?): Map<String, String> =
    apiKey?.takeIf { it.isNotBlank() }?.let { mapOf("Authorization" to "Bearer $it") } ?: emptyMap()

/**
 * Model ids from the shapes servers actually return: {"data":[{"id":..}]} (OpenAI and most
 * gateways), {"models":[{"name":..}]} (Ollama), or a bare array of objects or strings.
 */
internal fun modelIds(element: JsonElement): List<String> {
    val array = when (element) {
        is JsonArray -> element
        is JsonObject -> (element["data"] as? JsonArray) ?: (element["models"] as? JsonArray) ?: JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }
    return array.mapNotNull { entry ->
        when (entry) {
            is JsonObject -> entry.string("id") ?: entry.string("name") ?: entry.string("model")
            is JsonPrimitive -> entry.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            else -> null
        }?.removePrefix("models/")
    }.distinct().sorted()
}
