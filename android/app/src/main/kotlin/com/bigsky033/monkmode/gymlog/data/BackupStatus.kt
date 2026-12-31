package com.bigsky033.monkmode.gymlog.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.time.Instant

/** What the app remembers of Automatic Backups. On a new phone, Android brings it back, but not the access to the folder. */
data class BackupStatus(
    /** Null until the user has chosen one. */
    val folder: ChosenFolder? = null,
    /** The last Backup in this folder has everything until then. */
    val lastSaved: Instant? = null,
    /** Why the last one did not work, until one does. */
    val trouble: BackupTrouble? = null,
    /**
     * The addresses of the files that this app has created in the folder, from the oldest to the newest. It deletes no
     * others. Another phone, or this app before it was installed again, can have saved Backups with such names, too.
     */
    val files: List<String> = emptyList(),
    /** Those of the [files] that the app has not found complete yet. Nobody knows what is in them. */
    val unfinished: Set<String> = emptySet()
)

/** The [address] is the one from Android's folder picker. */
data class ChosenFolder(val address: String, val name: String)

/** The name is stored as text. */
enum class BackupTrouble {
    /** The app does not get to the folder. It is gone, or the app has no access any more. */
    FolderLost,

    /** The folder is there, but it has not taken the file. */
    NotSaved,

    /** The phone has nothing to choose a folder with. */
    NoFolderPicker
}

internal fun Preferences.toBackupStatus() = BackupStatus(
    folder = this[addressKey]?.let { ChosenFolder(it, this[nameKey].orEmpty()) },
    lastSaved = this[lastSavedKey]?.let(Instant::ofEpochMilli),
    trouble = this[troubleKey]?.let { saved ->
        BackupTrouble.entries.find { it.name == saved } ?: BackupTrouble.NotSaved
    },
    files = this[filesKey]?.lines().orEmpty(),
    unfinished = this[unfinishedKey].orEmpty()
)

internal fun MutablePreferences.store(status: BackupStatus) {
    put(addressKey, status.folder?.address)
    put(nameKey, status.folder?.name)
    put(lastSavedKey, status.lastSaved?.toEpochMilli())
    put(troubleKey, status.trouble?.name)
    put(filesKey, status.files.ifEmpty { null }?.joinToString("\n"))
    put(unfinishedKey, status.unfinished.ifEmpty { null })
}

private fun <T> MutablePreferences.put(key: Preferences.Key<T>, value: T?) {
    if (value == null) remove(key) else set(key, value)
}

private val addressKey = stringPreferencesKey("backupFolder")
private val nameKey = stringPreferencesKey("backupFolderName")

/** In milliseconds since 1970. */
private val lastSavedKey = longPreferencesKey("lastBackup")
private val troubleKey = stringPreferencesKey("backupTrouble")

/** One in each line, because a set would not keep the order. */
private val filesKey = stringPreferencesKey("backupFiles")
private val unfinishedKey = stringSetPreferencesKey("unfinishedBackups")
