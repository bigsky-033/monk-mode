package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.dropWhile

/**
 * The text of a [TextInput]. It starts with [firstText], the value that is saved at that moment. From then on the field
 * owns it, and [onChange] gets every change, but not the first text. So a field that only comes into view writes
 * nothing.
 *
 * Never write a value from a ViewModel back into it while the user types: that moves the cursor, and breaks Korean
 * syllables that are not finished.
 */
@Composable
fun rememberTextInput(firstText: String, onChange: (String) -> Unit): TextFieldState {
    // Not saved with the screen: a field that scrolls back into view would show its old text over a newer value.
    // So the ViewModel or the store has to know the text.
    val text = remember { TextFieldState(firstText) }
    val currentOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(text) {
        snapshotFlow { text.text.toString() }
            .dropWhile { it == firstText }
            .collect { currentOnChange(it) }
    }
    return text
}

/** A field for one line of text. A screen reader says its [label], also when there is a text. */
@Composable
fun TextInput(
    text: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    imeAction: ImeAction = ImeAction.Done
) {
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        state = text,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        supportingText = error?.let { { Text(it) } },
        isError = error != null,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        onKeyboardAction = { performDefaultAction ->
            // Compose does nothing by itself for this key, and the results are there already
            if (imeAction == ImeAction.Search) keyboard?.hide() else performDefaultAction()
        },
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        )
    )
}
