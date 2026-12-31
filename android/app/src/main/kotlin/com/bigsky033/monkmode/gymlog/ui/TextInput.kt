package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A field for a text. A screen reader says its [label], also when there is a text. The Done key closes the keyboard, or
 * does [onDone]. Only a text that [isLong] gets several lines.
 */
@Composable
fun TextInput(
    text: TextInputState,
    label: String,
    modifier: Modifier = Modifier,
    isLong: Boolean = false,
    error: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null
) {
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        state = text.text,
        inputTransformation = text.inputTransformation,
        modifier = modifier.fillMaxWidth().onFocusChanged { text.isFocused = it.isFocused },
        label = {
            Text(
                text = label,
                // Above a text, a second line would hide the text
                maxLines = if (labelMinimizedProgress > 0) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )
        },
        supportingText = error?.let { { Text(it) } },
        isError = error != null,
        lineLimits =
            if (isLong) TextFieldLineLimits.Default else TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        onKeyboardAction = { performDefaultAction ->
            when {
                onDone != null -> onDone()

                // Compose does nothing by itself for this key, and the results are there already
                imeAction == ImeAction.Search -> keyboard?.hide()

                else -> performDefaultAction()
            }
        },
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        )
    )
}
