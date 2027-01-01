package com.bigsky033.monkmode.gymlog.data

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * It is already open. A test can cancel its first query, and if that one had to open the database, Room would lose the only
 * connection, and with it all tables. In the app, they are in a file, which the next connection opens again.
 *
 * Its queries run on [queries], and [driver] has the SQLite of the app, unless a test needs something else.
 */
fun inMemoryDatabase(
    queries: CoroutineDispatcher = Dispatchers.IO,
    driver: SQLiteDriver = BundledSQLiteDriver()
): GymLogDatabase = Room.inMemoryDatabaseBuilder<GymLogDatabase>()
    .setQueryCoroutineContext(queries)
    .open(WaitingDriver(driver = driver))
    .also { runBlocking { it.useReaderConnection { } } }

fun openDatabase(file: File, driver: SQLiteDriver = BundledSQLiteDriver()): GymLogDatabase =
    Room.databaseBuilder<GymLogDatabase>(file.path).open(WaitingDriver(driver = driver))

inline fun <T> GymLogDatabase.use(block: (GymLogDatabase) -> T): T = try {
    block(this)
} finally {
    close()
}

/** Everything that is stored, with every row of each table by its columns. A column that comes later is there, too. */
suspend fun GymLogDatabase.tables(): Map<String, List<Map<String, String?>>> {
    val names = rows("SELECT name FROM sqlite_master WHERE type = 'table'")
        .map { it.getValue("name").orEmpty() }
    return names.associateWith { rows("SELECT * FROM $it ORDER BY rowid") }
}

private suspend fun GymLogDatabase.rows(sql: String) = useReaderConnection { connection ->
    connection.usePrepared(sql) { row ->
        buildList {
            while (row.step()) {
                add(
                    (0 until row.getColumnCount()).associate {
                        row.getColumnName(it) to if (row.isNull(it)) null else row.getText(it)
                    }
                )
            }
        }
    }
}

/**
 * Creates [file] the way [version] of the database left it on a phone, and runs [inserts] on it.
 * The tables come from the schema that the build saved for this version. Opening the file with
 * [openDatabase] then runs the migrations, and Room checks that they lead to the tables of today.
 */
fun createDatabase(file: File, version: Int, vararg inserts: String) {
    val savedSchema = File("schemas/${GymLogDatabase::class.qualifiedName}/$version.json")
    val schema = Json.parseToJsonElement(savedSchema.readText()).jsonObject.getValue("database")
    val tables = schema.list("entities").flatMap { table ->
        val indices = table.jsonObject["indices"]?.jsonArray.orEmpty()
        (listOf(table) + indices).map {
            it.text("createSql").replace("\${TABLE_NAME}", table.text("tableName"))
        }
    }
    val setup = schema.list("setupQueries").map { it.jsonPrimitive.content }

    BundledSQLiteDriver().open(file.path).use { connection ->
        (tables + setup + inserts + "PRAGMA user_version = $version").forEach(connection::execSQL)
    }
}

private fun JsonElement.list(key: String) = jsonObject.getValue(key).jsonArray

private fun JsonElement.text(key: String) = jsonObject.getValue(key).jsonPrimitive.content
