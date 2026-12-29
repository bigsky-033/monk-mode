package com.bigsky033.monkmode.app

import android.content.ContextWrapper
import androidx.appcompat.app.AppCompatDelegate
import androidx.datastore.preferences.preferencesDataStoreFile
import com.bigsky033.monkmode.gymlog.data.SettingsStore
import com.bigsky033.monkmode.gymlog.data.Theme
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MonkModeApplicationTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = RuntimeEnvironment.getApplication() as MonkModeApplication

    @Test
    fun `knows the chosen theme before the first screen opens`() {
        runBlocking { app.settings.saveTheme(Theme.Dark) }

        app.onCreate()

        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppCompatDelegate.getDefaultNightMode())
    }

    @Test
    fun `opens in the light theme when the settings file is damaged`() =
        assertOpensInLightTheme { it.writeText("damaged") }

    @Test
    fun `opens in the light theme when a damaged settings file cannot be replaced`() =
        assertOpensInLightTheme {
            it.writeText("damaged")
            // DataStore writes to this path first. The folder makes that fail, like a full disk.
            it.resolveSibling("${it.name}.tmp/full").mkdirs()
        }

    @Test
    fun `opens in the light theme when the settings file cannot be read`() =
        assertOpensInLightTheme { it.mkdir() }

    /** Starts the app again, with a settings file that [prepare] has put there. */
    private fun assertOpensInLightTheme(prepare: (File) -> Unit) {
        val phone = object : ContextWrapper(app) {
            override fun getApplicationContext() = this
            override fun getFilesDir() = folder.root
        }
        val file = phone.preferencesDataStoreFile("settings")
        file.parentFile?.mkdirs()
        prepare(file)
        app.settings = SettingsStore(SettingsModule.settingsFile(phone), WriteQueue())
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)

        app.onCreate()

        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.getDefaultNightMode())
    }
}
