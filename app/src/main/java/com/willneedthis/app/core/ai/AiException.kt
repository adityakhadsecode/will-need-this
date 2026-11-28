package com.willneedthis.app.core.ai

/** Every AI failure surfaces as one of these, so callers can decide between retry and give up. */
class AiException(
    val kind: Kind,
    message: String,
    cause: Throwable? = null,
    val httpCode: Int? = null,
) : Exception(message, cause) {

    enum class Kind {
        /** No provider chosen, or its key is missing. */
        NOT_CONFIGURED,
        AUTH,
        RATE_LIMIT,
        NETWORK,
        SERVER,
        BAD_REQUEST,
        /** The model declined the request. */
        REFUSED,
        /** The reply couldn't be understood (not JSON, empty, cut off). */
        BAD_RESPONSE,
    }

    /** Worth trying again later without the user changing anything. */
    val retryable: Boolean get() = kind == Kind.RATE_LIMIT || kind == Kind.NETWORK || kind == Kind.SERVER

    /** Short, specific text for the UI. */
    val userMessage: String
        get() = when (kind) {
            Kind.NOT_CONFIGURED -> "Add an AI provider in Settings to organize automatically."
            Kind.AUTH -> "Your API key was rejected. Check it in Settings."
            Kind.RATE_LIMIT -> "The AI provider is rate limiting requests. It'll retry shortly."
            Kind.NETWORK -> "No connection to the AI provider. It'll retry when you're online."
            Kind.SERVER -> "The AI provider had a problem. It'll retry shortly."
            Kind.BAD_REQUEST -> message ?: "The AI provider rejected the request."
            Kind.REFUSED -> "The model declined to process this item."
            Kind.BAD_RESPONSE -> "The model's reply couldn't be read."
        }

    companion object {
        fun forHttp(code: Int, providerMessage: String?): AiException {
            val detail = providerMessage?.take(300)
            return when {
                code == 401 || code == 403 -> AiException(Kind.AUTH, detail ?: "Unauthorized", httpCode = code)
                code == 429 -> AiException(Kind.RATE_LIMIT, detail ?: "Rate limited", httpCode = code)
                code == 408 || code == 409 || code >= 500 ->
                    AiException(Kind.SERVER, detail ?: "Server error $code", httpCode = code)
                code == 404 -> AiException(Kind.BAD_REQUEST, detail ?: "Model or endpoint not found", httpCode = code)
                else -> AiException(Kind.BAD_REQUEST, detail ?: "Request rejected ($code)", httpCode = code)
            }
        }
    }
}
