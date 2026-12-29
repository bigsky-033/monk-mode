package com.bigsky033.monkmode.gymlog.ui

import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/** Puts a [KeyboardConnection] between the keyboard and the field in [content]. */
@Composable
fun WithKeyboardConnection(input: TextInputState, content: @Composable () -> Unit) {
    val interceptor = remember(input) {
        PlatformTextInputInterceptor { request, nextHandler ->
            nextHandler.startInputMethod(
                PlatformTextInputMethodRequest {
                    KeyboardConnection(request.createInputConnection(it), input)
                }
            )
        }
    }
    InterceptPlatformTextInput(interceptor, content)
}

/**
 * Tells [input] when the keyboard types. Compose reports a text as a move of the cursor when it is the same as the
 * selected one, so typing 5 over a 5 would go unnoticed.
 */
private class KeyboardConnection(field: InputConnection, private val input: TextInputState) :
    InputConnectionWrapper(field, false) {
    override fun commitText(text: CharSequence?, newCursorPosition: Int) =
        type { super.commitText(text, newCursorPosition) }

    override fun setComposingText(text: CharSequence?, newCursorPosition: Int) =
        type { super.setComposingText(text, newCursorPosition) }

    /** The field changes at the end of a batch, and not before. */
    private fun type(send: () -> Boolean): Boolean {
        beginBatchEdit()
        input.isKeyboardTyping = true
        return send().also { endBatchEdit() }
    }

    override fun endBatchEdit(): Boolean {
        val isInBatch = super.endBatchEdit()
        if (!isInBatch) input.isKeyboardTyping = false
        return isInBatch
    }
}
