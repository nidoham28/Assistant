package io.naira.assistant.ai.core

import kotlinx.serialization.json.JsonElement

/**
 * Role of a message sent to or received from an AI provider.
 */
enum class AiRole(val wireValue: String) {
    System("system"),
    User("user"),
    Assistant("assistant"),
    Tool("tool"),
}

/**
 * A piece of message content. Providers that support multimodal inputs map these to their
 * respective wire formats (OpenAI content arrays, Gemini parts, etc.).
 */
sealed interface AiContentPart {
    data class Text(val text: String) : AiContentPart

    data class ImageUrl(
        val url: String,
        val detail: String? = null,
    ) : AiContentPart
}

data class AiToolCall(
    val id: String,
    val name: String,
    val arguments: String = "{}",
)

data class AiToolFunction(
    val name: String,
    val description: String = "",
    val parameters: JsonElement? = null,
)

data class AiTool(
    val function: AiToolFunction,
)

enum class AiToolChoiceMode {
    Auto,
    None,
    Required,
}

data class AiToolChoice(
    val mode: AiToolChoiceMode,
    val functionName: String? = null,
)

data class AiResponseFormat(
    val type: String,
    val name: String? = null,
    val schema: JsonElement? = null,
    val strict: Boolean? = null,
)

data class AiMessage(
    val role: AiRole,
    val content: String = "",
    val name: String? = null,
    val toolCallId: String? = null,
    val toolCalls: List<AiToolCall> = emptyList(),
    val contentParts: List<AiContentPart> = emptyList(),
)

/**
 * Provider-agnostic chat completion request. Codecs translate this into the provider's wire format.
 */
data class AiChatRequest(
    val model: String,
    val messages: List<AiMessage>,
    val systemPrompt: String? = null,
    val temperature: Double? = null,
    val topP: Double? = null,
    val maxTokens: Int? = null,
    val stop: List<String> = emptyList(),
    val stream: Boolean = false,
    val includeUsageInStream: Boolean = true,
    val tools: List<AiTool> = emptyList(),
    val toolChoice: AiToolChoice? = null,
    val responseFormat: AiResponseFormat? = null,
    val seed: Int? = null,
    val presencePenalty: Double? = null,
    val frequencyPenalty: Double? = null,
    val user: String? = null,
    val extra: Map<String, JsonElement> = emptyMap(),
)

data class AiUsage(
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val totalTokens: Int? = null,
    val cachedPromptTokens: Int? = null,
    val reasoningTokens: Int? = null,
    val cost: Double? = null,
)

enum class AiFinishReason {
    Stop,
    Length,
    ToolCalls,
    ContentFilter,
    Error,
    Unknown,
}

data class AiChatResponse(
    val id: String? = null,
    val model: String? = null,
    val created: Long? = null,
    val content: String = "",
    val reasoning: String? = null,
    val toolCalls: List<AiToolCall> = emptyList(),
    val finishReason: AiFinishReason = AiFinishReason.Unknown,
    val usage: AiUsage? = null,
    val raw: JsonElement? = null,
)

/**
 * Incremental events emitted while a provider streams a chat completion.
 */
sealed interface AiStreamEvent {
    data class TextDelta(val text: String) : AiStreamEvent
    data class ReasoningDelta(val text: String) : AiStreamEvent
    data class ToolCallDelta(
        val id: String? = null,
        val index: Int? = null,
        val name: String? = null,
        val argumentsDelta: String? = null,
    ) : AiStreamEvent

    data class ToolCallComplete(val toolCall: AiToolCall) : AiStreamEvent
    data class UsageReceived(val usage: AiUsage) : AiStreamEvent
    data class Done(val finishReason: AiFinishReason = AiFinishReason.Stop) : AiStreamEvent
    data class Error(val error: AiProviderError) : AiStreamEvent
}

data class AiProviderError(
    val message: String,
    val statusCode: Int? = null,
    val type: String? = null,
    val code: String? = null,
    val param: String? = null,
    val requestId: String? = null,
    val raw: String? = null,
)

class AiProviderException(
    val error: AiProviderError,
) : Exception(error.message)

data class AiModelInfo(
    val id: String,
    val name: String = id,
    val ownedBy: String? = null,
    val created: Long? = null,
    val contextLength: Int? = null,
    val maxOutputTokens: Int? = null,
    val inputModalities: List<String> = emptyList(),
    val supportsTools: Boolean? = null,
    val supportedParameters: List<String> = emptyList(),
    val pricing: Map<String, String> = emptyMap(),
    val description: String? = null,
    val raw: JsonElement? = null,
)

/**
 * Configuration selected by the user for a provider.
 */
data class AiProviderConfig(
    val providerId: String,
    val apiKey: String = "",
    val model: String = "",
    val baseUrl: String = "",
    val providerName: String = providerId,
)

/**
 * Configuration passed to a provider when building a client.
 */
data class AiClientConfig(
    val apiKey: String,
    val baseUrl: String = "",
    val model: String = "",
)
