package io.naira.assistant.ai.provider.providers.meta

import io.naira.assistant.ai.core.AiChatRequest
import io.naira.assistant.ai.core.AiChatResponse
import io.naira.assistant.ai.core.AiFinishReason
import io.naira.assistant.ai.core.AiModelInfo
import io.naira.assistant.ai.core.AiStreamEvent
import io.naira.assistant.ai.core.AiToolCall
import io.naira.assistant.ai.core.AiUsage
import io.naira.assistant.ai.provider.compatible.openai.OpenAiCompatibleCodec
import io.naira.assistant.ai.util.NairaAiJson
import io.naira.assistant.ai.util.array
import io.naira.assistant.ai.util.asIntOrNull
import io.naira.assistant.ai.util.asStringOrNull
import io.naira.assistant.ai.util.int
import io.naira.assistant.ai.util.long
import io.naira.assistant.ai.util.obj
import io.naira.assistant.ai.util.objects
import io.naira.assistant.ai.util.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Codec for Meta's Llama API (`https://api.llama.com/v1`).
 *
 * Meta's API resembles the OpenAI schema for requests (with `max_completion_tokens`, tools,
 * tool_choice, response_format, and content items) but returns a native response shape:
 * `{"id": ..., "completion_message": {"role": "assistant", "content": ..., "stop_reason": ...}}`
 * and native SSE events `{"event": {"event_type": "progress|complete|metrics|start", "delta": ...}}`.
 * This codec encodes OpenAI-style requests and decodes both Meta's native payloads and
 * OpenAI-style payloads (for compatibility with future Meta endpoints).
 */
