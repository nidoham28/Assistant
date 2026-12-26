package io.naira.assistant

import io.naira.assistant.features.chat.data.InMemoryChatRepository
import io.naira.assistant.features.chat.model.ChatRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatRepositoryContractTest {

    @Test
    fun conversationAndMessagesRoundTrip() = runTest {
        val repository = InMemoryChatRepository()
        val conversation = repository.createConversation("New chat", createdAt = 100L)

        repository.addMessage(conversation.id, ChatRole.User, "Hello", 110L)
        repository.addMessage(conversation.id, ChatRole.Assistant, "Hi!", 120L)

        val messages = repository.observeMessages(conversation.id).first()
        assertEquals(listOf("Hello", "Hi!"), messages.map { it.content })
        assertEquals(listOf(ChatRole.User, ChatRole.Assistant), messages.map { it.role })

        val updated = repository.getLatestConversation()
        assertNotNull(updated)
        assertEquals(120L, updated.updatedAt)
    }

    @Test
    fun updateTitleAndDeleteConversation() = runTest {
        val repository = InMemoryChatRepository()
        val conversation = repository.createConversation("New chat", createdAt = 100L)
        repository.addMessage(conversation.id, ChatRole.User, "Hello", 110L)

        repository.updateConversationTitle(conversation.id, "Hello chat", 130L)
        val renamed = repository.observeConversations().first().single()
        assertEquals("Hello chat", renamed.title)
        assertEquals(130L, renamed.updatedAt)

        repository.deleteConversation(conversation.id)
        assertTrue(repository.observeConversations().first().isEmpty())
        assertTrue(repository.observeMessages(conversation.id).first().isEmpty())
        assertNull(repository.getLatestConversation())
    }
}
