package io.naira.assistant.ai.provider.compatible.openai

import io.naira.assistant.ai.core.AiChatRequest
import io.naira.assistant.ai.core.AiChatResponse
import io.naira.assistant.ai.core.AiCodec
import io.naira.assistant.ai.core.AiContentPart
import io.naira.assistant.ai.core.AiFinishReason
import io.naira.assistant.ai.core.AiMessage
import io.naira.assistant.ai.core.AiModelInfo
import io.naira.assistant.ai.core.AiProviderError
import io.naira.assistant.ai.core.AiResponseFormat
import io.naira.assistant.ai.core.AiRole
import io.naira.assistant.ai.core.AiStreamEvent
import io.naira.assistant.ai.core.AiTool
import io.naira.assistant.ai.core.AiToolCall
import io.naira.assistant.ai.core.AiToolChoice
import io.naira.assistant.ai.core.AiToolChoiceMode
import io.naira.assistant.ai.core.AiUsage
import io.naira.assistant.ai.util.NairaAiJson
import io.naira.assistant.ai.util.array
import io.naira.assistant.ai.util.asBooleanOrNull
import io.naira.assistant.ai.util.asObjectOrNull
import io.naira.assistant.ai.util.asStringOrNull
import io.naira.assistant.ai.util.boolean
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
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Codec for the OpenAI Chat Completions wire format, shared by every provider that exposes an
 * OpenAI-compatible API (OpenAI, OpenRouter, xAI, Groq, Meta, TokensBD, ...).
 *
 * Handles full encode/decode for requests, responses, streaming chunks, tool calls, usage,
 * errors, and model catalogs.
 */
