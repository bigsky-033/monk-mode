package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.isSameLabel
import com.bigsky033.monkmode.gymlog.domain.setNumbers
import com.bigsky033.monkmode.gymlog.ui.NoteInput
import com.bigsky033.monkmode.gymlog.ui.OptionChip
import com.bigsky033.monkmode.gymlog.ui.Sheet
import com.bigsky033.monkmode.gymlog.ui.SheetScope
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

/** Opens the menu of a Set or an entry with this [name]. */
@Composable
fun MenuButton(name: String, onClick: () -> Unit) {
    val focus = LocalFocusManager.current
    IconButton(
        onClick = {
            // The menu needs the room of the keyboard
            focus.clearFocus()
            onClick()
        },
        modifier = Modifier.size(48.dp)
    ) {
        Icon(painterResource(R.drawable.more), stringResource(R.string.menu_of, name))
    }
}

/** The sheet of a menu. Every change in it has to count at once, so it does not matter how the user closes it. */
@Composable
fun MenuSheet(title: String, onClose: () -> Unit, content: @Composable SheetScope.() -> Unit) =
    Sheet(title, onClose) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }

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
