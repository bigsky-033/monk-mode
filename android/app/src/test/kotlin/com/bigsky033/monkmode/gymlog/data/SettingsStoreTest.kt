package com.bigsky033.monkmode.gymlog.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class SettingsStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `the theme is light until another one is chosen`() = runTest {
        val settings = SettingsStore(openFile(), WriteQueue())
        assertEquals(Theme.Light, settings.theme.first())

        settings.saveTheme(Theme.Dark)

        assertEquals(Theme.Dark, settings.theme.first())
    }

    @Test
    fun `the theme is still set after a restart`() = runTest {
        val beforeRestart = CoroutineScope(coroutineContext + Job())
        SettingsStore(openFile(beforeRestart), WriteQueue()).saveTheme(Theme.SameAsPhone)
        beforeRestart.coroutineContext.job.cancelAndJoin()

        assertEquals(Theme.SameAsPhone, SettingsStore(openFile(), WriteQueue()).theme.first())
    }

    @Test
    fun `a theme that this version of the app does not know becomes light`() = runTest {
        val file = openFile()
        file.edit { it[stringPreferencesKey("theme")] = "Sepia" }

        assertEquals(Theme.Light, SettingsStore(file, WriteQueue()).theme.first())
    }

    private fun TestScope.openFile(scope: CoroutineScope = backgroundScope) =
        PreferenceDataStoreFactory.create(scope = scope) {
            folder.root.resolve("settings.preferences_pb")
        }
}
