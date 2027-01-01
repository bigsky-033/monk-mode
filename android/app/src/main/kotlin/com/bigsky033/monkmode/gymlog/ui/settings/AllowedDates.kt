package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** The dates that the user can choose: [from] and [until] are the first and the last one, if there is a limit. */
@OptIn(ExperimentalMaterial3Api::class)
data class AllowedDates(val from: LocalDate? = null, val until: LocalDate? = null) :
    SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean {
        val date = dateFromPicker(utcTimeMillis)
        return (from == null || date >= from) && (until == null || date <= until)
    }

    override fun isSelectableYear(year: Int): Boolean =
        (from == null || year >= from.year) && (until == null || year <= until.year)
}

/** Material's date picker stands for a date with the start of that day in UTC, wherever the phone is. */
fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun dateFromPicker(utcTimeMillis: Long): LocalDate =
    Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
