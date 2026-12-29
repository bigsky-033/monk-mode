package com.bigsky033.monkmode.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.bigsky033.monkmode.app.theme.nightMode
import com.bigsky033.monkmode.gymlog.data.SettingsStore
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Holds everything that lives as long as the app. */
@HiltAndroidApp
class MonkModeApplication : Application() {
    @Inject
    lateinit var settings: SettingsStore

    override fun onCreate() {
        super.onCreate()
        // Waits for the file, because the first picture already needs the chosen theme
        val theme = runBlocking { settings.theme.first() }
        AppCompatDelegate.setDefaultNightMode(theme.nightMode)
    }
}
