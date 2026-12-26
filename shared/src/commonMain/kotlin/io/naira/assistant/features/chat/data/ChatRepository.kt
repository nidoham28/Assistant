package io.naira.assistant.features.chat.data

import io.naira.assistant.features.chat.model.ChatMessage
import io.naira.assistant.features.chat.model.ChatRole
import io.naira.assistant.features.chat.model.Conversation
import kotlinx.coroutines.flow.Flow

interface ChatRepository {
    fun observeConversations(): Flow<List<Conversation>>

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>>

    suspend fun getLatestConversation(): Conversation?

    suspend fun createConversation(title: String, createdAt: Long): Conversation

    suspend fun addMessage(
        conversationId: String,
        role: ChatRole,
        content: String,
        createdAt: Long,
    ): ChatMessage

    suspend fun updateConversationTitle(conversationId: String, title: String, updatedAt: Long)

    suspend fun deleteConversation(conversationId: String)
}
