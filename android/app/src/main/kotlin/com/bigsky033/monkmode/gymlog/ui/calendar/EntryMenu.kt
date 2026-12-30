package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R

/** What is rarely done with a whole entry. */
@Composable
fun EntryMenu(state: EntryState, viewModel: CalendarViewModel, onClose: () -> Unit) {
    MenuSheet(state.exercise.name, onClose) {
        NoteInput(
            note = state.entry.note,
            label = stringResource(R.string.logging_note),
            onChange = { viewModel.changeNoteOfEntry(state.entry.id, it) }
        )
    }
}
