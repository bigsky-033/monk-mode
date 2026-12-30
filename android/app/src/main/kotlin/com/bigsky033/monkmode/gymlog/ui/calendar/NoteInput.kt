package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import com.bigsky033.monkmode.gymlog.ui.TextInput
import com.bigsky033.monkmode.gymlog.ui.rememberTextInput

/** A field for a note. It can have several lines, so the Enter key starts a new one. */
@Composable
fun NoteInput(
    note: String,
    label: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier
) = TextInput(
    text = rememberTextInput(note, onChange = onChange),
    label = label,
    modifier = modifier,
    isLong = true,
    imeAction = ImeAction.Default
)
