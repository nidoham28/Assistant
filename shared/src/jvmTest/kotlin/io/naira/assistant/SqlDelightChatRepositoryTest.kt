package io.naira.assistant

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.naira.assistant.db.NairaDatabase
import io.naira.assistant.features.chat.data.SqlDelightChatRepository
import io.naira.assistant.features.chat.model.ChatRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SqlDelightChatRepositoryTest {

    private fun createRepository(): Pair<SqlDelightChatRepository, JdbcSqliteDriver> {
        val driver = JdbcSqliteDriver(
            url = JdbcSqliteDriver.IN_MEMORY,
            schema = NairaDatabase.Schema,
        )
        var id = 0
        val repository = SqlDelightChatRepository(
            database = NairaDatabase(driver),
            newId = { "id-${id++}" },
        )
        return repository to driver
    }

    @Test
    fun persistsConversationAndMessages() = runTest {
        val (repository, driver) = createRepository()
        try {
            val conversation = repository.createConversation("New chat", createdAt = 100L)
            assertEquals("id-0", conversation.id)

            repository.addMessage(conversation.id, ChatRole.User, "Hello", 110L)
            repository.addMessage(conversation.id, ChatRole.Assistant, "Hi!", 120L)

            val conversations = repository.observeConversations().first()
            assertEquals(1, conversations.size)
            assertEquals("New chat", conversations.single().title)
            assertEquals(120L, conversations.single().updatedAt)

            val messages = repository.observeMessages(conversation.id).first()
            assertEquals(listOf("Hello", "Hi!"), messages.map { it.content })
            assertEquals(listOf(ChatRole.User, ChatRole.Assistant), messages.map { it.role })
        } finally {
            driver.close()
        }
    }

    @Test
    fun updateTitleAndDeleteConversation() = runTest {
        val (repository, driver) = createRepository()
        try {
            val conversation = repository.createConversation("New chat", createdAt = 100L)
            repository.addMessage(conversation.id, ChatRole.User, "Hello", 110L)

            repository.updateConversationTitle(conversation.id, "Hello chat", 130L)
            val renamed = repository.getLatestConversation()
            assertNotNull(renamed)
            assertEquals("Hello chat", renamed.title)

            repository.deleteConversation(conversation.id)
            assertTrue(repository.observeConversations().first().isEmpty())
            assertTrue(repository.observeMessages(conversation.id).first().isEmpty())
            assertNull(repository.getLatestConversation())
        } finally {
            driver.close()
        }
    }
}
