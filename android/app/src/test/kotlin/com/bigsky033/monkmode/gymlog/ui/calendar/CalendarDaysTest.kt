package com.bigsky033.monkmode.gymlog.ui.calendar

import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CalendarDaysTest {
    private val today = LocalDate.of(2027, 1, 4)
    private val yesterday = today.minusDays(1)
    private val newYearsEve = LocalDate.of(2026, 12, 31)

    @Test
    fun `the month view shows every week of the month, and what is outside of it`() {
        val calendar = calendarDays(today, today, emptyList(), isMonth = true)

        assertEquals(YearMonth.of(2027, 1), calendar.month)
        assertEquals(5, calendar.weeks.size)
        assertEquals(
            (28L..31L).map { LocalDate.of(2026, 12, 1).plusDays(it - 1) },
            calendar.days.filter { it.isOutside }.map { it.date }
        )
    }

    @Test
    fun `the week view shows the week of the selected date, in one color`() {
        val calendar = calendarDays(newYearsEve, today, emptyList(), isMonth = false)

        assertEquals(YearMonth.of(2026, 12), calendar.month)
        assertEquals(1, calendar.weeks.size)
        assertTrue(newYearsEve in calendar.days.map { it.date })
        assertFalse(calendar.days.any { it.isOutside })
    }

    @Test
    fun `the week view stays with the selected date, whatever month was on screen before`() =
        assertEquals(
            calendarDays(today, today, emptyList(), isMonth = false),
            calendarDays(today, today, emptyList(), isMonth = false, YearMonth.of(2025, 6))
        )

    @Test
    fun `marks today, the selected date and every date with a Workout`() {
        val dates = listOf(newYearsEve, yesterday, LocalDate.of(2027, 3, 1))
        val calendar = calendarDays(yesterday, today, dates, isMonth = true)

        assertEquals(listOf(today), calendar.datesThat { it.isToday })
        assertEquals(listOf(yesterday), calendar.datesThat { it.isSelected })
        assertEquals(listOf(newYearsEve, yesterday), calendar.datesThat { it.hasWorkout })
    }

    @Test
    fun `offers today unless it is selected and its month is on screen`() {
        fun offersToday(selected: LocalDate, isMonth: Boolean, month: YearMonth) =
            calendarDays(selected, today, emptyList(), isMonth, month).offersToday
        val january = YearMonth.of(2027, 1)
        val december = YearMonth.of(2026, 12)

        assertFalse(offersToday(today, isMonth = true, january))
        assertFalse(offersToday(today, isMonth = false, january))
        // December does not show 4 January
        assertTrue(offersToday(today, isMonth = true, december))
        assertTrue(offersToday(yesterday, isMonth = true, january))
        assertTrue(offersToday(yesterday, isMonth = false, january))
    }

    @Test
    fun `knows the Workouts before and after the selected date, however far away`() {
        val dates = listOf(LocalDate.of(2025, 6, 2), newYearsEve, today, LocalDate.of(2027, 3, 1))
        fun around(selected: LocalDate) = calendarDays(selected, today, dates, isMonth = true).let {
            it.previousWorkout to it.nextWorkout
        }

        assertEquals(null to dates[1], around(dates[0]))
        assertEquals(dates[0] to dates[2], around(dates[1]))
        // This one has no Workout itself
        assertEquals(dates[1] to dates[2], around(yesterday))
        assertEquals(dates[2] to null, around(dates[3]))
    }

    private val CalendarDays.days get() = weeks.flatten()

    private fun CalendarDays.datesThat(match: (CalendarDay) -> Boolean) =
        days.filter(match).map { it.date }
}
