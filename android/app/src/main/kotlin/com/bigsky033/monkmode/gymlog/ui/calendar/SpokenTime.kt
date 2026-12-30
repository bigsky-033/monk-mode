package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.MinutesAndSeconds

/** What a screen reader says for a time, such as `2 minutes 10 seconds`. */
@Composable
fun MinutesAndSeconds.spokenText(): String {
    val parts = listOf(R.plurals.spoken_minutes to minutes, R.plurals.spoken_seconds to seconds)
    return parts.filter { (_, number) -> number > 0 }
        // Without any, it still needs a word
        .ifEmpty { parts.takeLast(1) }
        .map { (words, number) -> pluralStringResource(words, number, number) }
        .joinToString(" ")
}
