package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.MainButton
import com.bigsky033.monkmode.gymlog.ui.routines.RoutineCard
import com.bigsky033.monkmode.gymlog.ui.spaceForMessage

/** Starts the Workout of a date that has none: with one of the [routines], or empty. */
@Composable
fun StartWorkout(
    routines: List<RoutineChoice>,
    onStart: (RoutineChoice) -> Unit,
    onStartEmpty: () -> Unit
) {
    val startEmpty = stringResource(R.string.calendar_start_empty)
    if (routines.isEmpty()) {
        MainButton(startEmpty, onStartEmpty, Modifier.padding(16.dp))
        return
    }
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = spaceForMessage()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.calendar_pick_routine),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        RoutineCards(routines, onStart)
        TextButton(onStartEmpty, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(startEmpty)
        }
    }
}

/** One below the other, with the names of their Exercises. */
@Composable
fun RoutineCards(routines: List<RoutineChoice>, onPick: (RoutineChoice) -> Unit) {
    routines.forEach { choice ->
        val names = choice.exercises.joinToString { it.name }
        RoutineCard(
            name = choice.routine.name,
            detail = names.ifEmpty { pluralStringResource(R.plurals.routines_exercises, 0, 0) },
            onClick = { onPick(choice) }
        )
    }
}
