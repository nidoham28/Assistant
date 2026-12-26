package io.naira.assistant.ai.provider.compatible.openrouter

import io.naira.assistant.ai.core.AiProvider
import io.naira.assistant.ai.provider.compatible.openai.OpenAiCompatibleProvider

/**
 * OpenRouter aggregator (OpenAI-compatible API at `https://openrouter.ai/api/v1`).
 * OpenRouter recommends identifying the app via `HTTP-Referer` and `X-Title`.
 */
class OpenRouterProvider : AiProvider by OpenAiCompatibleProvider(
    id = ID,
    displayName = "OpenRouter",
    defaultBaseUrl = "https://openrouter.ai/api/v1",
    defaultModel = "openai/gpt-4o-mini",
    apiKeyPlaceholder = "sk-or-v1-…",
    defaultModels = listOf(
        "openai/gpt-4o-mini",
        "anthropic/claude-sonnet-5.6",
        "google/gemini-4-neon",
        "deepseek/deepseek-chat",
        "meta-llama/llama-3.3-70b-instruct",
    ),
    codecFactory = { OpenRouterCodec(providerId = ID) },
    extraHeaders = mapOf(
        "HTTP-Referer" to "https://naira-assistant.local",
        "X-Title" to "Naira Assistant",
    ),
) {
    companion object {
        const val ID = "openrouter"
    }
}
