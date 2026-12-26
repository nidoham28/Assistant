package io.naira.assistant.ai.provider.compatible.openai

import io.naira.assistant.ai.core.AiProvider

/**
 * Native OpenAI Chat Completions provider. Uses `max_completion_tokens` (the current OpenAI field)
 * while all other OpenAI-compatible providers keep the widely supported `max_tokens`.
 */
class OpenAiProvider : AiProvider by OpenAiCompatibleProvider(
    id = ID,
    displayName = "OpenAI",
    defaultBaseUrl = "https://api.openai.com/v1",
    defaultModel = "gpt-4o-mini",
    apiKeyPlaceholder = "sk-…",
    defaultModels = listOf(
        "gpt-4o-mini",
        "gpt-4o",
        "gpt-4.1",
        "gpt-4.1-mini",
        "o3-mini",
        "o4-mini",
    ),
    codecFactory = { OpenAiCompatibleCodec(providerId = ID, maxTokensField = "max_completion_tokens") },
) {
    companion object {
        const val ID = "openai"
    }
}
