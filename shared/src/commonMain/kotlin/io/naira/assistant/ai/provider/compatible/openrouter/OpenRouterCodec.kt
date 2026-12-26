package io.naira.assistant.ai.provider.compatible.openrouter

import io.naira.assistant.ai.core.AiModelInfo
import io.naira.assistant.ai.provider.compatible.openai.OpenAiCompatibleCodec
import io.naira.assistant.ai.util.array
import io.naira.assistant.ai.util.asStringOrNull
import io.naira.assistant.ai.util.boolean
import io.naira.assistant.ai.util.int
import io.naira.assistant.ai.util.long
import io.naira.assistant.ai.util.obj
import io.naira.assistant.ai.util.string
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * OpenRouter uses the OpenAI chat protocol and augments the model catalog with pricing,
 * supported parameters, and modality details. It also exposes reasoning text via `reasoning`
 * (handled by the shared codec).
 */
class OpenRouterCodec(
    providerId: String = OpenRouterProvider.ID,
) : OpenAiCompatibleCodec(providerId = providerId) {

    override fun decodeModels(json: JsonElement): List<AiModelInfo> {
        val root = json as? JsonObject ?: return emptyList()
        val items = root.array("data") ?: return super.decodeModels(json)

        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj.string("id") ?: return@mapNotNull null
            val architecture = obj.obj("architecture")
            val topProvider = obj.obj("top_provider")
            val pricingObj = obj.obj("pricing")
            val pricing = buildMap {
                pricingObj?.keys?.forEach { key ->
                    pricingObj[key]?.asStringOrNull()?.let { put(key, it) }
                }
            }
            val inputModalities = architecture?.string("modality")
                ?.substringBefore("->")
                ?.split("+")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: architecture?.array("input_modalities")?.mapNotNull { it.asStringOrNull() }.orEmpty()

            AiModelInfo(
                id = id,
                name = obj.string("name") ?: id,
                ownedBy = obj.string("hugging_face_id") ?: id.substringBefore("/"),
                created = obj.long("created"),
                contextLength = obj.int("context_length") ?: topProvider?.int("context_length"),
                maxOutputTokens = topProvider?.int("max_completion_tokens"),
                inputModalities = inputModalities,
                supportsTools = obj.array("supported_parameters")
                    ?.mapNotNull { it.asStringOrNull() }
                    ?.contains("tools"),
                supportedParameters = obj.array("supported_parameters")
                    ?.mapNotNull { it.asStringOrNull() }
                    .orEmpty(),
                pricing = pricing,
                description = obj.string("description"),
                raw = obj,
            )
        }
    }
}
