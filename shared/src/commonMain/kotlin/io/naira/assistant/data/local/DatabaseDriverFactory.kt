package io.naira.assistant.data.local

import app.cash.sqldelight.db.SqlDriver
import io.naira.assistant.db.NairaDatabase

interface DatabaseDriverFactory {
    fun createDriver(): SqlDriver
}

fun createDatabase(driverFactory: DatabaseDriverFactory): NairaDatabase =
    NairaDatabase(driverFactory.createDriver())
