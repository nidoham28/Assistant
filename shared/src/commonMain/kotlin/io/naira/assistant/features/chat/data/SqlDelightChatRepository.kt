package io.naira.assistant.features.chat.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import io.naira.assistant.db.Chat_message as ChatMessageEntity
import io.naira.assistant.db.Conversation as ConversationEntity
import io.naira.assistant.db.NairaDatabase
import io.naira.assistant.features.chat.model.ChatMessage
import io.naira.assistant.features.chat.model.ChatRole
import io.naira.assistant.features.chat.model.Conversation
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SqlDelightChatRepository(
    private val database: NairaDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val newId: () -> String = { Uuid.random().toString() },
) : ChatRepository {
    private val queries = database.conversationQueries

    override fun observeConversations(): Flow<List<Conversation>> =
        queries.selectAllConversations()
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.map { it.toDomain() } }

    override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        queries.selectMessagesForConversation(conversationId)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.map { it.toDomain() } }

    override suspend fun getLatestConversation(): Conversation? = withContext(ioDispatcher) {
        queries.selectAllConversations().executeAsList().firstOrNull()?.toDomain()
    }

    override suspend fun createConversation(title: String, createdAt: Long): Conversation =
        withContext(ioDispatcher) {
            val conversation = Conversation(
                id = newId(),
                title = title,
                createdAt = createdAt,
                updatedAt = createdAt,
            )
            queries.insertConversation(
                id = conversation.id,
                title = conversation.title,
                created_at = conversation.createdAt,
                updated_at = conversation.updatedAt,
            )
            conversation
        }

    override suspend fun addMessage(
        conversationId: String,
        role: ChatRole,
        content: String,
        createdAt: Long,
    ): ChatMessage = withContext(ioDispatcher) {
        val message = ChatMessage(
            id = newId(),
            role = role,
            content = content,
            createdAt = createdAt,
        )
        queries.insertMessage(
            id = message.id,
            conversation_id = conversationId,
            role = role.storageValue,
            content = message.content,
            created_at = message.createdAt,
        )
        queries.touchConversation(updated_at = createdAt, id = conversationId)
        message
    }

    override suspend fun updateConversationTitle(conversationId: String, title: String, updatedAt: Long) {
        withContext(ioDispatcher) {
            queries.updateConversationTitle(title = title, updated_at = updatedAt, id = conversationId)
        }
    }

    override suspend fun deleteConversation(conversationId: String) {
        withContext(ioDispatcher) {
            queries.deleteMessagesForConversation(conversationId)
            queries.deleteConversation(conversationId)
        }
    }
}

private fun ConversationEntity.toDomain(): Conversation =
    Conversation(
        id = id,
        title = title,
        createdAt = created_at,
        updatedAt = updated_at,
    )

private fun ChatMessageEntity.toDomain(): ChatMessage =
    ChatMessage(
        id = id,
        role = ChatRole.fromStorage(role),
        content = content,
        createdAt = created_at,
    )
