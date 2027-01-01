package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate

/** From the [first] to the [last] date, both included. */
data class Period(val first: LocalDate, val last: LocalDate) {
    init {
        require(first <= last) { "It ends before it starts" }
    }

    operator fun contains(date: LocalDate): Boolean = date in first..last
}
