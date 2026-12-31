package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R

/** Asks before the Routine with this [name] is deleted. */
@Composable
fun DeleteRoutineDialog(name: String, onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = {
                onClose()
                onConfirm()
            }) { Text(stringResource(R.string.routine_delete)) }
        },
        dismissButton = {
            TextButton(onClose) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(R.string.routine_delete_question, name)) },
        text = { Text(stringResource(R.string.routine_delete_text)) }
    )
}
