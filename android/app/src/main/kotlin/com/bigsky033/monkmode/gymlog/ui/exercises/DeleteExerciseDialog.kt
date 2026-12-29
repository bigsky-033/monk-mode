package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R

/** Asks before the Exercise with this [name] is deleted, because nothing brings it back. */
@Composable
fun DeleteExerciseDialog(name: String, onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = {
                onClose()
                onConfirm()
            }) { Text(stringResource(R.string.exercise_delete)) }
        },
        dismissButton = {
            TextButton(onClose) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(R.string.exercise_delete_question, name)) },
        text = { Text(stringResource(R.string.exercise_delete_warning)) }
    )
}
