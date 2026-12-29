package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle

/** The page of one Exercise. It closes when there is no such Exercise any more. */
@Composable
fun ExerciseScreen(
    id: String,
    onBack: () -> Unit,
    viewModel: ExerciseViewModel =
        hiltViewModel<ExerciseViewModel, ExerciseViewModel.Factory> { it.create(id) }
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shown = state as? ExerciseState.Shown
    var typing by rememberSaveable { mutableStateOf<ExerciseText?>(null) }

    if (state == ExerciseState.Deleted) LaunchedEffect(Unit) { onBack() }
    Column {
        ScreenTitle(shown?.exercise?.name.orEmpty(), onBack) {
            if (shown != null) RenameButton(onClick = { typing = ExerciseText.Name })
        }
        if (shown != null) Page(shown.exercise)
    }
    typing?.let { kind ->
        if (shown != null) {
            ExerciseTextSheet(shown.exercise, kind, onClose = { typing = null })
        }
    }
}

@Composable
private fun RenameButton(onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(painterResource(R.drawable.edit), stringResource(R.string.exercise_rename))
    }
}

@Composable
private fun Page(exercise: Exercise) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Section(stringResource(R.string.create_exercise_type)) { Text(exercise.typeText()) }
    }
}

@Composable
private fun Section(label: String, content: @Composable () -> Unit) {
    Column {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        content()
    }
}
