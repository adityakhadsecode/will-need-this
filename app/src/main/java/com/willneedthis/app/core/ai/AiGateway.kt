package com.willneedthis.app.core.ai

import com.willneedthis.app.core.security.SecretStore
import com.willneedthis.app.core.settings.AppSettings
import com.willneedthis.app.core.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The single door to every AI provider. Reads the chosen provider, model and key at call
 * time, so changing them in Settings takes effect on the next request.
 */
@Singleton
class AiGateway @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val secrets: SecretStore,
    http: OkHttpClient,
    private val json: Json,
) {
    private val aiHttp = AiHttp(http, json)

    data class ChatTarget(
        val provider: ProviderId,
        val model: String,
        internal val apiKey: String?,
        internal val baseUrl: String,
    ) {
        val label: String get() = "${provider.label} · $model"
    }

    data class EmbeddingTarget(
        val provider: ProviderId,
        val model: String,
        internal val apiKey: String?,
        internal val baseUrl: String,
    ) {
        /** Stored with every vector; vectors from different models are never compared. */
        val modelKey: String get() = "${provider.name}:$model"
    }

    /** The active chat provider, or null when none is ready (not chosen, or key missing). */
    val chatTargetFlow: Flow<ChatTarget?> = combine(settingsRepository.settings, secrets.version) { s, _ -> resolveChat(s) }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()

    val embeddingTargetFlow: Flow<EmbeddingTarget?> =
        combine(settingsRepository.settings, secrets.version) { s, _ -> resolveEmbedding(s) }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    suspend fun chatTarget(): ChatTarget? = resolveChat(settingsRepository.current())

    suspend fun embeddingTarget(): EmbeddingTarget? = resolveEmbedding(settingsRepository.current())

    fun hasKey(provider: ProviderId): Boolean = secrets.has(provider.secretName)

    suspend fun organize(input: OrganizeInput): OrganizeResult {
        val target = chatTarget() ?: throw notConfigured()
        val reply = chatClient(target).complete(
            ChatRequest(
                system = Prompts.ORGANIZE_SYSTEM,
                user = Prompts.organizeUser(input),
                schema = Prompts.ORGANIZE_SCHEMA,
                depth = Depth.LIGHT,
            ),
        )
        val obj = JsonExtract.objectFrom(reply.text, json)
        return Prompts.parseOrganize(obj, input, "${target.provider.label} · ${reply.model}")
    }

    suspend fun ask(
        question: String,
        candidates: List<AskCandidate>,
        history: List<AskTurn> = emptyList(),
        today: LocalDate = LocalDate.now(),
    ): AskResult {
        val target = chatTarget() ?: throw notConfigured()
        val reply = chatClient(target).complete(
            ChatRequest(
                system = Prompts.ASK_SYSTEM,
                user = Prompts.askUser(question, candidates, history, today),
                schema = Prompts.ASK_SCHEMA,
                depth = Depth.STANDARD,
            ),
        )
        val obj = JsonExtract.objectFrom(reply.text, json)
        return Prompts.parseAsk(obj, candidates, "${target.provider.label} · ${reply.model}")
    }

    suspend fun embed(target: EmbeddingTarget, texts: List<String>, isQuery: Boolean): List<FloatArray> {
        if (texts.isEmpty()) return emptyList()
        val client: EmbeddingClient = when (target.provider) {
            ProviderId.GEMINI -> GeminiEmbeddings(aiHttp, target.apiKey.orEmpty(), target.model)
            ProviderId.OPENAI, ProviderId.CUSTOM ->
                OpenAiCompatEmbeddings(aiHttp, target.provider, target.baseUrl, target.apiKey, target.model)
            ProviderId.ANTHROPIC, ProviderId.GROQ ->
                throw AiException(AiException.Kind.NOT_CONFIGURED, "${target.provider.label} has no embedding models")
        }
        return client.embed(texts, isQuery)
    }

    /**
     * Checks a key by listing the provider's models: no tokens spent, and the result
     * doubles as an up-to-date model picker. Throws [AiException] when the key is rejected.
     */
    suspend fun verify(provider: ProviderId, apiKey: String?, customBaseUrl: String): ModelList {
        if (provider.requiresKey && apiKey.isNullOrBlank()) {
            throw AiException(AiException.Kind.NOT_CONFIGURED, "Enter an API key first")
        }
        return fetchModelList(aiHttp, provider, ProviderCatalog.baseUrl(provider, customBaseUrl), apiKey?.trim())
    }

    private fun chatClient(target: ChatTarget): ChatClient = when (target.provider) {
        ProviderId.GEMINI -> GeminiChat(aiHttp, target.apiKey.orEmpty(), target.model)
        ProviderId.ANTHROPIC -> AnthropicChat(aiHttp, target.apiKey.orEmpty(), target.model)
        ProviderId.OPENAI, ProviderId.GROQ, ProviderId.CUSTOM ->
            OpenAiCompatChat(aiHttp, target.provider, target.baseUrl, target.apiKey, target.model)
    }

    private fun resolveChat(s: AppSettings): ChatTarget? {
        val provider = s.provider ?: return null
        val key = secrets.get(provider.secretName)
        if (provider.requiresKey && key.isNullOrBlank()) return null
        return ChatTarget(provider, s.modelFor(provider), key, ProviderCatalog.baseUrl(provider, s.customBaseUrl))
    }

    private fun resolveEmbedding(s: AppSettings): EmbeddingTarget? {
        fun targetFor(provider: ProviderId, model: String?): EmbeddingTarget? {
            if (!provider.supportsEmbeddings) return null
            val key = secrets.get(provider.secretName)
            if (provider.requiresKey && key.isNullOrBlank()) return null
            val resolvedModel = model?.takeIf { it.isNotBlank() } ?: ProviderCatalog.defaultEmbeddingModel(provider) ?: return null
            return EmbeddingTarget(provider, resolvedModel, key, ProviderCatalog.baseUrl(provider, s.customBaseUrl))
        }
        return when (val choice = s.embeddingChoice) {
            AppSettings.EMBEDDING_OFF -> null
            AppSettings.EMBEDDING_AUTO -> {
                // The chat provider when it can embed; otherwise any cloud key that can.
                val order = listOfNotNull(s.provider, ProviderId.GEMINI, ProviderId.OPENAI).distinct()
                order.firstNotNullOfOrNull { provider ->
                    if (provider == ProviderId.CUSTOM && s.provider != ProviderId.CUSTOM) null else targetFor(provider, null)
                }
            }
            else -> {
                val name = choice.substringBefore('|')
                val model = choice.substringAfter('|', "").ifBlank { null }
                ProviderId.entries.firstOrNull { it.name == name }?.let { targetFor(it, model) }
            }
        }
    }

    private fun notConfigured() = AiException(AiException.Kind.NOT_CONFIGURED, "No AI provider is set up")
}
