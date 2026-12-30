package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasImeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.text.input.ImeAction

/** Finds the fields for the numbers of the Sets. Only in a note, Enter starts a new line. */
fun isNumberField(): SemanticsMatcher = hasSetTextAction() and hasImeAction(ImeAction.Default).not()
