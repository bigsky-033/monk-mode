package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.dropWhile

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

/**
 * Ignores the second tap of a double tap when the first one has led to another [screen]. Every other tap counts at
 * once, because the user already sees what is there.
 */
@Composable
fun Modifier.ignoreSecondTap(screen: Any): Modifier {
    val latestScreen by rememberUpdatedState(screen)
    return ignoreTaps(hasDialogJustLedTo(screen)).pointerInput(Unit) {
        var firstTap: PointerInputChange? = null
        var screenOfFirst: Any? = null
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
            val isSecond = latestScreen != screenOfFirst &&
                firstTap?.let { isDoubleTap(it, down) } == true
            if (isSecond) down.consume()
            screenOfFirst = latestScreen
            firstTap = waitForUpOrCancellation(PointerEventPass.Initial)
            if (isSecond) firstTap?.consume()
        }
    }
}

/** With the same limits as Android. Compose does not tell the one for the distance. */
private fun PointerInputScope.isDoubleTap(first: PointerInputChange, second: PointerInputChange) =
    second.uptimeMillis - first.uptimeMillis < viewConfiguration.doubleTapTimeoutMillis &&
        (second.position - first.position).getDistance() < 100.dp.toPx()

/** Whether a tap in a dialog or a sheet has led to this [screen] a moment ago. They have a window of their own. */
@Composable
private fun hasDialogJustLedTo(screen: Any): Boolean {
    val latestScreen by rememberUpdatedState(screen)
    val window = LocalWindowInfo.current
    val doubleTap = LocalViewConfiguration.current.doubleTapTimeoutMillis
    // The one below the dialog, until a moment after it has closed
    var screenBelow by remember { mutableStateOf<Any?>(null) }
    LaunchedEffect(window) {
        // The window of the app has no focus yet when it opens
        snapshotFlow { window.isWindowFocused }.dropWhile { !it }.collectLatest { hasFocus ->
            if (hasFocus) delay(doubleTap)
            screenBelow = if (hasFocus) null else latestScreen
        }
    }
    return screenBelow != null && screenBelow != screen
}
