package com.bigsky033.monkmode.gymlog.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A library in the app. */
data class Library(
    /** The group and the name, such as `androidx.core:core`. */
    val name: String,
    val version: String,
    /** The name of its license, or the names of all if it has several. Always in English. */
    val license: String,
    /** The license text, and everything else that must be passed on with the library. */
    val texts: List<String>
)

/** The libraries in the app. The task `listLicenses` of the build writes the file. */
class LibraryList @Inject constructor(@param:ApplicationContext private val context: Context) {
    suspend fun read(): List<Library> = withContext(Dispatchers.IO) {
        val json = context.assets.open("licenses.json").use { it.readBytes().decodeToString() }
        val file = Json.decodeFromString<LicensesFile>(json)
        file.libraries.map { library ->
            Library(
                name = library.name,
                version = library.version,
                license = library.license,
                texts = library.texts.map(file.texts::get)
            )
        }
    }
}

@Serializable
private class LicensesFile(val libraries: List<Entry>, val texts: List<String>) {
    /** Here, [texts] are positions in the list of all texts. */
    @Serializable
    class Entry(val name: String, val version: String, val license: String, val texts: List<Int>)
}
