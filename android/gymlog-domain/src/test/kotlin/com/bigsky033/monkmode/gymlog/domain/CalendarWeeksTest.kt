package com.bigsky033.monkmode.gymlog.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CalendarWeeksTest {
    @Test
    fun `a week goes from Monday to Sunday, whatever its date`() {
        val week = days(LocalDate.of(2027, 3, 8), LocalDate.of(2027, 3, 14))

        assertEquals(7, week.size)
        week.forEach { assertEquals(week, it.week) }
    }

    @Test
    fun `a week also starts on Monday where people start it on Sunday`() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals(DayOfWeek.MONDAY, LocalDate.of(2027, 3, 14).week.first().dayOfWeek)
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `a week can be in two years`() = assertEquals(
        days(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3)),
        LocalDate.of(2027, 1, 1).week
    )

    @Test
    fun `December and January have the week between them in common`() {
        val december = YearMonth.of(2026, 12).weeks
        val january = YearMonth.of(2027, 1).weeks

        assertShows(december, LocalDate.of(2026, 11, 30), LocalDate.of(2027, 1, 3), weeks = 5)
        assertShows(january, LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 31), weeks = 5)
        assertEquals(december.last(), january.first())
    }

    @Test
    fun `a February that starts on Monday has four weeks, and no other dates`() = assertShows(
        YearMonth.of(2027, 2).weeks,
        LocalDate.of(2027, 2, 1),
        LocalDate.of(2027, 2, 28),
        weeks = 4
    )

    @Test
    fun `February has 29 days in a leap year`() {
        val weeks = YearMonth.of(2028, 2).weeks

        assertShows(weeks, LocalDate.of(2028, 1, 31), LocalDate.of(2028, 3, 5), weeks = 5)
        assertTrue(LocalDate.of(2028, 2, 29) in weeks.last())
    }

    @Test
    fun `the 29th day can need a week of its own`() = assertShows(
        // In 2044, 1 February is a Monday
        YearMonth.of(2044, 2).weeks,
        LocalDate.of(2044, 2, 1),
        LocalDate.of(2044, 3, 6),
        weeks = 5
    )

    @Test
    fun `a long month that starts on Saturday has six weeks`() = assertShows(
        YearMonth.of(2027, 5).weeks,
        LocalDate.of(2027, 4, 26),
        LocalDate.of(2027, 6, 6),
        weeks = MOST_WEEKS_OF_MONTH
    )

    @Test
    fun `every month has all its dates in order, and no week without one`() {
        // After 28 years, the weekdays and the leap years repeat
        val months = generateSequence(YearMonth.of(2024, 1)) { it.plusMonths(1) }.take(28 * 12)

        months.forEach { month ->
            val weeks = month.weeks
            val dates = weeks.flatten()
            assertEquals(days(dates.first(), dates.last()), dates, "$month")
            assertTrue(days(month.atDay(1), month.atEndOfMonth()).all { it in dates }, "$month")
            assertTrue(weeks.size in 4..MOST_WEEKS_OF_MONTH, "$month")
            weeks.forEach { week ->
                assertEquals(week.first().week, week, "$month")
                assertTrue(week.any { YearMonth.from(it) == month }, "$month")
            }
        }
    }

    private fun assertShows(
        shown: List<List<LocalDate>>,
        first: LocalDate,
        last: LocalDate,
        weeks: Int
    ) {
        assertEquals(weeks, shown.size)
        assertEquals(days(first, last), shown.flatten())
    }

    private fun days(first: LocalDate, last: LocalDate): List<LocalDate> =
        generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.toList()
}
