package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.MainButton
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle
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

    Column {
        when (val shown = state) {
            CalendarState.Loading -> Unit

            is CalendarState.NoWorkout -> {
                ScreenTitle(dateText(shown.date))
                MainButton(
                    text = stringResource(R.string.calendar_start_empty),
                    onClick = viewModel::startEmpty,
                    modifier = Modifier.padding(16.dp)
                )
            }

            is CalendarState.Logging -> {
                ScreenTitle(dateText(shown.date))
                LoggingView(shown, viewModel)
            }

            is CalendarState.Reading -> {
                ScreenTitle(dateText(shown.date))
                ReadingView(shown.entries)
            }
        }
    }
}

/** In the language of the app, which can differ from the one of the phone. */
@Composable
private fun dateText(date: LocalDate): String {
    val locale = Locale.forLanguageTag(stringResource(R.string.language_tag))
    return date.format(DateTimeFormatter.ofPattern(stringResource(R.string.date_pattern), locale))
}
