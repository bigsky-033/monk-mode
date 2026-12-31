package com.bigsky033.monkmode.gymlog.data

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * It is already open. A test can cancel its first query, and if that one had to open the database, Room would lose the only
 * connection, and with it all tables. In the app, they are in a file, which the next connection opens again.
 */
fun inMemoryDatabase(): GymLogDatabase = Room.inMemoryDatabaseBuilder<GymLogDatabase>().open()
    .also { runBlocking { it.useReaderConnection { } } }

fun openDatabase(file: File): GymLogDatabase =
    Room.databaseBuilder<GymLogDatabase>(file.path).open()

inline fun <T> GymLogDatabase.use(block: (GymLogDatabase) -> T): T = try {
    block(this)
} finally {
    close()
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
