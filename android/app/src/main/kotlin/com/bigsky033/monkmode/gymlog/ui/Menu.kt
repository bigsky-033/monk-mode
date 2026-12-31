package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R

/** Opens the menu of something with this [name], such as an entry. */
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

@Composable
fun MenuAction(text: String, isEnabled: Boolean = true, onClick: () -> Unit) {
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

/**
 * Moves what the menu is about by one place. It is at the [place] among [count], and the menu stays open. So several
 * taps can move it further.
 */
@Composable
fun MoveActions(name: String, place: Int, count: Int, onUp: () -> Unit, onDown: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            MenuAction(stringResource(R.string.logging_move_up), isEnabled = place > 1, onUp)
            MenuAction(
                text = stringResource(R.string.logging_move_down),
                isEnabled = place < count,
                onClick = onDown
            )
        }
        Place(name, place, count)
    }
}

/** Next to the buttons that change it, because the menu hides most of what is behind it. A screen reader says every change. */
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
