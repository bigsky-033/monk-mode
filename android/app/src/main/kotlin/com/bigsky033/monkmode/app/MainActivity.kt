package com.bigsky033.monkmode.app

import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.theme.MonkModeTheme
import com.bigsky033.monkmode.app.theme.nightMode
import com.bigsky033.monkmode.app.theme.splashScreen
import com.bigsky033.monkmode.gymlog.data.SettingsStore
import com.bigsky033.monkmode.gymlog.data.Theme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

/** Extends [AppCompatActivity] because the theme and the language setting need it. */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var settings: SettingsStore

    private var darkTheme by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Not the function of ComponentActivity: it brings back its first colors after each change
        WindowCompat.enableEdgeToEdge(window)
        updateColors()
        setContent {
            MonkModeTheme(darkTheme) {
                MonkModeApp()
            }
        }
        lifecycleScope.launch { settings.theme.collect(::use) }
    }

    /**
     * The colors change without creating the activity again, because the screen would be black in
     * between. For that, the manifest lists `uiMode`.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateColors()
    }

    /** The system bars and the window follow the theme of the app, and not the one of the phone. */
    private fun updateColors() {
        // AppCompat has already put the chosen theme here
        val nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        darkTheme = nightMode == Configuration.UI_MODE_NIGHT_YES
        window.setBackgroundDrawableResource(R.color.background)
        with(WindowCompat.getInsetsController(window, window.decorView)) {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }

    /** When this changes the colors, AppCompat calls [onConfigurationChanged]. */
    private fun use(theme: Theme) {
        AppCompatDelegate.setDefaultNightMode(theme.nightMode)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android remembers it for the next start
            splashScreen.setSplashScreenTheme(theme.splashScreen)
        }
    }
}
