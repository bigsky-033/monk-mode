package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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

/** Leads from the [date] on screen to the ones next to it, and back to [today]. #25 puts the calendar here instead. */
@Composable
fun DayButtons(date: LocalDate, today: LocalDate, viewModel: CalendarViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp),
        // The arrows stay in their place when the first button is gone
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (date != today) {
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
