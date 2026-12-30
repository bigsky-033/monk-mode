package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R

/** What is rarely done with a Workout in progress. */
@Composable
fun WorkoutMenu(onDelete: () -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Box {
        IconButton(onClick = {
            // The menu needs the room of the keyboard
            focus.clearFocus()
            isOpen = true
        }) {
            Icon(painterResource(R.drawable.more), stringResource(R.string.menu))
        }
        DropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.workout_menu_delete),
                        style = MaterialTheme.typography.bodyLarge
                    )
                },
                onClick = {
                    isOpen = false
                    onDelete()
                }
            )
        }
    }
}
