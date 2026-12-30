package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.nameKey
import com.bigsky033.monkmode.gymlog.ui.hasJustOpened
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps

/** Asks before the [removed] Exercise is merged into another one, because nothing brings it back. */
@Composable
fun MergeExerciseDialog(
    removed: Exercise,
    into: Exercise,
    onConfirm: () -> Unit,
    onClose: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onConfirm) { Text(stringResource(R.string.merge_confirm)) }
        },
        // It opens below the finger that has just chosen the other Exercise
        modifier = Modifier.ignoreTaps(hasJustOpened()),
        dismissButton = {
            TextButton(onClose) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(R.string.merge_question, removed.name, into.name)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(stringResource(R.string.merge_question_text, removed.name, into.name))
                Parts(removed, into)
            }
        }
    )
}

/** The Sets only know the positions of the Parts. So with other names, the user has to see which one becomes which. */
@Composable
private fun Parts(removed: Exercise, into: Exercise) {
    val names = removed.parts.map { it.name }.zip(into.parts.map { it.name })
    if (names.all { (old, new) -> nameKey(old) == nameKey(new) }) return
    Column {
        Text(stringResource(R.string.merge_parts))
        names.forEach { (old, new) -> Text(stringResource(R.string.merge_part, old, new)) }
    }
}
