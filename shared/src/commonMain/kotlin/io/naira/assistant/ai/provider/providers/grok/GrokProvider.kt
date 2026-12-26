package io.naira.assistant.ai.provider.providers.grok

import io.naira.assistant.ai.core.AiProvider
import io.naira.assistant.ai.provider.compatible.openai.OpenAiCompatibleProvider

/**
 * xAI Grok API (`https://api.x.ai/v1`), OpenAI Chat Completions compatible.
 */
class GrokProvider : AiProvider by OpenAiCompatibleProvider(
    id = ID,
    displayName = "Grok (xAI)",
    defaultBaseUrl = "https://api.x.ai/v1",
    defaultModel = "grok-4.7",
    apiKeyPlaceholder = "xai-…",
    defaultModels = listOf(
        "grok-4.7",
        "grok-4.6",
        "grok-4.5",
        "grok-4.3",
        "grok-4.20",
    ),
) {
    companion object {
        const val ID = "grok"
    }
}