class MetaCodec(
    providerId: String = MetaProvider.ID,
) : OpenAiCompatibleCodec(
    providerId = providerId,
    maxTokensField = "max_completion_tokens",
) {

    override fun encodeChatRequest(request: AiChatRequest): JsonObject {
        val base = super.encodeChatRequest(request).toMutableMap()
        // Fields Meta's chat/completions schema does not define.
        listOf(
            "stream_options",
            "presence_penalty",
            "frequency_penalty",
            "seed",
            "stop",
        ).forEach { base.remove(it) }
        return JsonObject(base)
    }

    override fun decodeChatResponse(json: JsonElement): AiChatResponse {
        val root = json as? JsonObject ?: return super.decodeChatResponse(json)
        val message = root.obj("completion_message") ?: return super.decodeChatResponse(json)

        val content = extractContent(message["content"])
        val toolCalls = message.objects("tool_calls").mapNotNull(::decodeToolCall)
        val finishReason = mapStopReason(
            message.string("stop_reason") ?: root.string("stop_reason"),
            toolCalls.isNotEmpty(),
        )

        return AiChatResponse(
            id = root.string("id"),
            model = root.string("model"),
            created = root.long("created"),
            content = content,
            toolCalls = toolCalls,
            finishReason = finishReason,
            usage = decodeMetrics(root.array("metrics")),
            raw = json,
        )
    }

    override fun decodeStreamEvent(data: String): List<AiStreamEvent> {
        val payload = data.trim()
        if (payload.isEmpty()) return emptyList()
        if (payload == "[DONE]") return listOf(AiStreamEvent.Done())

        val root = runCatching { NairaAiJson.parseToJsonElement(payload) as? JsonObject }.getOrNull()
            ?: return emptyList()
        if (root["error"] != null) {
            return listOf(AiStreamEvent.Error(decodeError(0, payload).copy(statusCode = null)))
        }

        val event = root.obj("event") ?: return super.decodeStreamEvent(data)
        val events = mutableListOf<AiStreamEvent>()

        val eventType = event.string("event_type")
        val delta = event.obj("delta")
        if (delta != null) {
            when (delta.string("type")) {
                "text" -> delta.string("text")?.takeIf { it.isNotEmpty() }
                    ?.let { events += AiStreamEvent.TextDelta(it) }

                "tool_call" -> {
                    val function = delta.obj("function")
                    val id = delta.string("id")
                    val name = function?.string("name")
                    val arguments = function?.string("arguments")
                    if (id != null || name != null || arguments != null) {
                        events += AiStreamEvent.ToolCallDelta(
                            id = id,
                            name = name,
                            argumentsDelta = arguments,
                        )
                    }
                }

                else -> {
                    // Some payloads may include a bare text field alongside the type.
                    delta.string("text")?.takeIf { it.isNotEmpty() }
                        ?.let { events += AiStreamEvent.TextDelta(it) }
                }
            }
        }

        decodeMetrics(event.array("metrics") ?: root.array("metrics"))?.let {
            events += AiStreamEvent.UsageReceived(it)
        }

        val stopReason = event.string("stop_reason")
        val hasToolCalls = events.any { it is AiStreamEvent.ToolCallDelta }
        when (eventType) {
            "complete" -> events += AiStreamEvent.Done(
                mapStopReason(stopReason ?: "stop", hasToolCalls),
            )

            "progress" -> {
                if (stopReason != null) {
                    events += AiStreamEvent.Done(mapStopReason(stopReason, hasToolCalls))
                }
            }

            else -> {
                if (stopReason != null) {
                    events += AiStreamEvent.Done(mapStopReason(stopReason, hasToolCalls))
                }
            }
        }

        return events
    }

    override fun decodeModels(json: JsonElement): List<AiModelInfo> {
        val items: List<JsonElement> = when (json) {
            is JsonArray -> json
            is JsonObject -> {
                val fromObject = json.array("data") ?: json.array("models")
                if (fromObject == null) return super.decodeModels(json)
                fromObject
            }

            else -> return emptyList()
        }

        return items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj.string("id") ?: obj.string("name") ?: return@mapNotNull null
            AiModelInfo(
                id = id,
                name = obj.string("name") ?: id,
                ownedBy = obj.string("owned_by"),
                created = obj.long("created"),
                contextLength = obj.int("context_window") ?: obj.int("context_length"),
                maxOutputTokens = obj.int("max_output_tokens"),
                raw = obj,
            )
        }
    }

    private fun extractContent(element: JsonElement?): String = when (element) {
        null, is JsonNull -> ""
        is JsonPrimitive -> element.content
        is JsonObject -> element.string("text") ?: element.string("content") ?: ""
        is JsonArray -> element.joinToString("") { part ->
            when (part) {
                is JsonObject -> part.string("text") ?: part.string("content") ?: ""
                is JsonPrimitive -> part.content
                else -> ""
            }
        }
    }

    private fun decodeToolCall(obj: JsonObject): AiToolCall? {
        val function = obj.obj("function") ?: return null
        val name = function.string("name") ?: return null
        return AiToolCall(
            id = obj.string("id") ?: "call_$name",
            name = name,
            arguments = function.string("arguments") ?: "{}",
        )
    }

    private fun decodeMetrics(metrics: JsonArray?): AiUsage? {
        if (metrics == null) return null
        var promptTokens: Int? = null
        var completionTokens: Int? = null
        var totalTokens: Int? = null

        metrics.forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            val name = obj.string("metric")?.lowercase() ?: return@forEach
            val value = obj["value"]?.asIntOrNull() ?: return@forEach
            when {
                name.contains("prompt") && name.contains("token") -> promptTokens = value
                name.contains("completion") && name.contains("token") -> completionTokens = value
                name.contains("total") && name.contains("token") -> totalTokens = value
            }
        }

        if (promptTokens == null && completionTokens == null && totalTokens == null) return null
        return AiUsage(
            promptTokens = promptTokens,
            completionTokens = completionTokens,
            totalTokens = totalTokens
                ?: if (promptTokens != null && completionTokens != null) promptTokens + completionTokens else null,
        )
    }

    private fun mapStopReason(reason: String?, hasToolCalls: Boolean): AiFinishReason {
        return when (reason?.lowercase()) {
            "stop", "end_turn" -> if (hasToolCalls) AiFinishReason.ToolCalls else AiFinishReason.Stop
            "tool_calls", "tool_use" -> AiFinishReason.ToolCalls
            "length", "max_tokens" -> AiFinishReason.Length
            "content_filter", "safety" -> AiFinishReason.ContentFilter
            "error" -> AiFinishReason.Error
            null -> if (hasToolCalls) AiFinishReason.ToolCalls else AiFinishReason.Unknown
            else -> AiFinishReason.Unknown
        }
    }
}
