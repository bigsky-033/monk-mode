package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity

/** Whether the keyboard is on the screen to stay. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun isKeyboardOpen(): Boolean {
    val density = LocalDensity.current
    // While it moves out, it is still visible, but the user can already tap what is below it
    val isClosing = WindowInsets.imeAnimationSource.getBottom(density) > 0 &&
        WindowInsets.imeAnimationTarget.getBottom(density) == 0
    return WindowInsets.isImeVisible && !isClosing
}
