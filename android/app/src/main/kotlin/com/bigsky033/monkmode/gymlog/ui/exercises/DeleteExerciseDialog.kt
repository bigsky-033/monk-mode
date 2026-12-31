package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.annotation.PluralsRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.ui.hasJustChanged
import com.bigsky033.monkmode.gymlog.ui.hasJustOpened
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps

/**
 * Asks before the Exercise with this [name] is deleted, and says how much goes with it, because nothing brings it back. It
 * does not close by itself when the user confirms.
 */
@Composable
fun DeleteExerciseDialog(
    name: String,
    use: ExerciseUse,
    onConfirm: () -> Unit,
    onClose: () -> Unit
) {
    // The second tap of a double tap must not answer it, and nobody can have read numbers that are new
    val isUnread = hasJustOpened() || hasJustChanged(use)
    AlertDialog(
        onDismissRequest = { if (!isUnread) onClose() },
        confirmButton = {
            TextButton(onConfirm) { Text(stringResource(R.string.exercise_delete)) }
        },
        modifier = Modifier.ignoreTaps(isUnread),
        dismissButton = {
            TextButton(onClose) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(R.string.exercise_delete_question, name)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                // Otherwise they look like one text as soon as a line is too long
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Losses(use)
                Text(stringResource(R.string.exercise_delete_warning))
                if (use != ExerciseUse()) Text(stringResource(R.string.exercise_delete_or_hide))
            }
        }
    )
}

/** Without what is zero. */
@Composable
private fun Losses(use: ExerciseUse) {
    if (use.sets > 0) {
        Text(
            stringResource(
                R.string.exercise_delete_sets_in_workouts,
                count(R.plurals.exercise_delete_sets, use.sets),
                count(R.plurals.exercise_delete_in_workouts, use.workouts)
            )
        )
    }
    if (use.lostWorkouts > 0) {
        Text(count(R.plurals.exercise_delete_lost_workouts, use.lostWorkouts))
    }
    if (use.routines > 0) Text(count(R.plurals.exercise_delete_routines, use.routines))
}

@Composable
private fun count(@PluralsRes text: Int, number: Int) = pluralStringResource(text, number, number)
