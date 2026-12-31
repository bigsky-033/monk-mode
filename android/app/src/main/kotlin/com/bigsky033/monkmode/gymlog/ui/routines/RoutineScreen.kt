package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle
import com.bigsky033.monkmode.gymlog.ui.ScrollingPage
import com.bigsky033.monkmode.gymlog.ui.exercises.PickExerciseSheet
import com.bigsky033.monkmode.gymlog.ui.hasKeyboardJustClosed
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps

/** The page of one Routine, which can be changed right here. It closes when there is no such Routine any more. */
@Composable
fun RoutineScreen(
    id: String,
    onBack: () -> Unit,
    viewModel: RoutineViewModel =
        hiltViewModel<RoutineViewModel, RoutineViewModel.Factory> { it.create(id) }
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shown = state as? RoutineState.Shown
    val activity = LocalActivity.current
    LifecycleResumeEffect(viewModel) {
        onPauseOrDispose {
            // When the phone is turned, Android only creates the screen again
            if (activity?.isChangingConfigurations != true) viewModel.leave()
        }
    }
    if (state == RoutineState.Deleted) LaunchedEffect(Unit) { onBack() }

    Column {
        ScreenTitle(shown?.name.orEmpty(), onBack) {
            if (shown != null) RenameButton(viewModel::startRenaming)
        }
        if (shown != null) Entries(shown.entries, viewModel)
    }
    RoutineNameSheet(
        draft = viewModel.newName,
        title = stringResource(R.string.exercise_rename),
        button = stringResource(R.string.exercise_save),
        onSave = viewModel::rename
    )
}

@Composable
private fun RenameButton(onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(painterResource(R.drawable.edit), stringResource(R.string.exercise_rename))
    }
}

@Composable
private fun Entries(entries: List<RoutineEntryState>, viewModel: RoutineViewModel) {
    var isAdding by rememberSaveable { mutableStateOf(false) }
    ScrollingPage(
        sides = 16.dp,
        modifier = Modifier.ignoreTaps(hasKeyboardJustClosed()).fillMaxSize()
    ) {
        var isPageOnScreen by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { isPageOnScreen = true }
        entries.forEach {
            key(it.entry.id) {
                Entry(it, isNew = isPageOnScreen)
            }
        }
        OutlinedButton(
            onClick = { isAdding = true },
            modifier = Modifier.padding(vertical = 16.dp).heightIn(min = 48.dp)
        ) {
            Text(stringResource(R.string.logging_add_exercise_button))
        }
    }
    if (isAdding) {
        PickExerciseSheet(
            title = stringResource(R.string.logging_add_exercise),
            onPick = viewModel::add,
            onClose = { isAdding = false }
        )
    }
}

/** One that [isNew] on a page that was there already comes into view, together with the button for the next one. */
@Composable
private fun Entry(state: RoutineEntryState, isNew: Boolean) {
    val place = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) { if (isNew) place.bringIntoView() }
    Column(
        modifier = Modifier.bringIntoViewRequester(place).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = state.exercise.name,
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
    HorizontalDivider()
}
