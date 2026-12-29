package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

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

/**
 * Whether the keyboard is closing, or was still there a moment ago. The second tap of a double tap on its Done key then
 * lands on what was below it.
 */
@Composable
fun hasKeyboardJustClosed(): Boolean {
    val isOpen = isKeyboardOpen()
    var wasOpen by remember { mutableStateOf(false) }
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    val doubleTap = LocalViewConfiguration.current.doubleTapTimeoutMillis
    LaunchedEffect(isOpen) {
        if (wasOpen && !isOpen) {
            snapshotFlow { keyboard.getBottom(density) }.first { it == 0 }
            delay(doubleTap)
        }
        wasOpen = isOpen
    }
    return wasOpen && !isOpen
}
