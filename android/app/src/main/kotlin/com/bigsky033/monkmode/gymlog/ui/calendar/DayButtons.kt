package com.bigsky033.monkmode.gymlog.ui.calendar

import android.icu.text.DisplayContext
import android.icu.text.RelativeDateTimeFormatter
import android.icu.util.ULocale
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Leads from the [date] on screen to the ones next to it, and back to [today]. It also says how far away that is, so
 * that nobody logs on another date by mistake. #25 puts the calendar here instead.
 */
@Composable
fun DayButtons(date: LocalDate, today: LocalDate, viewModel: CalendarViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp),
        // The arrows stay in their place when the first button is gone
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (date != today) {
            Text(
                text = distanceText(date, today),
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = { viewModel.goToToday() }) {
                Text(stringResource(R.string.calendar_today))
            }
        }
        Arrow(R.drawable.previous, R.string.calendar_previous_day) {
            viewModel.goTo(date.minusDays(1))
        }
        Arrow(R.drawable.next, R.string.calendar_next_day) { viewModel.goTo(date.plusDays(1)) }
    }
}

@Composable
private fun Arrow(@DrawableRes icon: Int, @StringRes name: Int, onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(icon), stringResource(name)) }
}

/** Such as "Yesterday" or "7 days ago", from Android, but in the language of the app. */
@Composable
private fun distanceText(date: LocalDate, today: LocalDate): String {
    val format = RelativeDateTimeFormatter.getInstance(
        ULocale.forLanguageTag(stringResource(R.string.language_tag)),
        null,
        RelativeDateTimeFormatter.Style.LONG,
        DisplayContext.CAPITALIZATION_FOR_BEGINNING_OF_SENTENCE
    )
    val days = ChronoUnit.DAYS.between(today, date)
    return format.format(days.toDouble(), RelativeDateTimeFormatter.RelativeDateTimeUnit.DAY)
}
