package com.bigsky033.monkmode.gymlog.ui.calendar

import android.icu.text.DisplayContext
import android.icu.text.RelativeDateTimeFormatter
import android.icu.util.ULocale
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.BirdPose
import com.bigsky033.monkmode.gymlog.ui.MessageBar
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle
import com.bigsky033.monkmode.gymlog.ui.hasJustChanged
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps
import com.bigsky033.monkmode.gymlog.ui.isKeyboardOpen
import com.bigsky033.monkmode.gymlog.ui.spaceForMessage
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun CalendarScreen(
    onHistory: (exerciseId: String) -> Unit,
    viewModel: CalendarViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    LifecycleStartEffect(viewModel) {
        viewModel.comeInSight()
        onStopOrDispose { viewModel.goOutOfSight() }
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
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isLow = maxHeight < 200.dp
        val isTyping = isKeyboardOpen()
        // Above the keyboard of a phone on its side. A small window without one needs all but the calendar.
        val isOnlyForField = isLow && isTyping
        val scroll = rememberCalendarScroll(hasCalendar = !isLow)
        // Without scrolling. Only known after everything was measured, so it is asked where something is placed.
        val isAllInSight = { scroll.maxValue == 0 }
        // In pixels from the top of the app
        var dateEnd by remember { mutableFloatStateOf(0f) }
        Column {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                (state as? CalendarState.OfDate)?.let {
                    CalendarAboveWorkout(
                        scroll = scroll,
                        height = maxHeight,
                        hasCalendar = !isLow,
                        calendar = { CalendarCard(it.calendar, viewModel) },
                        workout = {
                            SelectedDate(
                                state = it,
                                viewModel = viewModel,
                                onHistory = onHistory,
                                hasTitle = !isOnlyForField,
                                onDateEnd = { end -> dateEnd = end },
                                isAllInSight = isAllInSight
                            )
                        }
                    )
                }
                MessageBar(
                    message = message,
                    onUndo = viewModel::undo,
                    onTimeout = viewModel::closeMessage,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    // Otherwise, the bird would be in front of the date or the calendar
                    hasRoomForBird = { top -> isAllInSight() && top >= dateEnd }
                )
            }
            if (state is CalendarState.Logging && !isOnlyForField) RestTimerBar(viewModel)
        }
    }
}

@Composable
private fun SelectedDate(
    state: CalendarState.OfDate,
    viewModel: CalendarViewModel,
    onHistory: (exerciseId: String) -> Unit,
    hasTitle: Boolean,
    onDateEnd: (Float) -> Unit,
    isAllInSight: () -> Boolean
) {
    var askedDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    // Another date is shown now, such as after midnight. The question was not about that one.
    if (askedDate != state.date) askedDate = null
    var menuOf by rememberSaveable { mutableStateOf<String?>(null) }
    var swapOf by rememberSaveable { mutableStateOf<String?>(null) }
    val isLogging = state is CalendarState.Logging
    var routineFor by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    if (routineFor != state.date || !isLogging) routineFor = null
    var newRoutineFrom by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    if (newRoutineFrom != state.date || state !is CalendarState.Reading) newRoutineFrom = null
    val routineName = dateText(state.date, R.string.workout_routine_date_pattern)
    Column(
        // An accident between two Sets would be worse than no swipe at all
        if (isLogging) {
            Modifier
        } else {
            Modifier
                // Also where a short Workout leaves the screen empty
                .fillMaxSize()
                .onSwipe(
                    onLeft = viewModel::goToNextWorkout,
                    onRight = viewModel::goToPreviousWorkout
                )
        }
    ) {
        if (hasTitle) {
            DateTitle(
                state = state,
                viewModel = viewModel,
                onDelete = { askedDate = state.date },
                modifier = Modifier.onGloballyPositioned { onDateEnd(it.boundsInRoot().bottom) }
            )
        }
        // Apart from the title, where the arrows can be tapped several times quickly
        Column(Modifier.ignoreTaps(hasJustChanged(state::class))) {
            Workout(
                state = state,
                viewModel = viewModel,
                onMenu = { menuOf = it },
                onAddRoutine = { routineFor = state.date },
                onHistory = onHistory,
                onSaveAsRoutine = {
                    viewModel.newRoutine.start(routineName)
                    newRoutineFrom = state.date
                },
                onDelete = { askedDate = state.date },
                isAllInSight = isAllInSight
            )
        }
    }
    val logging = state as? CalendarState.Logging
    val entries = logging?.entries.orEmpty()
    LoggingMenu(
        entries = entries,
        id = menuOf,
        viewModel = viewModel,
        onHistory = onHistory,
        onSwap = { swapOf = it },
        onClose = { menuOf = null }
    )
    SwapSheet(entries, swapOf, viewModel, onClose = { swapOf = null })
    if (routineFor != null) {
        AddRoutineSheet(
            routines = logging?.routines.orEmpty(),
            onPick = viewModel::add,
            onClose = { routineFor = null }
        )
    }
    if (newRoutineFrom != null) SaveAsRoutineSheet(state.date, routineName, viewModel)
    if (askedDate != null) {
        DeleteWorkoutDialog(
            date = dateText(state.date),
            onConfirm = { viewModel.delete(state.date) },
            onClose = { askedDate = null }
        )
    }
}

