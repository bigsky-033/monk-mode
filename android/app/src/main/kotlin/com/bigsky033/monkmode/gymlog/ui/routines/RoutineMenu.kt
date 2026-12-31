package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.ui.MenuAction
import com.bigsky033.monkmode.gymlog.ui.MenuSheet
import com.bigsky033.monkmode.gymlog.ui.MoveActions

/** What can be done with a whole Routine. It has the [place] among [count] Routines, and the menu stays while it moves. */
@Composable
fun RoutineMenu(
    routine: Routine,
    place: Int,
    count: Int,
    viewModel: RoutinesViewModel,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    MenuSheet(routine.name, onClose) {
        // A second quick tap, while the sheet moves out, must not make a second copy
        var isCopied by remember { mutableStateOf(false) }
        val nameOfCopy = stringResource(R.string.routine_copy_name, routine.name)
        Column {
            MoveActions(
                name = routine.name,
                place = place,
                count = count,
                onUp = { viewModel.moveUp(routine.id) },
                onDown = { viewModel.moveDown(routine.id) }
            )
            MenuAction(stringResource(R.string.routine_copy)) {
                if (!isCopied) {
                    isCopied = true
                    viewModel.copy(routine, nameOfCopy)
                    slideOut(onClose)
                }
            }
            MenuAction(stringResource(R.string.routine_delete)) {
                slideOut {
                    onClose()
                    onDelete()
                }
            }
        }
    }
}
