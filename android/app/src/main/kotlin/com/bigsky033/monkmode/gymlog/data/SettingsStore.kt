package com.bigsky033.monkmode.gymlog.data

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** The name is stored as text, so renaming one in the code loses the user's choice. */
enum class Theme { Light, Dark, SameAsPhone }

/** With the tag that Android knows the language by. */
enum class Language(val tag: String) { SameAsPhone(""), Korean("ko"), English("en") }

/**
 * What the user chose on the Settings tab, when the Rest Timer was started, and how the last Automatic Backup went. None of
 * it is part of a Backup.
 */
@Singleton
class SettingsStore @Inject constructor(
    private val file: DataStore<Preferences>,
    private val writes: WriteQueue
) {
    private val saves = MutableStateFlow(0)

    /**
     * Empty when the file cannot be read, because the app must open all the same. That ends the flow of
     * the file, so each save starts a new one.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val content: Flow<Preferences> = saves.flatMapLatest {
        file.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }
    }

    val theme: Flow<Theme> = content
        .map { saved -> Theme.entries.find { it.name == saved[themeKey] } ?: Theme.Light }
        .distinctUntilChanged()

    suspend fun saveTheme(theme: Theme): Result<Unit> =
        writes.run { change { it[themeKey] = theme.name } }

    /** Null while the Rest Timer is stopped. */
    val restStart: Flow<Instant?> = content
        .map { saved -> saved[restStartKey]?.let(Instant::ofEpochMilli) }
        .distinctUntilChanged()

    /**
     * Stores what [next] makes of [restStart]. It is only asked when all writes before this one are done. So the last
     * change counts, however long the others take.
     */
    suspend fun changeRestStart(next: suspend (start: Instant?) -> Instant?): Result<Unit> =
        writes.run {
            val before = restStart.first()
            // Without a change there is no write, because that could fail for nothing
            when (val after = next(before)) {
                before -> Unit
                null -> change { it.remove(restStartKey) }
                else -> change { it[restStartKey] = after.toEpochMilli() }
            }
        }

    val backup: Flow<BackupStatus> = content.map { it.toBackupStatus() }.distinctUntilChanged()

    /**
     * [backup] as it is now, for a decision about files of the user. Null when the file cannot be read, because then nobody
     * knows whether there is a folder.
     */
    suspend fun findBackup(): BackupStatus? = file.data
        .map<Preferences, BackupStatus?> { it.toBackupStatus() }
        .catch { if (it is IOException) emit(null) else throw it }
        .first()

    /** Another folder starts without the past of the one before. The same one again keeps it. */
    suspend fun saveBackupFolder(folder: ChosenFolder): Result<Unit> = writes.run {
        change {
            val before = it.toBackupStatus()
            val isSame = before.folder?.address == folder.address
            it.store(if (isSame) before.copy(folder = folder) else BackupStatus(folder))
        }
    }

    /** From now on, all files in the folder belong to somebody else. */
    suspend fun forgetBackupFiles(): Result<Unit> = writes.run {
        change {
            it.store(it.toBackupStatus().copy(files = emptyList(), unfinished = emptySet()))
        }
    }

    /** The user wants no Automatic Backups. So the app does not offer them again either. */
    suspend fun forgetBackupFolder(): Result<Unit> = writes.run {
        change {
            it.store(BackupStatus())
            it[backupOfferedKey] = true
        }
    }

    /** The user has not asked for this, so they do not hear of it when it fails. */
    suspend fun changeBackup(change: (BackupStatus) -> BackupStatus): Result<Unit> = runCatching {
        writes.read { change { it.store(change(it.toBackupStatus())) } }
    }

    /**
     * Returns whether to offer a choice of the folder now. This happens only once, whatever becomes of the question. So it
     * has to be stored before the user sees it. If that fails, the next time counts.
     */
    suspend fun offerBackupFolder(): Boolean = runCatching {
        writes.read {
            val saved = content.first()
            val isNew = saved[backupOfferedKey] != true && saved.toBackupStatus().folder == null
            if (isNew) change { it[backupOfferedKey] = true }
            isNew
        }
    }.getOrDefault(false)

    private suspend fun change(change: (MutablePreferences) -> Unit) {
        file.edit { change(it) }
        saves.update { it + 1 }
    }

    /**
     * Not in the file. Android 13 and newer keep it together with the one in the phone's own settings,
     * where it can also change. On older versions, AppCompat keeps it. Works only while a screen is open.
     *
     * It is the only setting that is saved without the [WriteQueue], because neither of the two says whether it was saved.
     */
    var language: Language
        get() {
            val tag = AppCompatDelegate.getApplicationLocales()[0]?.language.orEmpty()
            return Language.entries.find { it.tag == tag } ?: Language.English
        }
        set(language) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag))
        }
}

private val themeKey = stringPreferencesKey("theme")

/** In milliseconds since 1970. */
private val restStartKey = longPreferencesKey("restStart")

/** Whether the app has already offered to choose a folder for Automatic Backups. */
private val backupOfferedKey = booleanPreferencesKey("backupOffered")
