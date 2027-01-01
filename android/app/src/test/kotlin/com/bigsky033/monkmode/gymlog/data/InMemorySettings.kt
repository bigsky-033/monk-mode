package com.bigsky033.monkmode.gymlog.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The file of [SettingsStore] for a test that does not need a real one. Nothing is left of it after the test. */
class InMemorySettings : DataStore<Preferences> {
    override val data = MutableStateFlow(emptyPreferences())
    private val turn = Mutex()

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
        turn.withLock { transform(data.value).also { data.value = it } }
}

/** The same [settings], but the next read fails when it [isFailing]. */
class FailingOnce(private val settings: DataStore<Preferences>) : DataStore<Preferences> {
    @Volatile var isFailing = false

    override val data = flow {
        if (isFailing) {
            isFailing = false
            throw IOException("Refused by the test")
        }
        emitAll(settings.data)
    }

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
        settings.updateData(transform)
}

/** The same [settings] while the phone has no free space. */
class FullStorage(private val settings: DataStore<Preferences>) : DataStore<Preferences> {
    var isFull = true

    override val data = settings.data

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
        if (isFull) throw IOException("No space left") else settings.updateData(transform)
}
