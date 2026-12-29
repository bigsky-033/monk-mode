package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.ui.MainButton
import com.bigsky033.monkmode.gymlog.ui.Sheet
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

/** Lets the user type one text for the [exercise]. Nothing changes without the button. */
@Composable
fun ExerciseTextSheet(exercise: Exercise, kind: ExerciseText, onClose: () -> Unit) {
    val title = when (kind) {
        ExerciseText.Name -> R.string.exercise_rename
        ExerciseText.Alias -> R.string.exercise_add_alias
        ExerciseText.Tag -> R.string.exercise_new_tag
    }
    Sheet(stringResource(title), onClose, hasTypedText = true) {
        val viewModel = hiltViewModel<ExerciseTextViewModel, ExerciseTextViewModel.Factory> {
            it.create(exercise, kind)
        }
        val state by viewModel.state.collectAsStateWithLifecycle()

        LaunchedEffect(state.isSaved) {
            if (state.isSaved) slideOut(onClose)
        }
        Form(state, kind, viewModel)
    }
}

@Composable
private fun Form(state: ExerciseTextState, kind: ExerciseText, viewModel: ExerciseTextViewModel) {
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { field.requestFocus() }
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextInput(
            text = rememberTextInput(state.text, onChange = viewModel::change),
            label = when (kind) {
                ExerciseText.Name -> stringResource(R.string.create_exercise_name)
                ExerciseText.Alias -> stringResource(R.string.exercise_alias)
                ExerciseText.Tag -> stringResource(R.string.exercise_tag)
            },
            modifier = Modifier.focusRequester(field),
            error = state.nameTakenBy?.let {
                stringResource(R.string.create_exercise_name_taken, it.name)
            },
            onDone = viewModel::save
        )
        MainButton(
            text = when (kind) {
                ExerciseText.Name -> stringResource(R.string.exercise_save)
                ExerciseText.Alias, ExerciseText.Tag -> stringResource(R.string.exercise_add)
            },
            onClick = viewModel::save,
            enabled = state.canSave
        )
    }
}
