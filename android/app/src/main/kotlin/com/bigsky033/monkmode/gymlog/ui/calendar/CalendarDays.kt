package com.bigsky033.monkmode.gymlog.ui.calendar

import com.bigsky033.monkmode.gymlog.domain.week
import com.bigsky033.monkmode.gymlog.domain.weeks
import java.time.LocalDate
import java.time.YearMonth

/** What the calendar above the Workout shows. */
data class CalendarDays(
    /** The one that is named above the days. In the week view, it is the month of the selected date. */
    val month: YearMonth,
    /** Whether the whole [month] is there. Otherwise, it is only the week of the selected date. */
    val isMonth: Boolean,
    val weeks: List<List<CalendarDay>>,
    val today: LocalDate,
    /** Whether today is not selected, or in another month than the one on screen. */
    val offersToday: Boolean,
    /** The date of the last Workout before the selected date. */
    val previousWorkout: LocalDate?,
    /** The date of the first Workout after the selected date. */
    val nextWorkout: LocalDate?
)

data class CalendarDay(
    val date: LocalDate,
    val isSelected: Boolean,
    val isToday: Boolean,
    val hasWorkout: Boolean,
    /** Whether it only fills a week of the month view, because it is in the month before or after. */
    val isOutside: Boolean
)

/** The calendar while the date [selected] is on screen. The [month] counts only in the month view. */
fun calendarDays(
    selected: LocalDate,
    today: LocalDate,
    workoutDates: List<LocalDate>,
    isMonth: Boolean,
    month: YearMonth = YearMonth.from(selected)
): CalendarDays {
    val shown = if (isMonth) month else YearMonth.from(selected)
    val weeks = if (isMonth) shown.weeks else listOf(selected.week)
    return CalendarDays(
        month = shown,
        isMonth = isMonth,
        weeks = weeks.map { week ->
            week.map {
                CalendarDay(
                    date = it,
                    isSelected = it == selected,
                    isToday = it == today,
                    hasWorkout = it in workoutDates,
                    isOutside = isMonth && YearMonth.from(it) != shown
                )
            }
        },
        today = today,
        offersToday = selected != today || shown != YearMonth.from(today),
        previousWorkout = workoutDates.lastBefore(selected),
        nextWorkout = workoutDates.firstAfter(selected)
    )
}

/** For dates in their order, like [firstAfter]. */
fun List<LocalDate>.lastBefore(date: LocalDate): LocalDate? = lastOrNull { it < date }

fun List<LocalDate>.firstAfter(date: LocalDate): LocalDate? = firstOrNull { it > date }
