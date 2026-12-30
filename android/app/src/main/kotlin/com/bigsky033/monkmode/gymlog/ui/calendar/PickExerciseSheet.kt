package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.ui.Sheet
import com.bigsky033.monkmode.gymlog.ui.exercises.ExerciseList

/** Chooses or creates one Exercise for a Workout. The [title] says what for. */
@Composable
fun PickExerciseSheet(title: String, onPick: (Exercise) -> Unit, onClose: () -> Unit) {
    Sheet(title, onClose) {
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
            onCreated = ::pick
        )
    }
}
