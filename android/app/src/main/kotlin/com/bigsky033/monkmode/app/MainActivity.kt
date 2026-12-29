package com.bigsky033.monkmode.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.bigsky033.monkmode.app.theme.MonkModeTheme
import dagger.hilt.android.AndroidEntryPoint

/** Extends [AppCompatActivity] because the language setting needs it. */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        show(darkTheme = false)
    }

    /** The icons in the system bars follow the theme of the app, and not the one of the phone. */
    internal fun show(darkTheme: Boolean) {
        val bars = if (darkTheme) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            MonkModeTheme(darkTheme) {
                MonkModeApp()
            }
        }
    }
}
