package com.bigsky033.monkmode.gymlog.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.throwSQLiteException

/**
 * The SQLite of the app, until a test lets it refuse something. A trigger can only refuse a write. This also refuses a
 * read, as a damaged file does, or Room when it has closed a query too early.
 */
class RefusingDriver(private val driver: SQLiteDriver = BundledSQLiteDriver()) : SQLiteDriver {
    /**
     * Which queries fail from now on. It gets their text, and the texts that they ask for, such as a date. What a screen
     * follows can ask at any time, so a test should refuse nothing else than what it is about.
     */
    @Volatile var refuses: (sql: String, asksFor: Collection<String>) -> Boolean =
        { _, _ -> false }

    override fun open(fileName: String): SQLiteConnection {
        val connection = driver.open(fileName)
        return object : SQLiteConnection by connection {
            override fun prepare(sql: String) = refusing(sql, connection.prepare(sql))
        }
    }

    // Not when it is prepared, because Room uses most queries again
    private fun refusing(sql: String, statement: SQLiteStatement) =
        object : SQLiteStatement by statement {
            private val texts = mutableMapOf<Int, String>()

            override fun bindText(index: Int, value: String) {
                texts[index] = value
                statement.bindText(index, value)
            }

            override fun step(): Boolean {
                if (refuses(sql, texts.values)) {
                    throwSQLiteException(SQLITE_IOERR, "Refused by the test")
                }
                return statement.step()
            }
        }
}

/** What SQLite says when it cannot read or write the file. */
private const val SQLITE_IOERR = 10
