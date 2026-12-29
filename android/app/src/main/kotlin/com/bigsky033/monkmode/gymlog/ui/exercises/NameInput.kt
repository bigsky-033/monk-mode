package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.TextInputState

/** A field that says when the name is [takenBy] an Exercise. If that one is hidden, the user can show it again. */
@Composable
fun NameInput(
    text: TextInputState,
    label: String,
    takenBy: Exercise?,
    onShowAgain: () -> Unit,
    modifier: Modifier = Modifier,
    onDone: (() -> Unit)? = null
) {
    Column {
        TextInput(
            text = text,
            label = label,
            modifier = modifier,
            error = takenBy?.let {
                val message = if (it.hidden) {
                    R.string.exercise_name_taken_by_hidden
                } else {
                    R.string.create_exercise_name_taken
                }
                stringResource(message, it.name)
            },
            onDone = onDone
        )
        if (takenBy?.hidden == true) {
            TextButton(onShowAgain) {
                Text(stringResource(R.string.exercise_show_named_again, takenBy.name))
            }
        }
    }
}
