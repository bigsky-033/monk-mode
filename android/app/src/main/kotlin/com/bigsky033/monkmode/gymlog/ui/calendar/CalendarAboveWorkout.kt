package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Enough for the date and an entry with one Set. */
private val LeastHeightOfWorkout = 240.dp

/**
 * The [workout] gets what the [calendar] leaves of the [height]. When that is too little, the calendar can be scrolled
 * away, and then the Workout has everything. It scrolls by itself, but only after the calendar is gone.
 */
@Composable
fun CalendarAboveWorkout(
    height: Dp,
    calendar: @Composable () -> Unit,
    workout: @Composable () -> Unit
) {
    val scroll = rememberScrollState()
    val calendarFirst = remember(scroll) { CalendarFirst(scroll) }
    Layout(
        contents = listOf(
            calendar,
            { Box(Modifier.nestedScroll(calendarFirst)) { workout() } }
        ),
        // With enough room, it is nothing that can scroll, also for a screen reader
        modifier = Modifier.verticalScroll(scroll, enabled = scroll.maxValue > 0)
    ) { (above, below), constraints ->
        val calendars = above.map { it.measure(constraints) }
        val top = calendars.sumOf { it.height }
        val all = height.roundToPx()
        val rest = (all - top).takeIf { it >= LeastHeightOfWorkout.roundToPx() } ?: all
        val workouts = below.map {
            it.measure(constraints.copy(minHeight = rest, maxHeight = rest))
        }
        layout(constraints.maxWidth, top + rest) {
            calendars.forEach { it.place(0, 0) }
            workouts.forEach { it.place(0, top) }
        }
    }
}

/** A finger that goes up on the Workout first moves all of it, with the calendar above. */
private class CalendarFirst(private val scroll: ScrollState) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y >= 0) return Offset.Zero
        return Offset(0f, -scroll.dispatchRawDelta(-available.y))
    }
}