open class OpenAiCompatibleCodec(
    override val providerId: String,
    private val maxTokensField: String = "max_tokens",
) : AiCodec {

    override fun encodeChatRequest(request: AiChatRequest): JsonObject = buildJsonObject {
        put("model", request.model)
        putJsonArray("messages") {
            request.systemPrompt?.takeIf { it.isNotBlank() }?.let { prompt ->
                add(encodeMessage(AiMessage(role = AiRole.System, content = prompt)))
            }
            request.messages.forEach { add(encodeMessage(it)) }
        }
        put("stream", request.stream)
        if (request.stream && request.includeUsageInStream) {
            putJsonObject("stream_options") { put("include_usage", true) }
        }
        request.temperature?.let { put("temperature", it) }
        request.topP?.let { put("top_p", it) }
        request.maxTokens?.let { put(maxTokensField, it) }
        if (request.stop.isNotEmpty()) {
            putJsonArray("stop") { request.stop.forEach { add(JsonPrimitive(it)) } }
        }
        request.seed?.let { put("seed", it) }
        request.presencePenalty?.let { put("presence_penalty", it) }
        request.frequencyPenalty?.let { put("frequency_penalty", it) }
        request.user?.let { put("user", it) }

        if (request.tools.isNotEmpty()) {
            putJsonArray("tools") { request.tools.forEach { add(encodeTool(it)) } }
        }
        request.toolChoice?.let { put("tool_choice", encodeToolChoice(it)) }
        request.responseFormat?.let { put("response_format", encodeResponseFormat(it)) }

        request.extra.forEach { (key, value) -> put(key, value) }
    }

    private fun encodeMessage(message: AiMessage): JsonObject = buildJsonObject {
        put("role", message.role.wireValue)

        if (message.role == AiRole.Tool) {
            put("content", message.content)
            message.toolCallId?.let { put("tool_call_id", it) }
            message.name?.let { put("name", it) }
            return@buildJsonObject
        }

        if (message.contentParts.isNotEmpty()) {
            putJsonArray("content") { message.contentParts.forEach { add(encodeContentPart(it)) } }
        } else if (message.role == AiRole.Assistant && message.toolCalls.isNotEmpty() && message.content.isEmpty()) {
            put("content", JsonNull)
        } else {
            put("content", message.content)
        }

        message.name?.let { put("name", it) }

        if (message.toolCalls.isNotEmpty()) {
            putJsonArray("tool_calls") {
                message.toolCalls.forEach { call ->
                    add(buildJsonObject {
                        put("id", call.id)
                        put("type", "function")
                        putJsonObject("function") {
                            put("name", call.name)
                            put("arguments", call.arguments)
                        }
                    })
                }
            }
        }
    }

    private fun encodeContentPart(part: AiContentPart): JsonObject = when (part) {
        is AiContentPart.Text -> buildJsonObject {
            put("type", "text")
            put("text", part.text)
        }

        is AiContentPart.ImageUrl -> buildJsonObject {
            put("type", "image_url")
            putJsonObject("image_url") {
                put("url", part.url)
                part.detail?.let { put("detail", it) }
            }
        }
    }

    private fun encodeTool(tool: AiTool): JsonObject = buildJsonObject {
        put("type", "function")
        putJsonObject("function") {
            put("name", tool.function.name)
            if (tool.function.description.isNotBlank()) {
                put("description", tool.function.description)
            }
            put("parameters", tool.function.parameters ?: emptyObjectSchema())
        }
    }

    private fun encodeToolChoice(choice: AiToolChoice): JsonElement {
        val functionName = choice.functionName
        if (!functionName.isNullOrBlank()) {
            return buildJsonObject {
                put("type", "function")
                putJsonObject("function") { put("name", functionName) }
            }
        }
        return when (choice.mode) {
            AiToolChoiceMode.Auto -> JsonPrimitive("auto")
            AiToolChoiceMode.None -> JsonPrimitive("none")
            AiToolChoiceMode.Required -> JsonPrimitive("required")
        }
    }

    private fun encodeResponseFormat(format: AiResponseFormat): JsonObject = buildJsonObject {
        when (format.type) {
            "json_object" -> put("type", "json_object")
            "json_schema" -> {
                put("type", "json_schema")
                putJsonObject("json_schema") {
                    put("name", format.name ?: "response")
                    put("schema", format.schema ?: emptyObjectSchema())
                    format.strict?.let { put("strict", it) }
                }
            }

            else -> {
                put("type", format.type)
                format.name?.let { put("name", it) }
                format.schema?.let { put("schema", it) }
                format.strict?.let { put("strict", it) }
            }
        }
    }

    override fun decodeChatResponse(json: JsonElement): AiChatResponse {
        val root = json as? JsonObject ?: return AiChatResponse(raw = json)
        val choice = root.objects("choices").firstOrNull()
        val message = choice?.obj("message") ?: choice?.obj("delta")

        val content = extractText(message?.get("content")).orEmpty()
        val reasoning = extractText(message?.get("reasoning_content"))
            ?: extractText(message?.get("reasoning"))

        val toolCalls = message?.objects("tool_calls").orEmpty().mapNotNull { decodeToolCall(it) }
            .ifEmpty { listOfNotNull(message?.obj("function_call")?.let { decodeLegacyFunctionCall(it) }) }

        val finishReason = mapFinishReason(
            choice?.string("finish_reason") ?: root.string("finish_reason"),
            hasToolCalls = toolCalls.isNotEmpty(),
        )

        return AiChatResponse(
            id = root.string("id"),
            model = root.string("model"),
            created = root.long("created"),
            content = content,
            reasoning = reasoning?.takeIf { it.isNotEmpty() },
            toolCalls = toolCalls,
            finishReason = finishReason,
            usage = decodeUsage(root.obj("usage")),
            raw = json,
        )
    }

    private fun decodeToolCall(obj: JsonObject): AiToolCall? {
        val function = obj.obj("function")
        val name = function?.string("name") ?: obj.string("name") ?: return null
        val arguments = normalizeArguments(function?.get("arguments") ?: obj.get("arguments"))
        return AiToolCall(
            id = obj.string("id") ?: "call_${obj.string("index") ?: name}",
            name = name,
            arguments = arguments,
        )
    }

    private fun decodeLegacyFunctionCall(function: JsonObject): AiToolCall? {
        val name = function.string("name") ?: return null
        return AiToolCall(
            id = "call_$name",
            name = name,
            arguments = normalizeArguments(function.get("arguments")),
        )
    }

    private fun normalizeArguments(element: JsonElement?): String = when (element) {
        null, is JsonNull -> "{}"
        is JsonPrimitive -> element.content
        else -> element.toString()
    }

    override fun decodeStreamEvent(data: String): List<AiStreamEvent> {
        val payload = data.trim()
        if (payload.isEmpty()) return emptyList()
        if (payload == "[DONE]") return listOf(AiStreamEvent.Done())

        val parsed = runCatching { NairaAiJson.parseToJsonElement(payload) }.getOrNull()
            ?: return emptyList()
        val root = parsed as? JsonObject ?: return emptyList()

        if (root["error"] != null) {
            return listOf(AiStreamEvent.Error(decodeError(0, payload).copy(statusCode = null)))
        }

        val events = mutableListOf<AiStreamEvent>()
        val choices = root.objects("choices")

        choices.forEach { choice ->
            val delta = choice.obj("delta") ?: choice.obj("message")
            if (delta != null) {
                val reasoning = extractText(delta["reasoning_content"]) ?: extractText(delta["reasoning"])
                if (!reasoning.isNullOrEmpty()) {
                    events += AiStreamEvent.ReasoningDelta(reasoning)
                }
                val content = delta["content"]
                when (content) {
                    is JsonArray -> {
                        val text = extractText(content)
                        if (!text.isNullOrEmpty()) events += AiStreamEvent.TextDelta(text)
                    }

                    else -> {
                        val text = extractText(content)
                        if (!text.isNullOrEmpty()) events += AiStreamEvent.TextDelta(text)
                    }
                }
                delta.objects("tool_calls").forEach { toolCall ->
                    val function = toolCall.obj("function")
                    val argumentsDelta = when (val args = function?.get("arguments")) {
                        null, is JsonNull -> null
                        is JsonPrimitive -> args.content
                        else -> args.toString()
                    }
                    events += AiStreamEvent.ToolCallDelta(
                        id = toolCall.string("id"),
                        index = toolCall.int("index"),
                        name = function?.string("name"),
                        argumentsDelta = argumentsDelta,
                    )
                }
                // Legacy function_call streaming delta.
                delta.obj("function_call")?.let { function ->
                    events += AiStreamEvent.ToolCallDelta(
                        name = function.string("name"),
                        argumentsDelta = normalizeArguments(function["arguments"]).takeIf { it != "{}" },
                    )
                }
            }

            choice.obj("message")?.let { message ->
                if (delta !== message) {
                    val text = extractText(message["content"])
                    if (!text.isNullOrEmpty()) events += AiStreamEvent.TextDelta(text)
                }
            }

            choice.string("finish_reason")?.let { rawReason ->
                events += AiStreamEvent.Done(
                    mapFinishReason(rawReason, hasToolCalls = events.any { it is AiStreamEvent.ToolCallDelta }),
                )
            }
        }

        decodeUsage(root.obj("usage"))?.let { events += AiStreamEvent.UsageReceived(it) }

        return events
    }

    override fun decodeError(statusCode: Int, body: String): AiProviderError {
        val parsed = runCatching { NairaAiJson.parseToJsonElement(body) }.getOrNull()
        val root = parsed as? JsonObject
        val errorElement = root?.get("error")
        val errorObj = errorElement as? JsonObject

        val message = when {
            errorObj != null -> errorObj.string("message")
                ?: errorObj.string("detail")
                ?: errorObj.string("msg")
                ?: errorElement.toString()

            errorElement != null -> errorElement.asStringOrNull() ?: errorElement.toString()
            root != null -> root.string("message") ?: root.string("detail") ?: body
            else -> body.ifBlank { "HTTP $statusCode" }
        }

        return AiProviderError(
            message = message.ifBlank { "HTTP $statusCode" },
            statusCode = statusCode.takeIf { it > 0 },
            type = errorObj?.string("type") ?: root?.string("type"),
            code = (errorObj?.get("code") ?: root?.get("code"))?.asStringOrNull(),
            param = errorObj?.string("param"),
            requestId = errorObj?.string("request_id")
                ?: root?.string("request_id")
                ?: root?.string("requestId"),
            raw = body,
        )
    }

    override fun decodeModels(json: JsonElement): List<AiModelInfo> {
        val root = json as? JsonObject ?: return emptyList()
        val items = root.array("data") ?: root.array("models") ?: return emptyList()

        return items.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val id = obj.string("id") ?: obj.string("name") ?: return@mapNotNull null
            val architecture = obj.obj("architecture")
            val capabilities = obj.obj("capabilities")
            val modalities = obj.array("input_modalities")
                ?.mapNotNull { it.asStringOrNull() }
                ?: architecture?.array("input_modalities")?.mapNotNull { it.asStringOrNull() }
                .orEmpty()

            AiModelInfo(
                id = id,
                name = obj.string("name") ?: obj.string("display_name") ?: id,
                ownedBy = obj.string("owned_by") ?: obj.string("ownedBy") ?: obj.string("provider"),
                created = obj.long("created"),
                contextLength = obj.int("context_length")
                    ?: obj.int("context_window")
                    ?: obj.int("contextWindow")
                    ?: architecture?.int("context_length"),
                maxOutputTokens = obj.int("max_output_tokens")
                    ?: obj.int("max_completion_tokens")
                    ?: obj.int("maxOutputTokens"),
                inputModalities = modalities,
                supportsTools = capabilities?.boolean("tools") ?: obj.boolean("tools"),
                description = obj.string("description"),
                raw = obj,
            )
        }
    }

    private fun decodeUsage(obj: JsonObject?): AiUsage? {
        if (obj == null) return null
        val prompt = obj.int("prompt_tokens") ?: obj.int("input_tokens")
        val completion = obj.int("completion_tokens") ?: obj.int("output_tokens")
        val total = obj.int("total_tokens")
        val cached = obj.obj("prompt_tokens_details")?.int("cached_tokens")
            ?: obj.obj("input_tokens_details")?.int("cached_tokens")
            ?: obj.int("cache_read_input_tokens")
        val reasoning = obj.obj("completion_tokens_details")?.int("reasoning_tokens")
            ?: obj.int("reasoning_tokens")
        if (prompt == null && completion == null && total == null) return null
        return AiUsage(
            promptTokens = prompt,
            completionTokens = completion,
            totalTokens = total,
            cachedPromptTokens = cached,
            reasoningTokens = reasoning,
        )
    }

    private fun extractText(element: JsonElement?): String? = when (element) {
        null, is JsonNull -> null
        is JsonPrimitive -> element.content
        is JsonArray -> element.joinToString("") { part ->
            when (part) {
                is JsonPrimitive -> if (part is JsonNull) "" else part.content
                is JsonObject -> part.string("text")
                    ?: part.string("content")
                    ?: part.string("value")
                    ?: ""

                else -> ""
            }
        }

        else -> null
    }

    private fun mapFinishReason(raw: String?, hasToolCalls: Boolean): AiFinishReason {
        val normalized = raw?.lowercase()
        return when (normalized) {
            "stop", "end_turn", "eos" -> if (hasToolCalls) AiFinishReason.ToolCalls else AiFinishReason.Stop
            "length", "max_tokens" -> AiFinishReason.Length
            "tool_calls", "function_call", "tool_use" -> AiFinishReason.ToolCalls
            "content_filter", "safety" -> AiFinishReason.ContentFilter
            "error" -> AiFinishReason.Error
            null -> if (hasToolCalls) AiFinishReason.ToolCalls else AiFinishReason.Unknown
            else -> AiFinishReason.Unknown
        }
    }

    private companion object {
        fun emptyObjectSchema(): JsonObject = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {}
        }
    }
}
