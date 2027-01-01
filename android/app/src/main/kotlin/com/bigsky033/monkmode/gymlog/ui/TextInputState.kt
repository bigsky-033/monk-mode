package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow

/**
 * The text of a [TextInput]. While the field has the focus, the text belongs to the user: [onChange] gets every change,
 * and a new [savedText] waits. Otherwise the cursor would move, and Korean syllables that are not finished would break.
 * So whatever else changes the value has to take the focus away first, such as a switch of the unit.
 *
 * Without the focus, the field shows [savedText], and [onChange] hears nothing of it. So a field that only comes into
 * view writes nothing.
 *
 * A change that [accepts] refuses does not happen at all.
 */
@Composable
fun rememberTextInput(
    savedText: String,
    accepts: (CharSequence) -> Boolean = { true },
    onChange: (String) -> Unit
): TextInputState {
    val currentOnChange by rememberUpdatedState(onChange)
    // Not saved with the screen: a field that scrolls back into view would show its old text over a newer value.
    // So the ViewModel or the store has to know the text.
    val input = remember { TextInputState(savedText, accepts) { currentOnChange(it) } }
    LaunchedEffect(input) {
        // An undo, which some keyboards offer, passes no InputTransformation
        snapshotFlow { input.text.text.toString() }.collect(input::report)
    }
    LaunchedEffect(input, savedText, input.isFocused) {
        if (!input.isFocused) input.show(savedText)
    }
    return input
}

@Stable
class TextInputState(
    savedText: String,
    accepts: (CharSequence) -> Boolean,
    private val onChange: (String) -> Unit
) {
    val text = TextFieldState(savedText)

    internal var isFocused by mutableStateOf(false)

    private var isTyped = false

    /** Whether a change comes from a text that the keyboard sends. */
    internal var isKeyboardTyping = false

    /** For the moment when the field gets the focus. */
    internal fun startToReplace() {
        isTyped = false
        selectToReplace()
    }

    /** Selects everything, so that typing replaces it. Not when the user has typed something already. */
    internal fun selectToReplace() {
        if (!isTyped) text.edit { selectAll() }
    }

    /** The newest text that the app knows. */
    private var known = savedText

    /**
     * Reports while the key press is still handled. An effect would do it a moment later, when the user may have
     * tapped something already, and never if the field disappears in that moment.
     *
     * It also reports a text that is the same as before. The user may type it again because it was not saved.
     */
    val inputTransformation = InputTransformation {
        // It also runs when only the cursor moves
        if (changes.changeCount == 0 && !isKeyboardTyping) return@InputTransformation
        isTyped = true
        if (accepts(asCharSequence())) {
            known = asCharSequence().toString()
            onChange(known)
        } else {
            revertAllChanges()
        }
    }

    internal fun report(newText: String) {
        if (newText == known) return
        known = newText
        onChange(newText)
    }

    internal fun show(savedText: String) {
        known = savedText
        isTyped = false
        if (text.text.toString() != savedText) text.setTextAndPlaceCursorAtEnd(savedText)
    }

    /** Empties the field, as if the user did it. */
    fun clear() {
        text.clearText()
        report("")
    }
}
