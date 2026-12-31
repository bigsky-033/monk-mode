package com.bigsky033.monkmode.gymlog.ui

import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Tells the app what Android says when the keyboard opens or closes. Robolectric has no keyboard. A sheet has a [window]
 * of its own.
 */
fun AndroidComposeTestRule<*, out ComponentActivity>.setKeyboard(
    isOpen: Boolean,
    window: Window = activity.window
) {
    val height = if (isOpen) KEYBOARD_HEIGHT else 0
    val insets = WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
        .setVisible(WindowInsetsCompat.Type.ime(), isOpen)
        .build()
    runOnIdle { ViewCompat.dispatchApplyWindowInsets(window.decorView, insets) }
}

const val KEYBOARD_HEIGHT = 300
