package io.naira.assistant.data.local

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.naira.assistant.db.NairaDatabase
import java.io.File

class DesktopDatabaseDriverFactory(
    private val databaseDirectory: File,
) : DatabaseDriverFactory {
    override fun createDriver(): SqlDriver {
        databaseDirectory.mkdirs()
        val databaseFile = File(databaseDirectory, "naira.db")
        return JdbcSqliteDriver(
            url = "jdbc:sqlite:${databaseFile.absolutePath}",
            schema = NairaDatabase.Schema,
        )
    }
}
