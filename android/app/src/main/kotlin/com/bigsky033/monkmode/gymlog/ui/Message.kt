package com.bigsky033.monkmode.gymlog.ui

import androidx.annotation.StringRes
import com.bigsky033.monkmode.R

/**
 * What a screen says for a moment, in a [MessageBar]. With [undo], the user can take back what has just happened.
 *
 * Two messages are never equal. So the same text again is a new message, and has its own time.
 */
class Message(@StringRes val text: Int, val undo: (() -> Unit)? = null) {
    /** Only good news has it. */
    val hasBird: Boolean get() = text == R.string.finish_done
}
