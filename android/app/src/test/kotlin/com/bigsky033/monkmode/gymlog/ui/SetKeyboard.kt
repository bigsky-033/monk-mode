package com.bigsky033.monkmode.gymlog.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Tells the app what Android says when the keyboard opens or closes. Robolectric has no keyboard. */
fun AndroidComposeTestRule<*, out ComponentActivity>.setKeyboard(isOpen: Boolean) {
    val height = if (isOpen) 300 else 0
    val insets = WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
        .setVisible(WindowInsetsCompat.Type.ime(), isOpen)
        .build()
    runOnIdle { ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, insets) }
}
