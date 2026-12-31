package com.bigsky033.monkmode.gymlog.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** What [SettingsStore] keeps of Automatic Backups. */
class BackupStatusTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val chosen = ChosenFolder("content://test/tree/Backups", "Backups")
    private val full = BackupStatus(
        chosen,
        lastSaved = Instant.parse("2030-05-14T19:32:00.250Z"),
        trouble = BackupTrouble.FolderLost,
        files = listOf("content://test/c", "content://test/a", "content://test/b"),
        unfinished = setOf("content://test/a", "content://test/b")
    )

    @Test
    fun `everything is still known after a restart, and next to the theme`() = runTest {
        val beforeRestart = CoroutineScope(coroutineContext + Job())
        with(SettingsStore(openFile(beforeRestart), WriteQueue())) {
            assertEquals(BackupStatus(), backup.first())
            saveTheme(Theme.Dark)
            changeBackup { full }.getOrThrow()
        }
        beforeRestart.coroutineContext.job.cancelAndJoin()

        val settings = SettingsStore(openFile(), WriteQueue())
        assertEquals(full, settings.backup.first())
        settings.changeBackup { BackupStatus() }.getOrThrow()
        assertEquals(BackupStatus(), settings.backup.first())
        assertEquals(Theme.Dark, settings.theme.first())
    }

    @Test
    fun `another folder starts without the past of the one before`() = runTest {
        val settings = SettingsStore(openFile(), WriteQueue())
        settings.changeBackup { full }.getOrThrow()

        val other = ChosenFolder("content://test/tree/Other", "Other")
        settings.saveBackupFolder(other).getOrThrow()

        assertEquals(BackupStatus(other), settings.backup.first())
    }

    @Test
    fun `the same folder again keeps its past, also with a new name`() = runTest {
        val settings = SettingsStore(openFile(), WriteQueue())
        settings.changeBackup { full }.getOrThrow()

        val renamed = chosen.copy(name = "Gym")
        settings.saveBackupFolder(renamed).getOrThrow()

        assertEquals(full.copy(folder = renamed), settings.backup.first())
    }

    @Test
    fun `forgets only the files`() = runTest {
        val settings = SettingsStore(openFile(), WriteQueue())
        settings.changeBackup { full }.getOrThrow()

        settings.forgetBackupFiles().getOrThrow()

        val expected = full.copy(files = emptyList(), unfinished = emptySet())
        assertEquals(expected, settings.backup.first())
    }

    @Test
    fun `without a folder nothing is left, and it is not offered again`() = runTest {
        val settings = SettingsStore(openFile(), WriteQueue())
        settings.changeBackup { full }.getOrThrow()

        settings.forgetBackupFolder().getOrThrow()

        assertEquals(BackupStatus(), settings.backup.first())
        assertFalse(settings.offerBackupFolder())
    }

    @Test
    fun `a trouble that this version of the app does not know stays a trouble`() = runTest {
        val file = openFile()
        file.edit { it[stringPreferencesKey("backupTrouble")] = "Sunburn" }

        val status = SettingsStore(file, WriteQueue()).backup.first()

        assertEquals(BackupTrouble.NotSaved, status.trouble)
    }

    @Test
    fun `the folder is offered only once, also after a restart`() = runTest {
        val beforeRestart = CoroutineScope(coroutineContext + Job())
        with(SettingsStore(openFile(beforeRestart), WriteQueue())) {
            assertTrue(offerBackupFolder())
            assertFalse(offerBackupFolder())
        }
        beforeRestart.coroutineContext.job.cancelAndJoin()

        assertFalse(SettingsStore(openFile(), WriteQueue()).offerBackupFolder())
    }

    @Test
    fun `the folder is not offered to somebody who has chosen one`() = runTest {
        val settings = SettingsStore(openFile(), WriteQueue())
        settings.saveBackupFolder(chosen).getOrThrow()

        assertFalse(settings.offerBackupFolder())
    }

    @Test
    fun `only the choice of the user says that it was not saved`() = runTest {
        path.mkdir()
        val writes = WriteQueue()
        val settings = SettingsStore(openFile(), writes)

        // Otherwise it would come again after each Finish
        assertFalse(settings.offerBackupFolder())
        assertTrue(settings.changeBackup { full }.isFailure)
        assertNull(writes.failure.value)

        assertTrue(settings.saveBackupFolder(chosen).isFailure)
        assertNotNull(writes.failure.value)
    }

    private val path get() = folder.root.resolve("settings.preferences_pb")

    private fun TestScope.openFile(scope: CoroutineScope = backgroundScope) =
        PreferenceDataStoreFactory.create(scope = scope) { path }
}
