package io.naira.assistant.ai.util

/**
 * Incremental Server-Sent Events parser. Handles multi-line `data:` payloads, comments,
 * `event:`/`id:`/`retry:` fields, `[DONE]`, and providers that return raw JSON lines
 * instead of SSE frames.
 */
class SseParser {
    private val data = StringBuilder()
    private var eventName: String? = null

    data class Event(
        val event: String?,
        val data: String,
    )

    fun feed(rawLine: String): Event? {
        val line = rawLine.trimEnd('\r')
        if (line.isEmpty()) return flush()

        if (line.startsWith(":")) return null

        if (line.startsWith("data:")) {
            val value = line.removePrefix("data:").let { if (it.startsWith(" ")) it.substring(1) else it }
            if (data.isNotEmpty()) data.append('\n')
            data.append(value)
            return null
        }

        if (line.startsWith("event:")) {
            eventName = line.removePrefix("event:").trim()
            return null
        }

        if (line.startsWith("id:") || line.startsWith("retry:")) return null

        // Some OpenAI-compatible gateways stream raw JSON objects/lines without the SSE envelope.
        val trimmed = line.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            flush()?.let { pending -> pending }
            eventName = null
            return Event(event = null, data = trimmed)
        }

        return null
    }

    fun flush(): Event? {
        val payload = data.toString().trim()
        val name = eventName
        data.clear()
        eventName = null
        if (payload.isEmpty()) return null
        return Event(event = name, data = payload)
    }
}
