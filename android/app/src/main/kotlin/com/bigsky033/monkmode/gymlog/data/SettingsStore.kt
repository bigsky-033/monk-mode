package com.bigsky033.monkmode.gymlog.data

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
}

private val themeKey = stringPreferencesKey("theme")
