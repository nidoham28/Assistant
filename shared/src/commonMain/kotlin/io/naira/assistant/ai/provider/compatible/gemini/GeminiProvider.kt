package io.naira.assistant.ai.provider.compatible.gemini

import io.naira.assistant.ai.core.AiProvider
import io.naira.assistant.ai.provider.compatible.openai.OpenAiCompatibleProvider

/**
 * Google Gemini via its OpenAI-compatible endpoint
 * (`https://generativelanguage.googleapis.com/v1beta/openai`).
 */
class GeminiProvider : AiProvider by OpenAiCompatibleProvider(
    id = ID,
    displayName = "Google Gemini",
    defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
    defaultModel = "gemini-2.5-flash",
    apiKeyPlaceholder = "AIza…",
    defaultModels = listOf(
        "gemini-2.5-flash",
        "gemini-2.5-pro",
        "gemini-2.5-flash-lite",
        "gemini-3.8-flash",
        "gemini-4-neon",
        "gemini-4-carbon",
        "gemini-4-hydrogen",
    ),
    codecFactory = { GeminiCodec(providerId = ID) },
) {
    companion object {
        const val ID = "gemini"
    }
}
