package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.delay

/**
 * While [isActive], nothing inside reacts to a tap. It still reacts to a screen reader, and to a finger that scrolls or
 * swipes, because nobody does that by accident with the second tap of a double tap.
 */
fun Modifier.ignoreTaps(isActive: Boolean): Modifier = if (!isActive) {
    this
} else {
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes
                    .filter { it.pressed != it.previousPressed }
                    .forEach { it.consume() }
            }
        }
    }
}

/**
 * Whether [content] was different a moment ago. If something has moved because of it, the second tap of a double tap
 * lands on something else.
 */
@Composable
fun hasJustChanged(content: Any?): Boolean {
    var settled by remember { mutableStateOf(content) }
    val doubleTap = LocalViewConfiguration.current.doubleTapTimeoutMillis
    LaunchedEffect(content) {
        if (settled != content) delay(doubleTap)
        settled = content
    }
    return settled != content
}

/** Whether this has come on screen only a moment ago. The second tap of a double tap can land on it. */
@Composable
fun hasJustOpened(): Boolean {
    var isNew by remember { mutableStateOf(true) }
    val doubleTap = LocalViewConfiguration.current.doubleTapTimeoutMillis
    LaunchedEffect(Unit) {
        delay(doubleTap)
        isNew = false
    }
    return isNew
}
