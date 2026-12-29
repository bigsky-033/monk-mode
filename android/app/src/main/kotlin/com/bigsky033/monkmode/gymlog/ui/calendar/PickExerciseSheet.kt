package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.ui.Sheet
import com.bigsky033.monkmode.gymlog.ui.exercises.ExerciseList

/** Chooses or creates one Exercise for a Workout. */
@Composable
fun PickExerciseSheet(onPick: (Exercise) -> Unit, onClose: () -> Unit) {
    Sheet(stringResource(R.string.logging_add_exercise), onClose) {
        val viewModel = hiltViewModel<PickExerciseViewModel>()
        val state by viewModel.state.collectAsStateWithLifecycle()
        var isPicked by remember { mutableStateOf(false) }

        fun pick(exercise: Exercise) {
            // A second quick tap, while the sheet moves out, must not add a second one
            if (isPicked) return
            isPicked = true
            onPick(exercise)
            slideOut(onClose)
        }
        ExerciseList(
            state = state,
            onSearch = viewModel::search,
            onTap = ::pick,
            // Until #8, a hidden one that is shown again can have a type that cannot be logged
            onCreated = { if (it.canBeLogged) pick(it) },
            types = LoggableTypes
        )
    }
}
