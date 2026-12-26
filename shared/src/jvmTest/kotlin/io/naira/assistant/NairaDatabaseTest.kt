package io.naira.assistant

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.naira.assistant.data.local.DesktopDatabaseDriverFactory
import io.naira.assistant.data.local.createDatabase
import io.naira.assistant.db.NairaDatabase
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class NairaDatabaseTest {

    private fun createInMemoryDatabase(): Pair<NairaDatabase, JdbcSqliteDriver> {
        val driver = JdbcSqliteDriver(
            url = JdbcSqliteDriver.IN_MEMORY,
            schema = NairaDatabase.Schema,
        )
        return NairaDatabase(driver) to driver
    }

    @Test
    fun insertsAndReadsConversationWithMessages() {
        val (database, driver) = createInMemoryDatabase()
        try {
            val queries = database.conversationQueries
            queries.insertConversation(
                id = "conversation-1",
                title = "First chat",
                created_at = 1_000L,
                updated_at = 1_000L,
            )
            queries.insertMessage(
                id = "message-1",
                conversation_id = "conversation-1",
                role = "user",
                content = "Hello",
                created_at = 1_100L,
            )
            queries.insertMessage(
                id = "message-2",
                conversation_id = "conversation-1",
                role = "assistant",
                content = "Hi there",
                created_at = 1_200L,
            )

            val conversation = queries.selectConversationById("conversation-1").executeAsOne()
            assertEquals("First chat", conversation.title)

            val messages = queries.selectMessagesForConversation("conversation-1").executeAsList()
            assertEquals(listOf("Hello", "Hi there"), messages.map { it.content })
            assertEquals(listOf("user", "assistant"), messages.map { it.role })
        } finally {
            driver.close()
        }
    }

    @Test
    fun updatesTitleTouchesAndDeletesConversation() {
        val (database, driver) = createInMemoryDatabase()
        try {
            val queries = database.conversationQueries
            queries.insertConversation("c1", "Draft", created_at = 100L, updated_at = 100L)
            queries.updateConversationTitle(title = "Renamed", updated_at = 200L, id = "c1")
            queries.touchConversation(updated_at = 300L, id = "c1")
            queries.insertMessage("m1", "c1", "user", "Hello", 310L)

            val updated = queries.selectConversationById("c1").executeAsOne()
            assertEquals("Renamed", updated.title)
            assertEquals(300L, updated.updated_at)

            queries.deleteMessagesForConversation("c1")
            assertEquals(0, queries.selectMessagesForConversation("c1").executeAsList().size)

            queries.deleteConversation("c1")
            assertNull(queries.selectConversationById("c1").executeAsOneOrNull())
        } finally {
            driver.close()
        }
    }

    @Test
    fun desktopDriverFactoryCreatesUsableDatabaseFile() {
        val directory = Files.createTempDirectory("naira-db-test").toFile()
        try {
            val database = createDatabase(DesktopDatabaseDriverFactory(directory))
            database.conversationQueries.insertConversation("c1", "Desktop", 1L, 1L)

            val conversation = database.conversationQueries
                .selectConversationById("c1")
                .executeAsOneOrNull()

            assertNotNull(conversation)
            assertEquals("Desktop", conversation.title)
        } finally {
            directory.deleteRecursively()
        }
    }
}