@Composable
private fun DateTitle(
    state: CalendarState.OfDate,
    viewModel: CalendarViewModel,
    onDelete: () -> Unit,
    modifier: Modifier
) {
    val isLogging = state is CalendarState.Logging
    // Such as after Finish: the second tap of a double tap would land on something else
    Box(modifier.ignoreTaps(hasJustChanged(isLogging))) {
        // The same one for every date. Otherwise a screen reader would not notice that it has changed.
        ScreenTitle(
            text = dateText(state.date),
            shortText = dateText(state.date, R.string.date_pattern_short),
            // Today can be outside of the week above, and nobody should log on another date by mistake
            detail = if (isLogging && state.date != state.calendar.today) {
                distanceText(state.date, state.calendar.today)
            } else {
                null
            },
            isLive = true
        ) {
            if (isLogging) {
                FinishButton(viewModel::finish)
                // It is about one date, so it closes when another one is shown
                key(state.date) { WorkoutMenu(onDelete) }
            } else {
                WorkoutButtons(state.calendar, viewModel)
            }
        }
    }
}

/** The [state] of the selected date below its title. */
@Composable
private fun Workout(
    state: CalendarState.OfDate,
    viewModel: CalendarViewModel,
    onMenu: (id: String) -> Unit,
    onAddRoutine: () -> Unit,
    onHistory: (exerciseId: String) -> Unit,
    onSaveAsRoutine: () -> Unit,
    onDelete: () -> Unit,
    isAllInSight: () -> Boolean
) {
    when (state) {
        is CalendarState.NoWorkout -> NoWorkout(state, viewModel, isAllInSight)

        is CalendarState.Logging -> LoggingView(
            state = state,
            viewModel = viewModel,
            onMenu = onMenu,
            onAddRoutine = onAddRoutine,
            onHistory = onHistory
        )

        // Without the key, it would be scrolled as far as the one of the date before
        is CalendarState.Reading -> key(state.date) {
            ReadingView(
                entries = state.entries,
                note = state.note,
                onHistory = onHistory,
                onEdit = viewModel::edit,
                onSaveAsRoutine = onSaveAsRoutine,
                onDelete = onDelete
            )
        }
    }
}

@Composable
private fun NoWorkout(
    state: CalendarState.NoWorkout,
    viewModel: CalendarViewModel,
    isAllInSight: () -> Boolean
) {
    val today = state.calendar.today
    val hasRoutines = state.date <= today && state.routines.isNotEmpty()
    BirdBelow(
        pose = if (state.date == today) BirdPose.Awake else BirdPose.Asleep,
        // Only the list of Routines leaves it free by itself
        emptyEnd = if (hasRoutines) spaceForMessage() else 0.dp,
        isAllInSight = isAllInSight
    ) {
        if (state.date > today) {
            Text(
                text = stringResource(R.string.calendar_future),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            // Without the key, it would be scrolled as far as the one of the date before
            key(state.date) {
                StartWorkout(state.routines, viewModel::start, viewModel::startEmpty)
            }
        }
    }
}

/** Without a Workout on that side, a button stays in its place, but does nothing. */
@Composable
private fun WorkoutButtons(calendar: CalendarDays, viewModel: CalendarViewModel) {
    IconButton(viewModel::goToPreviousWorkout, enabled = calendar.previousWorkout != null) {
        Icon(painterResource(R.drawable.back), stringResource(R.string.calendar_previous_workout))
    }
    IconButton(viewModel::goToNextWorkout, enabled = calendar.nextWorkout != null) {
        Icon(painterResource(R.drawable.forward), stringResource(R.string.calendar_next_workout))
    }
}

/** Above the Workout, so that it stays when that one scrolls. */
@Composable
private fun FinishButton(onFinish: () -> Boolean) {
    val focus = LocalFocusManager.current
    Button(
        // The number is saved already. This closes the keyboard, also when there is nothing to finish.
        onClick = { if (onFinish()) focus.clearFocus() }
    ) {
        Text(stringResource(R.string.finish))
    }
}

/** Such as "Yesterday" or "7 days ago", from Android, but in the language of the app. */
@Composable
private fun distanceText(date: LocalDate, today: LocalDate): String {
    val format = RelativeDateTimeFormatter.getInstance(
        ULocale.forLanguageTag(stringResource(R.string.language_tag)),
        null,
        RelativeDateTimeFormatter.Style.LONG,
        DisplayContext.CAPITALIZATION_FOR_BEGINNING_OF_SENTENCE
    )
    val days = ChronoUnit.DAYS.between(today, date)
    return format.format(days.toDouble(), RelativeDateTimeFormatter.RelativeDateTimeUnit.DAY)
}

/** In the language of the app, which can differ from the one of the phone. */
@Composable
fun dateText(date: LocalDate, @StringRes pattern: Int = R.string.date_pattern): String {
    val locale = Locale.forLanguageTag(stringResource(R.string.language_tag))
    return date.format(DateTimeFormatter.ofPattern(stringResource(pattern), locale))
}
