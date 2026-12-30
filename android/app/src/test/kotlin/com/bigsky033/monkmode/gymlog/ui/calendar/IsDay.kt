package com.bigsky033.monkmode.gymlog.ui.calendar

import android.content.Context
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import com.bigsky033.monkmode.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Finds a [date] in the calendar by what a screen reader says, with or without a Workout. */
fun Context.isDay(date: LocalDate): SemanticsMatcher {
    val language = Locale.forLanguageTag(getString(R.string.language_tag))
    val pattern = DateTimeFormatter.ofPattern(getString(R.string.date_pattern_with_year), language)
    return hasContentDescription(date.format(pattern), substring = true)
}
