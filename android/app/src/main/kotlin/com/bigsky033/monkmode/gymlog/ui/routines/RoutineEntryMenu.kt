package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.MenuAction
import com.bigsky033.monkmode.gymlog.ui.MenuSheet
import com.bigsky033.monkmode.gymlog.ui.MoveActions

/** What is rarely done with an entry. It has the [place] among [count] entries, and the menu stays while it moves. */
@Composable
fun RoutineEntryMenu(
    state: RoutineEntryState,
    place: Int,
    count: Int,
    viewModel: RoutineViewModel,
    onClose: () -> Unit
) {
    val id = state.entry.id
    MenuSheet(state.exercise.name, onClose) {
        Column {
            MoveActions(
                name = state.exercise.name,
                place = place,
                count = count,
                onUp = { viewModel.moveUp(id) },
                onDown = { viewModel.moveDown(id) }
            )
            MenuAction(stringResource(R.string.routine_remove_entry)) {
                slideOut {
                    onClose()
                    viewModel.removeEntry(id)
                }
            }
        }
    }
}
