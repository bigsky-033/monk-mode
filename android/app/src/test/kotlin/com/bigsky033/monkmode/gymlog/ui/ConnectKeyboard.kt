package com.bigsky033.monkmode.gymlog.ui

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection

/** Does what Android does for a keyboard when a field gets the focus. Then [info] says which keyboard it needs. */
fun Activity.connectKeyboard(info: EditorInfo = EditorInfo()): InputConnection =
    window.decorView.andItsChildren().firstNotNullOf { it.onCreateInputConnection(info) }

private fun View.andItsChildren(): Sequence<View> = sequence {
    yield(this@andItsChildren)
    val group = this@andItsChildren as? ViewGroup ?: return@sequence
    for (i in 0 until group.childCount) yieldAll(group.getChildAt(i).andItsChildren())
}
