package com.willneedthis.app.core.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * Pulls the first JSON object out of a model reply. Models without a strict JSON mode
 * wrap answers in code fences or chatter, so this tolerates both.
 */
object JsonExtract {

    fun objectFrom(text: String, json: Json): JsonObject {
        val trimmed = text.trim().removePrefix("\uFEFF")
        parseObject(trimmed, json)?.let { return it }

        FENCE.find(trimmed)?.groupValues?.get(1)?.let { fenced ->
            parseObject(fenced.trim(), json)?.let { return it }
        }

        var start = trimmed.indexOf('{')
        while (start >= 0) {
            val end = matchingBrace(trimmed, start)
            if (end > start) {
                parseObject(trimmed.substring(start, end + 1), json)?.let { return it }
            }
            start = trimmed.indexOf('{', start + 1)
        }
        throw AiException(AiException.Kind.BAD_RESPONSE, "The model didn't reply with JSON")
    }

    private fun parseObject(candidate: String, json: Json): JsonObject? =
        runCatching { json.parseToJsonElement(candidate) as? JsonObject }.getOrNull()

    /** Index of the brace closing the one at [open], skipping braces inside strings. */
    internal fun matchingBrace(text: String, open: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in open until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private val FENCE = Regex("```(?:json|JSON)?\\s*([\\s\\S]*?)```")
}

/** Tolerant readers: models sometimes return numbers as strings, null for "", etc. */
internal fun JsonObject.string(key: String): String? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    val primitive = element as? JsonPrimitive ?: return null
    return primitive.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
}

internal fun JsonObject.bool(key: String): Boolean? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    return primitive.booleanOrNull ?: primitive.contentOrNull?.lowercase()?.let { it == "true" || it == "yes" }
}

internal fun JsonObject.stringList(key: String): List<String> = when (val element: JsonElement? = this[key]) {
    is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
    is JsonPrimitive -> element.contentOrNull.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    else -> emptyList()
}
