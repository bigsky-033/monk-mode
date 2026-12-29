package com.bigsky033.monkmode.gymlog.data

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The name is stored as text, so renaming one in the code loses the user's choice. */
enum class Theme { Light, Dark, SameAsPhone }

/** With the tag that Android knows the language by. */
enum class Language(val tag: String) { SameAsPhone(""), Korean("ko"), English("en") }

/** What the user chose on the Settings tab. None of it is part of a Backup. */
class SettingsStore @Inject constructor(
    private val file: DataStore<Preferences>,
    private val writes: WriteQueue
) {
    val theme: Flow<Theme> = file.data
        .map { saved -> Theme.entries.find { it.name == saved[themeKey] } ?: Theme.Light }
        .distinctUntilChanged()

    suspend fun saveTheme(theme: Theme): Result<Unit> =
        writes.run<Unit> { file.edit { it[themeKey] = theme.name } }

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
