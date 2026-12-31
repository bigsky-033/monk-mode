package com.bigsky033.monkmode.gymlog.data

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** The name is stored as text, so renaming one in the code loses the user's choice. */
enum class Theme { Light, Dark, SameAsPhone }

/** With the tag that Android knows the language by. */
enum class Language(val tag: String) { SameAsPhone(""), Korean("ko"), English("en") }

/** What the user chose on the Settings tab. None of it is part of a Backup. */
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

    private suspend fun change(change: (MutablePreferences) -> Unit) {
        file.edit { change(it) }
        saves.update { it + 1 }
    }

    /**
     * Not in the file. Android 13 and newer keep it together with the one in the phone's own settings,
     * where it can also change. On older versions, AppCompat keeps it. Works only while a screen is open.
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
