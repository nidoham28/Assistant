package io.naira.assistant.features.chat.model

enum class ChatRole(val storageValue: String) {
    User("user"),
    Assistant("assistant"),
    System("system");

    companion object {
        fun fromStorage(value: String): ChatRole =
            entries.firstOrNull { it.storageValue.equals(value, ignoreCase = true) } ?: System
    }
}

data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val content: String,
    val createdAt: Long,
)

data class Conversation(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
)
