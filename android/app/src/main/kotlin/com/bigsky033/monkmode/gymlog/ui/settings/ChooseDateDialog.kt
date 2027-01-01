package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import java.time.LocalDate
import java.util.Locale

/** Lets the user choose one of the [allowed] dates. It starts with the [selected] one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChooseDateDialog(
    title: String,
    selected: LocalDate,
    allowed: AllowedDates,
    onChoose: (LocalDate) -> Unit,
    onClose: () -> Unit
) {
    val years = DatePickerDefaults.YearRange
    val state = rememberDatePickerState(
        initialSelectedDateMillis = selected.toPickerMillis(),
        // It refuses to open with a date outside of these years, and an import can have brought one
        yearRange = minOf(years.first, selected.year)..maxOf(years.last, selected.year),
        selectableDates = allowed
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onChoose(dateFromPicker(it)) }
                    onClose()
                }
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClose) { Text(stringResource(R.string.cancel)) }
        }
    ) {
        DatePicker(
            state = remember(state) { FromMonday(state) },
            // With a large text or on a phone on its side, a month is higher than the screen
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            title = { Text(title, Modifier.padding(start = 24.dp, top = 16.dp, end = 12.dp)) },
            showModeToggle = false
        )
    }
}

/** The picker takes the first day of the week from its locale, and has no other way to set it. */
@OptIn(ExperimentalMaterial3Api::class)
private class FromMonday(state: DatePickerState) : DatePickerState by state {
    override val locale = state.locale.withWeekFromMonday()
}

/**
 * The same language, with a week that starts on Monday, as in the Calendar.
 *
 * Android 13 and newer respect "fw", the first day of the week. Older ones only know "rg", the region whose customs
 * apply, and in the United Kingdom a week starts on Monday. Neither of them changes how a date is written.
 */
fun Locale.withWeekFromMonday(): Locale = Locale.Builder()
    .setLocale(this)
    .setUnicodeLocaleKeyword("fw", "mon")
    .setUnicodeLocaleKeyword("rg", "gbzzzz")
    .build()
