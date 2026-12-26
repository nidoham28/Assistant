package io.naira.assistant.ai.provider.providers.groq

import io.naira.assistant.ai.core.AiProvider
import io.naira.assistant.ai.provider.compatible.openai.OpenAiCompatibleProvider

/**
 * Groq Cloud (`https://api.groq.com/openai/v1`), OpenAI Chat Completions compatible.
 */
class GroqProvider : AiProvider by OpenAiCompatibleProvider(
    id = ID,
    displayName = "Groq",
    defaultBaseUrl = "https://api.groq.com/openai/v1",
    defaultModel = "llama-3.3-70b-versatile",
    apiKeyPlaceholder = "gsk_…",
    defaultModels = listOf(
        "llama-3.3-70b-versatile",
        "llama-3.1-8b-instant",
        "openai/gpt-oss-120b",
        "openai/gpt-oss-20b",
        "meta-llama/llama-4-maverick-17b-128e-instruct",
        "meta-llama/llama-4-scout-17b-16e-instruct",
    ),
) {
    companion object {
        const val ID = "groq"
    }
}
