package com.bigsky033.monkmode.gymlog.ui

import android.view.KeyEvent
import android.view.View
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
                    KeyboardConnection(request.createInputConnection(it), nextHandler.view, input)
                }
            )
        }
    }
    InterceptPlatformTextInput(interceptor, content)
}

/**
 * Tells [input] when the keyboard types. Compose reports a text as a move of the cursor when it is the same as the
 * selected one, so typing 5 over a 5 would go unnoticed.
 *
 * It also keeps the characters in order. A keyboard can send some of them as keys, and others as text: Gboard does so
 * with digits and the decimal point. Android puts keys at the end of its queue, but text goes into the field at once.
 * So while the app is busy, 47.5 would become 4.75.
 */
private class KeyboardConnection(
    field: InputConnection,
    private val view: View,
    private val input: TextInputState
) : InputConnectionWrapper(field, false) {
    override fun sendKeyEvent(event: KeyEvent): Boolean {
        // The text of a batch that is still open came before this key, so it goes into the field first
        beginBatchEdit()
        var openBatches = 0
        while (endBatchEdit()) openBatches++
        val isHandled = view.rootView.dispatchKeyEvent(event)
        repeat(openBatches) { beginBatchEdit() }
        return isHandled || super.sendKeyEvent(event)
    }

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
