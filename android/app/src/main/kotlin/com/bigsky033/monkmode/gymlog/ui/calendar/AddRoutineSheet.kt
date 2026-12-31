package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.MenuSheet

/** Chooses one of the [routines] for the Workout in progress. */
@Composable
fun AddRoutineSheet(
    routines: List<RoutineChoice>,
    onPick: (RoutineChoice) -> Unit,
    onClose: () -> Unit
) = MenuSheet(stringResource(R.string.logging_add_routine), onClose) {
    var isPicked by remember { mutableStateOf(false) }
    RoutineCards(routines) {
        // A second quick tap, while the sheet moves out, must not add a second one
        if (!isPicked) {
            isPicked = true
            onPick(it)
            slideOut(onClose)
        }
    }
}
