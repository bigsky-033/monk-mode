package com.bigsky033.monkmode.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * Lets the [screens] start anew with every replacement of the gym log, because what they hold belongs to the old one. That
 * includes what Android has kept of them while the app was ended. [replacements] is null as long as nobody knows the number.
 */
@Composable
fun AnewAfterReplacement(replacements: Int?, screens: @Composable () -> Unit) {
    // Android keeps both together with the state of the screens
    var belongsTo by rememberSaveable { mutableStateOf<Int?>(null) }
    var start by rememberSaveable { mutableIntStateOf(0) }
    if (replacements == null) {
        // Only what Android has kept can be from before a replacement. Otherwise there is nothing to wait for.
        if (belongsTo != null) return
    } else if (replacements != belongsTo) {
        if (belongsTo != null) start++
        belongsTo = replacements
    }
    key(start) { screens() }
}
