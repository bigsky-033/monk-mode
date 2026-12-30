package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.setNumbers
import com.bigsky033.monkmode.gymlog.ui.OptionChip
import com.bigsky033.monkmode.gymlog.ui.Sheet

/** Opens the menu of a Set. A screen reader says the [label]. */
@Composable
fun MenuButton(label: String, onClick: () -> Unit) {
    val focus = LocalFocusManager.current
    IconButton(
        onClick = {
            // The menu needs the room of the keyboard
            focus.clearFocus()
            onClick()
        },
        modifier = Modifier.size(48.dp)
    ) {
        Icon(painterResource(R.drawable.more), label)
    }
}

/**
 * What only some Sets have, or is rarely done with one. Every change counts at once, so it does not matter how the user
 * closes it.
 */
@Composable
fun SetMenu(state: EntryState, set: WorkoutSet, viewModel: CalendarViewModel, onClose: () -> Unit) {
    val number = state.entry.setNumbers[state.entry.sets.indexOf(set)]
    // Several Sets can have the same values, but not the same number
    Sheet("${state.exercise.name} · ${setName(number)}", onClose) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OptionChip(
                text = stringResource(R.string.logging_warm_up_set),
                isSelected = set.warmUp,
                onClick = { viewModel.markWarmUp(set.id, !set.warmUp) }
            )
            NoteInput(
                note = set.note,
                label = stringResource(R.string.logging_note),
                onChange = { viewModel.changeNoteOfSet(set.id, it) }
            )
        }
    }
}
