package com.bigsky033.monkmode.gymlog.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bigsky033.monkmode.R
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAccessor
import java.util.Locale

/** A date or a time in the language of the app, which can differ from the one of the phone. */
@Composable
fun timeText(time: TemporalAccessor, @StringRes pattern: Int): String {
    val locale = Locale.forLanguageTag(stringResource(R.string.language_tag))
    return DateTimeFormatter.ofPattern(stringResource(pattern), locale).format(time)
}
