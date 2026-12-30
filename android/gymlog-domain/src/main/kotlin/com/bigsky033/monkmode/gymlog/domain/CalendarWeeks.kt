package com.bigsky033.monkmode.gymlog.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** The week that this date is in, from Monday to Sunday. It does not depend on the language or the country. */
val LocalDate.week: List<LocalDate>
    get() {
        val monday = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0L..6L).map(monday::plusDays)
    }

/** Every week with a date of this month. The first and the last one can also have dates of the months next to it. */
val YearMonth.weeks: List<List<LocalDate>>
    get() = generateSequence(atDay(1).week) { it.last().plusDays(1).week }
        .takeWhile { it.first() <= atEndOfMonth() }
        .toList()

/** The most [weeks] that a month can have, such as 30 days that start on a Sunday. */
const val MOST_WEEKS_OF_MONTH = 6
