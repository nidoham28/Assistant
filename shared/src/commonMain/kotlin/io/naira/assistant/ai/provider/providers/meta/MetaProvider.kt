package io.naira.assistant.ai.provider.providers.meta

import io.naira.assistant.ai.core.AiProvider
import io.naira.assistant.ai.provider.compatible.openai.OpenAiCompatibleProvider

/**
 * Meta Llama API (`https://api.llama.com/v1`) with [MetaCodec] for its native response and
 * streaming event shapes.
 */
class MetaProvider : AiProvider by OpenAiCompatibleProvider(
    id = ID,
    displayName = "Meta Llama",
    defaultBaseUrl = "https://api.llama.com/v1",
    defaultModel = "Llama-4-Maverick-17B-128E-Instruct-FP8",
    apiKeyPlaceholder = "LLAMA_API_KEY",
    defaultModels = listOf(
        "Llama-4-Maverick-17B-128E-Instruct-FP8",
        "Llama-4-Scout-17B-16E-Instruct-FP8",
        "Llama-3.3-70B-Instruct",
        "Llama-3.3-8B-Instruct",
    ),
    codecFactory = { MetaCodec(providerId = ID) },
) {
    companion object {
        const val ID = "meta"
    }
}
