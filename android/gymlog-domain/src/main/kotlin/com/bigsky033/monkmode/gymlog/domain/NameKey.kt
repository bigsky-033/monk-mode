package com.bigsky033.monkmode.gymlog.domain

import java.text.Normalizer
import java.util.Locale

/** Two names are the same name when their keys are equal. */
fun nameKey(text: String): String = Normalizer
    .normalize(text, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT)
    .filterNot(Char::isWhitespace)

/** Whether [text] can be a name. Spaces alone are none. */
fun isName(text: String): Boolean = nameKey(text).isNotEmpty()
