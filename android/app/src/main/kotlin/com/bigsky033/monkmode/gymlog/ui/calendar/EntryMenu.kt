package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.MenuAction
import com.bigsky033.monkmode.gymlog.ui.MenuSheet
import com.bigsky033.monkmode.gymlog.ui.MoveActions
import com.bigsky033.monkmode.gymlog.ui.NoteInput

/** What is rarely done with a whole entry. It has the [place] among [count] entries, and the menu stays while it moves. */
@Composable
fun EntryMenu(
    state: EntryState,
    place: Int,
    count: Int,
    viewModel: CalendarViewModel,
    onHistory: () -> Unit,
    onSwap: () -> Unit,
    onClose: () -> Unit
) {
    val id = state.entry.id
    MenuSheet(state.exercise.name, onClose) {
        NoteInput(
            note = state.entry.note,
            label = stringResource(R.string.logging_note),
            onChange = { viewModel.changeNoteOfEntry(id, it) }
        )
        Column {
            MenuAction(stringResource(R.string.history_see)) {
                slideOut {
                    onClose()
                    onHistory()
                }
            }
            MenuAction(stringResource(R.string.logging_swap)) {
                slideOut {
                    onClose()
                    onSwap()
                }
            }
            MoveActions(
                name = state.exercise.name,
                place = place,
                count = count,
                onUp = { viewModel.moveUp(id) },
                onDown = { viewModel.moveDown(id) }
            )
            MenuAction(stringResource(R.string.logging_remove_entry)) {
                slideOut {
                    onClose()
                    viewModel.removeEntry(id)
                }
            }
        }
    }
}
