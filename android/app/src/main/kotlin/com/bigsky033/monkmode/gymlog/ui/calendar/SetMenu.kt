package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.isSameLabel
import com.bigsky033.monkmode.gymlog.domain.setNumbers
import com.bigsky033.monkmode.gymlog.ui.MenuSheet
import com.bigsky033.monkmode.gymlog.ui.NoteInput
import com.bigsky033.monkmode.gymlog.ui.OptionChip
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

/** What only some Sets have, or is rarely done with one. */
@Composable
fun SetMenu(state: EntryState, set: WorkoutSet, viewModel: CalendarViewModel, onClose: () -> Unit) {
    val number = state.entry.setNumbers[state.entry.sets.indexOf(set)]
    // Several Sets can have the same values, but not the same number
    MenuSheet("${state.exercise.name} · ${setName(number, set.warmUp)}", onClose) {
        OptionChip(
            text = stringResource(R.string.logging_warm_up_set),
            isSelected = set.warmUp,
            onClick = { viewModel.markWarmUp(set.id, !set.warmUp) }
        )
        LabelInput(state.exercise.id, set, viewModel)
        NoteInput(
            note = set.note,
            label = stringResource(R.string.logging_note),
            onChange = { viewModel.changeNoteOfSet(set.id, it) }
        )
        OutlinedButton(
            onClick = {
                slideOut {
                    onClose()
                    viewModel.deleteSet(set.id)
                }
            }
        ) {
            Text(stringResource(R.string.logging_delete_set))
        }
    }
}

/** A label can be typed, or taken from the other Sets with one tap. Another tap removes it. */
@Composable
private fun LabelInput(exerciseId: String, set: WorkoutSet, viewModel: CalendarViewModel) {
    val used by remember(exerciseId, set.id) { viewModel.usedLabels(exerciseId, set.id) }
        .collectAsStateWithLifecycle(emptyList())
    val focus = LocalFocusManager.current
    Column {
        TextInput(
            text = rememberTextInput(set.label) { viewModel.changeLabel(set.id, it, used) },
            label = stringResource(R.string.logging_label)
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            used.forEach { label ->
                val isChosen = isSameLabel(label, set.label)
                OptionChip(
                    text = label,
                    isSelected = isChosen,
                    onClick = {
                        // First, because a text with the focus stays as it is
                        focus.clearFocus()
                        viewModel.changeLabel(set.id, if (isChosen) "" else label, used)
                    }
                )
            }
        }
    }
}
