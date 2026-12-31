package com.bigsky033.monkmode.gymlog.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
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

    @Test
    fun `a choice reports that it was not saved when the file cannot be read`() = runTest {
        path.mkdir()
        val writes = WriteQueue()

        val result = SettingsStore(openFile(), writes).saveTheme(Theme.Dark)

        assertTrue(result.isFailure)
        assertEquals(result.exceptionOrNull(), writes.failure.value)
    }

    @Test
    fun `a choice shows at once when the file can be used again`() = runTest {
        path.mkdir()
        val settings = SettingsStore(openFile(), WriteQueue())
        val theme = settings.theme.stateIn(backgroundScope)
        assertEquals(Theme.Light, theme.value)

        path.delete()
        settings.saveTheme(Theme.Dark).getOrThrow()

        theme.first { it == Theme.Dark }
    }

    @Test
    fun `the start of a rest is still known after a restart, and next to the theme`() = runTest {
        val beforeRestart = CoroutineScope(coroutineContext + Job())
        with(SettingsStore(openFile(beforeRestart), WriteQueue())) {
            assertNull(restStart.first())
            saveTheme(Theme.Dark)
            changeRestStart { start }
        }
        beforeRestart.coroutineContext.job.cancelAndJoin()

        val settings = SettingsStore(openFile(), WriteQueue())
        assertEquals(start, settings.restStart.first())
        settings.changeRestStart { null }.getOrThrow()
        assertNull(settings.restStart.first())
        assertEquals(Theme.Dark, settings.theme.first())
    }

    @Test
    fun `whether the rest goes on is only asked after the writes before it`() = runTest {
        val writes = WriteQueue()
        val settings = SettingsStore(openFile(), writes)
        settings.changeRestStart { start }
        var goesOn = false
        val mayEnd = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) {
            writes.run {
                mayEnd.await()
                goesOn = true
            }
        }

        val change = async(start = CoroutineStart.UNDISPATCHED) {
            settings.changeRestStart { rest -> rest.takeIf { goesOn } }
        }
        mayEnd.complete(Unit)

        change.await().getOrThrow()
        assertEquals(start, settings.restStart.first())
    }

    @Test
    fun `nothing is written when the rest stays as it is`() = runTest {
        path.mkdir()
        val settings = SettingsStore(openFile(), WriteQueue())

        // It cannot be written, so only what needs no write can succeed
        assertTrue(settings.changeRestStart { start }.isFailure)
        assertTrue(settings.changeRestStart { it }.isSuccess)
    }

    private val start = Instant.parse("2027-01-04T18:00:00.250Z")

    private val path get() = folder.root.resolve("settings.preferences_pb")

    private fun TestScope.openFile(scope: CoroutineScope = backgroundScope) =
        PreferenceDataStoreFactory.create(scope = scope) { path }
}
