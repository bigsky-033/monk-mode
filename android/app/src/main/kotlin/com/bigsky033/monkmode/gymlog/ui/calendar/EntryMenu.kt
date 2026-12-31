package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    MenuAction(stringResource(R.string.logging_move_up), isEnabled = place > 1) {
                        viewModel.moveUp(id)
                    }
                    MenuAction(
                        text = stringResource(R.string.logging_move_down),
                        isEnabled = place < count
                    ) {
                        viewModel.moveDown(id)
                    }
                }
                Place(state.exercise.name, place, count)
            }
            MenuAction(stringResource(R.string.logging_remove_entry)) {
                slideOut {
                    onClose()
                    viewModel.removeEntry(id)
                }
            }
        }
    }
}

@Composable
private fun MenuAction(text: String, isEnabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(isEnabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 50.dp)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            color = if (isEnabled) colors.primary else colors.onSurfaceVariant,
            fontWeight = if (isEnabled) FontWeight.SemiBold else null
        )
    }
    HorizontalDivider()
}

/** Next to the buttons that change it, because the menu hides most of the Workout. A screen reader says every change. */
@Composable
private fun Place(name: String, place: Int, count: Int) {
    val text = stringResource(R.string.logging_place, place, count)
    Text(
        text = text,
        modifier = Modifier.padding(start = 16.dp).semantics {
            contentDescription = "$name, $text"
            liveRegion = LiveRegionMode.Polite
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
