package io.naira.assistant.ai.core

import kotlinx.serialization.json.JsonElement

/**
 * Reconstructs a full [AiChatResponse] from a stream of [AiStreamEvent]s. Useful for callers that
 * need the complete message (text, reasoning, tool calls, usage, finish reason) after streaming.
 */
class AiStreamAccumulator {
    private val text = StringBuilder()
    private val reasoning = StringBuilder()
    private val toolCalls = LinkedHashMap<String, ToolCallBuilder>()
    private val indexToKey = mutableMapOf<Int, String>()
    private var nextAnonymousToolIndex = 0
    private var finishReason: AiFinishReason = AiFinishReason.Unknown
    private var usage: AiUsage? = null
    private var model: String? = null
    private var id: String? = null
    private var created: Long? = null
    private var raw: JsonElement? = null
    var error: AiProviderError? = null
        private set
    var isDone: Boolean = false
        private set

    fun add(event: AiStreamEvent) {
        when (event) {
            is AiStreamEvent.TextDelta -> text.append(event.text)
            is AiStreamEvent.ReasoningDelta -> reasoning.append(event.text)
            is AiStreamEvent.ToolCallDelta -> addToolCallDelta(event)
            is AiStreamEvent.ToolCallComplete -> addToolCallComplete(event.toolCall)
            is AiStreamEvent.UsageReceived -> usage = event.usage
            is AiStreamEvent.Done -> {
                finishReason = event.finishReason
                isDone = true
            }

            is AiStreamEvent.Error -> error = event.error
        }
    }

    fun addAll(events: Iterable<AiStreamEvent>) {
        events.forEach(::add)
    }

    private fun addToolCallDelta(delta: AiStreamEvent.ToolCallDelta) {
        val index = delta.index
        val key = when {
            delta.id != null -> {
                // Bind this index to the announced id so continuation chunks that only carry the
                // index keep appending to the same tool call.
                val idKey = delta.id
                if (index != null) indexToKey[index] = idKey
                idKey
            }

            index != null -> indexToKey.getOrPut(index) { "index:$index" }
            else -> "anon:${nextAnonymousToolIndex++}"
        }
        val builder = toolCalls.getOrPut(key) {
            ToolCallBuilder(id = delta.id ?: key)
        }
        if (delta.id != null) builder.id = delta.id
        builder.name = delta.name ?: builder.name
        delta.argumentsDelta?.let { builder.arguments.append(it) }
    }

    private fun addToolCallComplete(call: AiToolCall) {
        val existing = toolCalls.entries.firstOrNull { it.value.name == call.name && it.value.id == call.id }
            ?: toolCalls.entries.firstOrNull { it.value.name == call.name && it.value.arguments.isEmpty() }
        if (existing != null) {
            existing.value.id = call.id
            existing.value.name = call.name
            existing.value.arguments.clear()
            existing.value.arguments.append(call.arguments)
        } else {
            toolCalls[call.id] = ToolCallBuilder(call.id, call.name).apply { arguments.append(call.arguments) }
        }
    }

    fun build(): AiChatResponse = AiChatResponse(
        id = id,
        model = model,
        created = created,
        content = text.toString(),
        reasoning = reasoning.toString().takeIf { it.isNotEmpty() },
        toolCalls = toolCalls.values.map { it.build() },
        finishReason = finishReason,
        usage = usage,
        raw = raw,
    )

    private data class ToolCallBuilder(
        var id: String,
        var name: String = "",
        val arguments: StringBuilder = StringBuilder(),
    ) {
        fun build(): AiToolCall = AiToolCall(
            id = id,
            name = name,
            arguments = arguments.toString().ifBlank { "{}" },
        )
    }
}

/**
 * Convenience helper for accumulating a list of events in one call.
 */
fun List<AiStreamEvent>.toChatResponse(): AiChatResponse =
    AiStreamAccumulator().apply { addAll(this@toChatResponse) }.build()
