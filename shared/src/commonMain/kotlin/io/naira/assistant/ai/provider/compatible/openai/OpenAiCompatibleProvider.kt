package io.naira.assistant.ai.provider.compatible.openai

import io.ktor.http.HttpHeaders
import io.naira.assistant.ai.core.AiClient
import io.naira.assistant.ai.core.AiClientConfig
import io.naira.assistant.ai.core.AiCodec
import io.naira.assistant.ai.core.AiProvider

/**
 * Reusable base for providers that speak the OpenAI Chat Completions protocol. Subclasses only
 * supply metadata, endpoint paths, headers, and (optionally) a custom [AiCodec].
 */
open class OpenAiCompatibleProvider(
    override val id: String,
    override val displayName: String,
    override val defaultBaseUrl: String,
    override val defaultModel: String,
    override val apiKeyPlaceholder: String = "API key",
    override val defaultModels: List<String> = listOf(defaultModel),
    private val codecFactory: () -> AiCodec = { OpenAiCompatibleCodec(id) },
    private val chatPath: String = "chat/completions",
    private val modelsPath: String = "models",
    private val extraHeaders: Map<String, String> = emptyMap(),
    private val authHeaderName: String = HttpHeaders.Authorization,
    private val authHeaderPrefix: String = "Bearer ",
    private val knownEndpointSuffixes: List<String> = listOf("chat/completions", "models"),
    private val clientFactory: (AiClientConfig, AiCodec) -> AiClient = { config, codec ->
        OpenAiCompatibleClient(
            providerId = id,
            apiKey = config.apiKey,
            baseUrl = config.baseUrl.ifBlank { defaultBaseUrl },
            codec = codec,
            chatPath = chatPath,
            modelsPath = modelsPath,
            extraHeaders = extraHeaders,
            authHeaderName = authHeaderName,
            authHeaderPrefix = authHeaderPrefix,
            knownEndpointSuffixes = knownEndpointSuffixes,
        )
    },
) : AiProvider {

    override fun createClient(config: AiClientConfig): AiClient =
        clientFactory(config, codecFactory())
}
