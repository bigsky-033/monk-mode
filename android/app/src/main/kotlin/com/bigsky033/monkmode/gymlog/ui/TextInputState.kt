package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow

/**
 * The text of a [TextInput]. It starts with [firstText], the value that is saved at that moment. From then on the field
 * owns it, and [onChange] gets every change, but not the first text. So a field that only comes into view writes
 * nothing.
 *
 * Never write a value from a ViewModel back into it while the user types: that moves the cursor, and breaks Korean
 * syllables that are not finished.
 */
@Composable
fun rememberTextInput(firstText: String, onChange: (String) -> Unit): TextInputState {
    val currentOnChange by rememberUpdatedState(onChange)
    // Not saved with the screen: a field that scrolls back into view would show its old text over a newer value.
    // So the ViewModel or the store has to know the text.
    val input = remember { TextInputState(firstText) { currentOnChange(it) } }
    LaunchedEffect(input) {
        // An undo, which some keyboards offer, passes no InputTransformation
        snapshotFlow { input.text.text.toString() }.collect(input::report)
    }
    return input
}

@Stable
class TextInputState(firstText: String, private val onChange: (String) -> Unit) {
    val text = TextFieldState(firstText)

    private var reported = firstText

    /**
     * Reports while the key press is still handled. An effect would do it a moment later, when the user may have
     * tapped something already, and never if the field disappears in that moment.
     */
    val inputTransformation = InputTransformation { report(asCharSequence().toString()) }

    internal fun report(newText: String) {
        if (newText == reported) return
        reported = newText
        onChange(newText)
    }

    /** Empties the field, as if the user did it. */
    fun clear() {
        text.clearText()
        report("")
    }
}
