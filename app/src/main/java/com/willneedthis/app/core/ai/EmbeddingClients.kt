package com.willneedthis.app.core.ai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal interface EmbeddingClient {
    /** One vector per input, in order. [isQuery] selects retrieval-query vs document encoding. */
    suspend fun embed(texts: List<String>, isQuery: Boolean): List<FloatArray>
}

internal class GeminiEmbeddings(
    private val http: AiHttp,
    private val apiKey: String,
    private val model: String,
) : EmbeddingClient {

    override suspend fun embed(texts: List<String>, isQuery: Boolean): List<FloatArray> {
        val id = model.trim().removePrefix("models/")
        return texts.chunked(BATCH).flatMap { chunk ->
            val body = buildJsonObject {
                putJsonArray("requests") {
                    chunk.forEach { text ->
                        addJsonObject {
                            put("model", "models/$id")
                            putJsonObject("content") {
                                putJsonArray("parts") { addJsonObject { put("text", text.take(MAX_CHARS)) } }
                            }
                            put("taskType", if (isQuery) "RETRIEVAL_QUERY" else "RETRIEVAL_DOCUMENT")
                            put("outputDimensionality", DIMENSIONS)
                        }
                    }
                }
            }
            val response = http.postJson(
                "${ProviderCatalog.GEMINI_BASE}/models/$id:batchEmbedContents",
                mapOf("x-goog-api-key" to apiKey),
                body,
            )
            val embeddings = (response["embeddings"] as? JsonArray).orEmpty()
            if (embeddings.size != chunk.size) {
                throw AiException(AiException.Kind.BAD_RESPONSE, "Gemini returned ${embeddings.size} of ${chunk.size} embeddings")
            }
            embeddings.map { element -> ((element as JsonObject)["values"] as JsonArray).toFloatArray() }
        }
    }

    private companion object {
        const val BATCH = 50
        const val DIMENSIONS = 768
        const val MAX_CHARS = 6_000
    }
}

internal class OpenAiCompatEmbeddings(
    private val http: AiHttp,
    private val provider: ProviderId,
    private val baseUrl: String,
    private val apiKey: String?,
    private val model: String,
) : EmbeddingClient {

    override suspend fun embed(texts: List<String>, isQuery: Boolean): List<FloatArray> =
        texts.chunked(BATCH).flatMap { chunk ->
            val body = buildJsonObject {
                put("model", model)
                putJsonArray("input") { chunk.forEach { add(JsonPrimitive(it.take(MAX_CHARS))) } }
                // text-embedding-3 can shorten vectors natively; keeps storage and scoring small.
                if (provider == ProviderId.OPENAI && model.startsWith("text-embedding-3")) put("dimensions", DIMENSIONS)
            }
            val headers = apiKey?.takeIf { it.isNotBlank() }?.let { mapOf("Authorization" to "Bearer $it") } ?: emptyMap()
            val response = http.postJson("$baseUrl/embeddings", headers, body)
            val data = (response["data"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            if (data.size != chunk.size) {
                throw AiException(AiException.Kind.BAD_RESPONSE, "${provider.label} returned ${data.size} of ${chunk.size} embeddings")
            }
            data.sortedBy { (it["index"] as? JsonPrimitive)?.intOrNull ?: 0 }
                .map { (it["embedding"] as JsonArray).toFloatArray() }
        }

    private companion object {
        const val BATCH = 64
        const val DIMENSIONS = 768
        const val MAX_CHARS = 6_000
    }
}

private fun JsonArray.toFloatArray(): FloatArray = FloatArray(size) { i -> (this[i] as JsonPrimitive).float }
