package com.bigsky033.monkmode.gymlog.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The file of [SettingsStore] for a test that does not need a real one. Nothing is left of it after the test. */
class InMemorySettings : DataStore<Preferences> {
    override val data = MutableStateFlow(emptyPreferences())
    private val turn = Mutex()

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
        turn.withLock { transform(data.value).also { data.value = it } }
}
