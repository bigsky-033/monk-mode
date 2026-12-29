package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R

/** The Workout in progress. */
@Composable
fun LoggingView(state: CalendarState.Logging, viewModel: CalendarViewModel) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
    ) {
        state.entries.forEach { ClosedEntry(it) }
        OutlinedButton(
            onClick = viewModel::startAdding,
            modifier = Modifier.padding(top = 16.dp).heightIn(min = 48.dp)
        ) {
            Text(stringResource(R.string.logging_add_exercise_button))
        }
    }
    if (state.isAdding) {
        PickExerciseSheet(onPick = viewModel::add, onClose = viewModel::stopAdding)
    }
}

@Composable
private fun ClosedEntry(state: EntryState) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = state.exercise.name,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Progress(state)
    }
    HorizontalDivider()
}

@Composable
private fun Progress(state: EntryState) {
    val performed = state.entry.sets.count { it.performed }
    val all = state.entry.sets.size
    val description = stringResource(R.string.logging_progress, performed, all)
    val isDone = performed == all
    Text(
        text = if (isDone) "$performed/$all ✓" else "$performed/$all",
        modifier = Modifier.semantics { contentDescription = description },
        color = with(MaterialTheme.colorScheme) { if (isDone) primary else onSurfaceVariant },
        fontWeight = if (isDone) FontWeight.Bold else null,
        style = MaterialTheme.typography.bodyLarge
    )
}
