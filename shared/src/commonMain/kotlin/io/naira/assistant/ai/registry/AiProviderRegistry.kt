package io.naira.assistant.ai.registry

import io.naira.assistant.ai.core.AiProvider
import io.naira.assistant.ai.provider.compatible.gemini.GeminiProvider
import io.naira.assistant.ai.provider.compatible.openai.OpenAiProvider
import io.naira.assistant.ai.provider.compatible.openrouter.OpenRouterProvider
import io.naira.assistant.ai.provider.providers.grok.GrokProvider
import io.naira.assistant.ai.provider.providers.groq.GroqProvider
import io.naira.assistant.ai.provider.providers.meta.MetaProvider
import io.naira.assistant.ai.provider.providers.tokensbd.TokensBdProvider

/**
 * Single source of truth for all supported AI providers.
 */
class AiProviderRegistry(
    providers: List<AiProvider> = defaultProviders,
) {
    private val byId: Map<String, AiProvider> = providers.associateBy { it.id }

    val all: List<AiProvider> = providers

    val default: AiProvider = byId[DEFAULT_PROVIDER_ID] ?: providers.first()

    fun find(id: String?): AiProvider? = id?.let { byId[it] }

    fun get(id: String?): AiProvider = find(id) ?: default

    fun require(id: String): AiProvider =
        byId[id] ?: error("Unknown AI provider: $id")

    companion object {
        const val DEFAULT_PROVIDER_ID = OpenAiProvider.ID

        val defaultProviders: List<AiProvider> = listOf(
            OpenAiProvider(),
            GeminiProvider(),
            OpenRouterProvider(),
            GrokProvider(),
            GroqProvider(),
            MetaProvider(),
            TokensBdProvider(),
        )
    }
}
