package io.naira.assistant.app

import io.naira.assistant.ai.agent.ChatAgent
import io.naira.assistant.ai.agent.ProviderChatAgent
import io.naira.assistant.ai.core.AiClientConfig
import io.naira.assistant.ai.core.AiProviderConfig
import io.naira.assistant.ai.registry.AiProviderRegistry
import io.naira.assistant.data.local.UserSettings
import io.naira.assistant.features.chat.data.ChatRepository
import io.naira.assistant.features.chat.data.InMemoryChatRepository

/**
 * Manual dependency container owned by the app root.
 */
class AppContainer(
    val userSettings: UserSettings? = null,
    val chatRepository: ChatRepository = InMemoryChatRepository(),
    val aiProviders: AiProviderRegistry = AiProviderRegistry(),
    private val chatAgentFactory: ((AiProviderConfig) -> ChatAgent)? = null,
) {
    /**
     * Resolves the persisted configuration for [providerId] (defaults to the active provider),
     * falling back to the provider's defaults for model and base URL.
     */
    fun providerConfig(providerId: String? = null): AiProviderConfig {
        val provider = aiProviders.get(providerId ?: userSettings?.aiProviderId)
        return AiProviderConfig(
            providerId = provider.id,
            apiKey = userSettings?.apiKeyFor(provider.id).orEmpty(),
            model = userSettings?.modelFor(provider.id).orEmpty().ifBlank { provider.defaultModel },
            baseUrl = userSettings?.baseUrlFor(provider.id).orEmpty().ifBlank { provider.defaultBaseUrl },
            providerName = provider.displayName,
        )
    }

    fun createChatAgent(config: AiProviderConfig = providerConfig()): ChatAgent {
        val factory = chatAgentFactory
        if (factory != null) return factory(config)
        return ProviderChatAgent(
            provider = aiProviders.get(config.providerId),
            config = AiClientConfig(
                apiKey = config.apiKey,
                baseUrl = config.baseUrl,
                model = config.model,
            ),
        )
    }

    /** Saves the selected provider configuration back to user settings. */
    fun saveProviderConfig(config: AiProviderConfig) {
        val settings = userSettings ?: return
        settings.aiProviderId = config.providerId
        settings.setApiKeyFor(config.providerId, config.apiKey.trim())
        settings.setModelFor(config.providerId, config.model.trim())
        settings.setBaseUrlFor(config.providerId, config.baseUrl.trim())
    }
}
