package com.willneedthis.app.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** JSON-over-HTTP shared by every provider adapter, with uniform error mapping. */
internal class AiHttp(private val http: OkHttpClient, private val json: Json) {

    suspend fun postJson(url: String, headers: Map<String, String>, body: JsonObject): JsonObject {
        val request = Request.Builder()
            .url(url)
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .post(json.encodeToString(JsonObject.serializer(), body).toRequestBody(JSON_MEDIA))
            .build()
        return execute(request)
    }

    suspend fun getJson(url: String, headers: Map<String, String>): JsonObject =
        getJsonElement(url, headers) as? JsonObject
            ?: throw AiException(AiException.Kind.BAD_RESPONSE, "The provider returned an unreadable response")

    /** Like [getJson], but some servers answer with a bare JSON array (e.g. model lists). */
    suspend fun getJsonElement(url: String, headers: Map<String, String>): JsonElement {
        val request = Request.Builder()
            .url(url)
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .get()
            .build()
        return executeElement(request)
    }

    private suspend fun execute(request: Request): JsonObject =
        executeElement(request) as? JsonObject
            ?: throw AiException(AiException.Kind.BAD_RESPONSE, "The provider returned an unreadable response")

    private suspend fun executeElement(request: Request): JsonElement {
        val (code, text) = try {
            val response = http.newCall(request).await()
            withContext(Dispatchers.IO) { response.use { it.code to it.body?.string().orEmpty() } }
        } catch (e: IOException) {
            throw AiException(AiException.Kind.NETWORK, e.message ?: "Network error", e)
        } catch (e: IllegalArgumentException) {
            throw AiException(AiException.Kind.BAD_REQUEST, "Invalid server address", e)
        }
        if (code !in 200..299) throw AiException.forHttp(code, errorMessage(text))
        return runCatching { json.parseToJsonElement(text) }.getOrElse {
            // A web page instead of JSON usually means the base URL points at a website, not the API.
            val hint = if (text.trimStart().startsWith("<")) "That address returned a web page, not an API response. Check the base URL." else null
            throw AiException(AiException.Kind.BAD_RESPONSE, hint ?: "The provider returned an unreadable response")
        }
    }

    /** OpenAI, Anthropic and Gemini all nest a human message under error.message. */
    private fun errorMessage(body: String): String? {
        val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return body.take(200).ifBlank { null }
        val error = obj["error"]
        return when (error) {
            is JsonObject -> error.string("message")
            else -> obj.string("message") ?: obj.string("error")
        }
    }

    private companion object {
        val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}

/** Cancellable bridge from OkHttp's async API, so leaving a screen aborts the request. */
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (continuation.isActive) continuation.resume(response) else response.close()
        }
    })
}
