package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Longer than what a finger does by accident, and short enough for a thumb. */
private val SwipeLength = 80.dp

/**
 * Calls [onLeft] or [onRight] when one finger has gone clearly to that side and is lifted.
 *
 * It takes the movement only once that is clear. Until then, everything under the finger works as without it. What
 * something else takes first, such as a scroll or Android's gesture for Back, is never a swipe.
 */
fun Modifier.onSwipe(onLeft: () -> Unit, onRight: () -> Unit): Modifier =
    pointerInput(onLeft, onRight) {
        awaitEachGesture {
            val start = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial).position
            var isTaken = false
            while (true) {
                // Before anything under the finger sees it
                val finger = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                if (finger == null || finger.isConsumed) break
                val way = finger.position - start
                // As far as something else needs at the least to take a movement, and once more to be sure
                isTaken = isTaken || way.isSideways(atLeast = viewConfiguration.touchSlop * 2)
                if (isTaken) finger.consume()
                if (!finger.pressed) {
                    if (isTaken && way.isSideways(atLeast = SwipeLength.toPx())) {
                        if (way.x < 0) onLeft() else onRight()
                    }
                    break
                }
                awaitPointerEvent(PointerEventPass.Final)
                if (!isTaken && finger.isConsumed) break
            }
        }
    }

private fun Offset.isSideways(atLeast: Float) = abs(x) >= atLeast && abs(x) >= abs(y) * 2
