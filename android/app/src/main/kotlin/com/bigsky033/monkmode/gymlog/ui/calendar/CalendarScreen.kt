package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.MainButton
import com.bigsky033.monkmode.gymlog.ui.MessageBar
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle
import com.bigsky033.monkmode.gymlog.ui.hasJustChanged
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CalendarScreen(viewModel: CalendarViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    LifecycleStartEffect(viewModel) {
        viewModel.comeToFront()
        onStopOrDispose { }
    }
    // Another tab takes over at once, but this screen only stops when it is out of sight. In between, the phone can be
    // turned, or the user can come back.
    LifecycleResumeEffect(viewModel) {
        viewModel.comeToFront()
        onPauseOrDispose {
            // When the phone is turned, Android only creates the screen again
            if (activity?.isChangingConfigurations != true) viewModel.leave()
        }
    }

    val message by viewModel.message.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        if (state != CalendarState.Loading) Day(state, viewModel)
        MessageBar(
            message = message,
            onUndo = viewModel::undo,
            onTimeout = viewModel::closeMessage,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun Day(state: CalendarState, viewModel: CalendarViewModel) {
    // Such as after Finish: the second tap of a double tap would land on something else
    val isNew = hasJustChanged(state::class)
    Column(Modifier.ignoreTaps(isNew)) {
        when (state) {
            CalendarState.Loading -> Unit

            is CalendarState.NoWorkout -> {
                ScreenTitle(dateText(state.date))
                MainButton(
                    text = stringResource(R.string.calendar_start_empty),
                    onClick = viewModel::startEmpty,
                    modifier = Modifier.padding(16.dp)
                )
            }

            is CalendarState.Logging -> {
                ScreenTitle(dateText(state.date)) { FinishButton(viewModel::finish) }
                LoggingView(state, viewModel)
            }

            is CalendarState.Reading -> {
                ScreenTitle(dateText(state.date))
                ReadingView(state.entries)
            }
        }
    }
}

/** Above the Workout, so that it stays when that one scrolls. */
@Composable
private fun FinishButton(onFinish: () -> Unit) {
    val focus = LocalFocusManager.current
    Button(
        onClick = {
            // The number is saved already. This closes the keyboard, also when there is nothing to finish.
            focus.clearFocus()
            onFinish()
        },
        modifier = Modifier.padding(end = 8.dp)
    ) {
        Text(stringResource(R.string.finish))
    }
}

/** In the language of the app, which can differ from the one of the phone. */
@Composable
private fun dateText(date: LocalDate): String {
    val locale = Locale.forLanguageTag(stringResource(R.string.language_tag))
    return date.format(DateTimeFormatter.ofPattern(stringResource(R.string.date_pattern), locale))
}
