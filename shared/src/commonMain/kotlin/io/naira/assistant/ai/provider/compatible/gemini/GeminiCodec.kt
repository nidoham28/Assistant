package io.naira.assistant.ai.provider.compatible.gemini

import io.naira.assistant.ai.core.AiCodec
import io.naira.assistant.ai.core.AiModelInfo
import io.naira.assistant.ai.provider.compatible.openai.OpenAiCompatibleCodec
import kotlinx.serialization.json.JsonElement

/**
 * Gemini's OpenAI-compatible endpoint returns Gemini model IDs prefixed with `models/`.
 * Chat requests expect the bare ID, so we strip the prefix in the model catalog.
 */
class GeminiCodec(
    providerId: String = GeminiProvider.ID,
) : OpenAiCompatibleCodec(providerId = providerId) {

    override fun decodeModels(json: JsonElement): List<AiModelInfo> =
        super.decodeModels(json).map { model ->
            val normalizedId = model.id.removePrefix("models/")
            if (normalizedId == model.id) {
                model
            } else {
                model.copy(id = normalizedId, name = model.name.removePrefix("models/"))
            }
        }
}

internal fun geminiCodec(): AiCodec = GeminiCodec()
