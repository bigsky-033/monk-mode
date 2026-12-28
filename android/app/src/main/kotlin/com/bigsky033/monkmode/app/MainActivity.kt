package com.bigsky033.monkmode.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.bigsky033.monkmode.app.theme.MonkModeTheme

/** Extends [AppCompatActivity] because the language setting needs it. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark icons in the system bars, also on a phone in dark mode, because the theme is light
        val lightBars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = lightBars, navigationBarStyle = lightBars)
        setContent {
            MonkModeTheme {
                MonkModeApp()
            }
        }
    }
}
