package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.ui.MenuSheet
import com.bigsky033.monkmode.gymlog.ui.MoveActions

/** What can be done with a whole Routine. It has the [place] among [count] Routines, and the menu stays while it moves. */
@Composable
fun RoutineMenu(
    routine: Routine,
    place: Int,
    count: Int,
    viewModel: RoutinesViewModel,
    onClose: () -> Unit
) {
    MenuSheet(routine.name, onClose) {
        Column {
            MoveActions(
                name = routine.name,
                place = place,
                count = count,
                onUp = { viewModel.moveUp(routine.id) },
                onDown = { viewModel.moveDown(routine.id) }
            )
        }
    }
}
