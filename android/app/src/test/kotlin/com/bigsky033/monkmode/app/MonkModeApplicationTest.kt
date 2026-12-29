package com.bigsky033.monkmode.app

import androidx.appcompat.app.AppCompatDelegate
import com.bigsky033.monkmode.gymlog.data.Theme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MonkModeApplicationTest {
    private val app = RuntimeEnvironment.getApplication() as MonkModeApplication

    @Test
    fun `knows the chosen theme before the first screen opens`() {
        runBlocking { app.settings.saveTheme(Theme.Dark) }

        app.onCreate()

        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppCompatDelegate.getDefaultNightMode())
    }
}
