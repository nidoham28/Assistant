package io.naira.assistant.ai.provider.providers.tokensbd

import io.naira.assistant.ai.core.AiProvider
import io.naira.assistant.ai.provider.compatible.openai.OpenAiCompatibleProvider

/**
 * tokens.bd gateway (`https://tokens.bd/v1`), an OpenAI-compatible multi-model gateway.
 * The `auto` model alias lets the gateway route to a suitable model from the user's plan.
 */
class TokensBdProvider : AiProvider by OpenAiCompatibleProvider(
    id = ID,
    displayName = "TokensBD",
    defaultBaseUrl = "https://tokens.bd/v1",
    defaultModel = "auto",
    apiKeyPlaceholder = "tokens.bd API key",
    defaultModels = listOf(
        "auto",
        "anthropic/claude-sonnet-5.5",
        "openai/gpt-5.6-luna",
        "google/gemini-3.8-flash",
        "deepseek/deepseek-v4.1-flash-1214",
        "x-ai/grok-4.7",
    ),
) {
    companion object {
        const val ID = "tokensbd"
    }
}
