package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R

/** Asks before the Workout of a [date] is deleted. */
@Composable
fun DeleteWorkoutDialog(date: String, onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = {
                onClose()
                onConfirm()
            }) { Text(stringResource(R.string.workout_delete)) }
        },
        dismissButton = {
            TextButton(onClose) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(R.string.workout_delete_question, date)) }
    )
}
