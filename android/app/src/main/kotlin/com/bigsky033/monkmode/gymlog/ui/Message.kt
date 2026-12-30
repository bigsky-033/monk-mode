package com.bigsky033.monkmode.gymlog.ui

import androidx.annotation.StringRes

/**
 * What a screen says for a moment, in a [MessageBar]. With [undo], the user can take back what has just happened.
 *
 * Two messages are never equal. So the same text again is a new message, and has its own time.
 */
class Message(@StringRes val text: Int, val undo: (() -> Unit)? = null)
