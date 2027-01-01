package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import kotlinx.coroutines.delay

private const val SHOWN_MILLIS = 2_200L
private const val SHOWN_WITH_UNDO_MILLIS = 6_000L

/** What a screen leaves empty at its end, so that a message does not hide its last button. Enough for two lines. */
@Composable
fun spaceForMessage(): Dp {
    val style = MaterialTheme.typography.bodyLarge
    // Android enlarges a small size more than a large one. A line grows with its letters, not with its own size.
    val letters = with(LocalDensity.current) { style.fontSize.toDp() }
    val line = letters * (style.lineHeight.value / style.fontSize.value)
    return 40.dp + line * 2
}

/**
 * Shows the [message] in front of a screen, at its bottom. After a few seconds, it asks with [onTimeout] to take it away.
 * They only count while nothing is in front of it, such as a dialog.
 *
 * Whoever makes the message also takes it away at the next change. So Undo can never remove newer work.
 *
 * The bird sits on a message that has one, if [hasRoomForBird] allows it. That gets the upper end of the bird, in pixels
 * from the top of the app.
 */
@Composable
fun MessageBar(
    message: Message?,
    onUndo: (Message) -> Unit,
    onTimeout: (Message) -> Unit,
    modifier: Modifier = Modifier,
    hasRoomForBird: (top: Float) -> Boolean = { false }
) {
    var last by remember { mutableStateOf(message) }
    val time = shownMillis(hasUndo = message?.undo != null)
    val doubleTap = LocalViewConfiguration.current.doubleTapTimeoutMillis
    val isInFront = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(message, isInFront) {
        if (message != null) {
            last = message
            if (!isInFront) return@LaunchedEffect
            delay(time)
            onTimeout(message)
        } else {
            if (last?.undo != null) delay(doubleTap)
            last = null
        }
    }
    val shown = message ?: last ?: return
    // Still there for a moment, but not visible. Otherwise the second tap of a double tap on Undo would land on what is
    // behind it, such as the tick of a Set.
    val gone = Modifier.alpha(0f).ignoreTaps(true).clearAndSetSemantics { }
    val title = stringResource(R.string.message)
    UnderBird(
        hasBird = message?.hasBird == true,
        hasRoom = hasRoomForBird,
        modifier = modifier.padding(16.dp).widthIn(max = 600.dp)
    ) {
        // Not a Snackbar. With a large text, that one moves two lines up to its edge.
        Surface(
            modifier = Modifier
                .then(if (message == null) gone else Modifier)
                // A screen reader says it as soon as it is there
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    paneTitle = title
                },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.inverseSurface,
            shadowElevation = 6.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(shown.text),
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
                shown.undo?.let { UndoButton(onClick = { onUndo(shown) }) }
            }
        }
    }
}

/** The bird sits on the end of the [bar], and everything is as large as without it. */
@Composable
private fun UnderBird(
    hasBird: Boolean,
    hasRoom: (top: Float) -> Boolean,
    modifier: Modifier,
    bar: @Composable () -> Unit
) {
    Layout(
        contents = listOf({ if (hasBird) Bird(BirdPose.Cheering) }, bar),
        modifier = modifier
    ) { (birds, bars), constraints ->
        val below = bars.single().measure(constraints)
        val above = birds.map { it.measure(Constraints()) }
        layout(below.width, below.height) {
            val top = coordinates?.positionInRoot()?.y
            above.forEach {
                // Its feet are behind the bar
                val y = 9.dp.roundToPx() - it.height
                // Compose places it again as soon as the top is known
                if (top != null && hasRoom(top + y)) {
                    it.place(below.width - it.width - 16.dp.roundToPx(), y)
                }
            }
            below.place(0, 0)
        }
    }
}

@Composable
private fun UndoButton(onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.inversePrimary
    TextButton(onClick, colors = ButtonDefaults.textButtonColors(contentColor = color)) {
        Text(stringResource(R.string.undo), style = MaterialTheme.typography.titleMedium)
    }
}

/** Longer for a user who has told the phone to need more time. */
@Composable
private fun shownMillis(hasUndo: Boolean): Long {
    val millis = if (hasUndo) SHOWN_WITH_UNDO_MILLIS else SHOWN_MILLIS
    return LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        originalTimeoutMillis = millis,
        containsText = true,
        containsControls = hasUndo
    ) ?: millis
}
