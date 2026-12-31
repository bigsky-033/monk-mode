package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.routines.RoutineNameSheet
import java.time.LocalDate

/** Asks for the name of a new Routine from the finished Workout of the [date], and offers a [suggestion]. */
@Composable
fun SaveAsRoutineSheet(date: LocalDate, suggestion: String, viewModel: CalendarViewModel) =
    RoutineNameSheet(
        draft = viewModel.newRoutine,
        title = stringResource(R.string.workout_save_as_routine),
        button = stringResource(R.string.exercise_save),
        onSave = { viewModel.saveAsRoutine(date) },
        suggestion = suggestion,
        onSaved = { viewModel.tellOfNewRoutine() }
    )
