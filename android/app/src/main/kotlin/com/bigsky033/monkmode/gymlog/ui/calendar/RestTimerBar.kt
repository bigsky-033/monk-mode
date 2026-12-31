package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.MinutesAndSeconds
import com.bigsky033.monkmode.gymlog.ui.hasJustChanged
import com.bigsky033.monkmode.gymlog.ui.hasJustOpened
import com.bigsky033.monkmode.gymlog.ui.hasKeyboardJustClosed
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps

/**
 * The Rest Timer, for below a Workout in progress. It asks for the time by itself, so that nothing else is drawn again
 * each second, and nothing counts while it is not there.
 */
@Composable
fun RestTimerBar(viewModel: CalendarViewModel) {
    val state by viewModel.restTimer.collectAsStateWithLifecycle()
    val isRunning = state?.isRunning == true
    val colors = MaterialTheme.colorScheme
    val background = if (isRunning) colors.primaryContainer else colors.surfaceContainer
    Surface(
        color = background,
        contentColor = if (isRunning) colors.onPrimaryContainer else colors.onSurface
    ) {
        Column {
            HorizontalDivider(color = if (isRunning) background else colors.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Until the file is read, nobody knows whether it runs
                state?.let {
                    RestTime(it.time, Modifier.weight(1f))
                    StartOrStop(isRunning, viewModel)
                }
            }
        }
    }
}

@Composable
private fun RestTime(time: MinutesAndSeconds, modifier: Modifier) {
    val spokenTime = stringResource(R.string.rest_timer_time, time.spokenText())
    Text(
        text = time.text,
        // Not as a description. TalkBack would say that one again each second, as long as it is on the time.
        modifier = modifier.clearAndSetSemantics { text = AnnotatedString(spokenTime) },
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
    )
}

@Composable
private fun StartOrStop(isRunning: Boolean, viewModel: CalendarViewModel) {
    val colors = MaterialTheme.colorScheme
    val description =
        stringResource(
            if (isRunning) R.string.rest_timer_stop_spoken else R.string.rest_timer_start_spoken
        )
    // The second tap of a double tap must not stop what the first one has started. It can also come from what was here
    // before, such as Undo or the Done key.
    val hasChanged = hasJustChanged(isRunning)
    val isNew = hasJustOpened()
    val hasKeyboardClosed = hasKeyboardJustClosed()
    // Only now, because || would skip some of them. They would start anew, and also ignore a tap that means something.
    val isSecondTap = hasChanged || isNew || hasKeyboardClosed
    OutlinedButton(
        onClick = if (isRunning) viewModel::stopRestTimer else viewModel::startRestTimer,
        modifier = Modifier.ignoreTaps(isSecondTap).heightIn(min = 48.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (isRunning) colors.onPrimaryContainer else colors.primary
        ),
        border = BorderStroke(1.dp, if (isRunning) colors.onPrimaryContainer else colors.outline)
    ) {
        Text(
            text = stringResource(
                if (isRunning) R.string.rest_timer_stop else R.string.rest_timer_start
            ),
            modifier = Modifier.semantics { contentDescription = description }
        )
    }
}
