package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.MOST_WEEKS_OF_MONTH
import com.bigsky033.monkmode.gymlog.ui.hasJustChanged
import com.bigsky033.monkmode.gymlog.ui.ignoreTaps
import java.time.LocalDate

/** The month or the week of the selected date, with a dot on every date that has a Workout. */
@Composable
fun CalendarCard(calendar: CalendarDays, viewModel: CalendarViewModel) {
    Column {
        MonthTitle(calendar, viewModel)
        Surface(
            // On the narrowest phones, this leaves 48dp for each day
            modifier = Modifier.padding(horizontal = 12.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(Modifier.padding(vertical = 8.dp)) {
                Row { calendar.weeks.first().forEach { WeekdayName(it.date, Modifier.weight(1f)) } }
                Weeks(calendar, onSelect = { viewModel.goTo(it) })
            }
        }
    }
}

/** Nothing in it moves when another month or date is shown, so that every button can be tapped several times quickly. */
@Composable
private fun MonthTitle(calendar: CalendarDays, viewModel: CalendarViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The second tap of a double tap on Today can land on it
        val isNew = hasJustChanged(calendar.offersToday)
        Box(Modifier.weight(1f).ignoreTaps(isNew)) {
            MonthName(calendar, onClick = viewModel::switchCalendar)
        }
        if (calendar.offersToday) {
            TextButton(onClick = { viewModel.goToToday() }) {
                Text(stringResource(R.string.calendar_today))
            }
        }
        val (previous, next) = if (calendar.isMonth) {
            R.string.calendar_previous_month to R.string.calendar_next_month
        } else {
            R.string.calendar_previous_week to R.string.calendar_next_week
        }
        PageButton(R.drawable.previous, previous, onClick = { viewModel.turnCalendar(-1) })
        PageButton(R.drawable.next, next, onClick = { viewModel.turnCalendar(1) })
    }
}

@Composable
private fun MonthName(calendar: CalendarDays, onClick: () -> Unit) {
    val isMonth = calendar.isMonth
    val view = stringResource(if (isMonth) R.string.calendar_month else R.string.calendar_week)
    val switch = stringResource(
        if (isMonth) R.string.calendar_switch_to_week else R.string.calendar_switch_to_month
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = switch, role = Role.Button, onClick = onClick)
            .semantics {
                stateDescription = view
                // In the week view, a new month comes with a new date, and that one is said already
                if (isMonth) liveRegion = LiveRegionMode.Polite
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BoxWithConstraints(Modifier.weight(1f, fill = false)) {
            val style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            val name = dateText(calendar.month.atDay(1), R.string.month_pattern)
            val width = rememberTextMeasurer().measure(name, style).size.width
            Text(
                // On a narrow phone or with a large text, the whole name would break inside the word
                text = if (width <= constraints.maxWidth) {
                    name
                } else {
                    dateText(calendar.month.atDay(1), R.string.month_pattern_short)
                },
                style = style
            )
        }
        Icon(
            painter = painterResource(R.drawable.expand),
            contentDescription = null,
            modifier = Modifier.padding(start = 2.dp).rotate(if (isMonth) 180f else 0f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PageButton(@DrawableRes icon: Int, @StringRes name: Int, onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(icon), stringResource(name)) }
}

/** With a large text size, it shrinks a little instead of breaking inside the word. */
@Composable
private fun WeekdayName(date: LocalDate, modifier: Modifier) {
    val style = MaterialTheme.typography.bodySmall
    Text(
        text = dateText(date, R.string.weekday_pattern),
        // Each day says its own
        modifier = modifier.padding(horizontal = 2.dp).semantics { hideFromAccessibility() },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize),
        textAlign = TextAlign.Center,
        maxLines = 1,
        style = style
    )
}

@Composable
private fun Weeks(calendar: CalendarDays, onSelect: (LocalDate) -> Unit) {
    // Now other dates are where the last ones were. The second tap of a double tap would select one of them.
    val isNew = hasJustChanged(calendar.isMonth to calendar.weeks.first().first().date)
    val circle = circleSize()
    // The circle, the dot below it, and some space around both
    val dayHeight = maxOf(48.dp, circle + 14.dp)
    // Every month is as high as the longest one. So what is below stays in its place.
    val height = dayHeight * if (calendar.isMonth) MOST_WEEKS_OF_MONTH else 1
    Column(Modifier.height(height).ignoreTaps(isNew)) {
        calendar.weeks.forEach { week ->
            Row(Modifier.weight(1f)) {
                week.forEach {
                    Day(it, circle, onSelect, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

/** Grows with the text, but not beyond a seventh of a narrow phone. */
@Composable
private fun circleSize(): Dp {
    val text = MaterialTheme.typography.bodyLarge.fontSize
    return with(LocalDensity.current) { text.toDp() * 2.125f }.coerceAtMost(44.dp)
}

/**
 * Nobody has to tell colors apart: the selected date is a full circle, today has a ring, and a Workout has a dot below.
 */
@Composable
private fun Day(day: CalendarDay, circle: Dp, onSelect: (LocalDate) -> Unit, modifier: Modifier) {
    val description = listOfNotNull(
        dateText(day.date, R.string.date_pattern_with_year),
        stringResource(R.string.calendar_is_today).takeIf { day.isToday },
        stringResource(R.string.calendar_has_workout).takeIf { day.hasWorkout }
    ).joinToString()
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button) { onSelect(day.date) }
            .semantics {
                contentDescription = description
                // Only for this one. Otherwise a screen reader would say "not selected" for all the others.
                if (day.isSelected) selected = true
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val ring = if (day.isToday) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier
        // Inside of the ring, so that today also looks different when it is selected
        val gap = if (day.isToday) 3.5.dp else 0.dp
        val full = if (day.isSelected) {
            Modifier.padding(gap).background(colors.primary, CircleShape)
        } else {
            Modifier
        }
        Box(Modifier.size(circle).then(ring).then(full), contentAlignment = Alignment.Center) {
            Text(
                text = "${day.date.dayOfMonth}",
                color = when {
                    day.isSelected -> colors.onPrimary
                    day.isOutside -> colors.onSurfaceVariant
                    else -> colors.onSurface
                },
                fontWeight = if (day.isSelected || day.isToday) FontWeight.Bold else null,
                // Without the space between two lines, which would not fit into the circle
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = TextUnit.Unspecified)
            )
        }
        val dot = if (day.hasWorkout) colors.primary else Color.Transparent
        Spacer(Modifier.padding(top = 3.dp).size(5.dp).background(dot, CircleShape))
    }
}
