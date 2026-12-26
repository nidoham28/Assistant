package io.naira.assistant.features.chat.data

import io.naira.assistant.features.chat.model.ChatMessage
import io.naira.assistant.features.chat.model.ChatRole
import io.naira.assistant.features.chat.model.Conversation
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * In-memory fallback used when no local database is available (e.g. previews).
 */
class InMemoryChatRepository(
    private val newId: () -> String = { Uuid.random().toString() },
) : ChatRepository {
    private val conversations = MutableStateFlow<List<Conversation>>(emptyList())
    private val messagesByConversation = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())

    override fun observeConversations(): Flow<List<Conversation>> = conversations

    override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        messagesByConversation.map { it[conversationId].orEmpty() }

    override suspend fun getLatestConversation(): Conversation? =
        conversations.value.maxByOrNull { it.updatedAt }

    override suspend fun createConversation(title: String, createdAt: Long): Conversation {
        val conversation = Conversation(
            id = newId(),
            title = title,
            createdAt = createdAt,
            updatedAt = createdAt,
        )
        conversations.update { it + conversation }
        return conversation
    }

    override suspend fun addMessage(
        conversationId: String,
        role: ChatRole,
        content: String,
        createdAt: Long,
    ): ChatMessage {
        val message = ChatMessage(
            id = newId(),
            role = role,
            content = content,
            createdAt = createdAt,
        )
        messagesByConversation.update { current ->
            current + (conversationId to (current[conversationId].orEmpty() + message))
        }
        conversations.update { list ->
            list.map { conversation ->
                if (conversation.id == conversationId) {
                    conversation.copy(updatedAt = maxOf(conversation.updatedAt, createdAt))
                } else {
                    conversation
                }
            }
        }
        return message
    }

    override suspend fun updateConversationTitle(conversationId: String, title: String, updatedAt: Long) {
        conversations.update { list ->
            list.map { conversation ->
                if (conversation.id == conversationId) {
                    conversation.copy(title = title, updatedAt = maxOf(conversation.updatedAt, updatedAt))
                } else {
                    conversation
                }
            }
        }
    }

    override suspend fun deleteConversation(conversationId: String) {
        conversations.update { list -> list.filterNot { it.id == conversationId } }
        messagesByConversation.update { it - conversationId }
    }
}
