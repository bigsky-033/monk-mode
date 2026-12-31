package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
        if (shown != null) Entries(shown.entries)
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
private fun Entries(entries: List<RoutineEntryState>) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
    ) {
        entries.forEach { Entry(it) }
    }
}

@Composable
private fun Entry(state: RoutineEntryState) {
    Column(
        modifier = Modifier.padding(bottom = 12.dp),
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
