package com.bigsky033.monkmode.gymlog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MinutesAndSecondsTest {
    @Test
    fun `minutes show their seconds, unless they are a whole number`() {
        assertEquals(
            listOf(null, null, null, "12:18", "12:30", "0:06", "90:30", "9999:54", null, null),
            listOf("", "12", "12.", "12.3", "12,5", ".1", "90.5", "9999.9", "0", "10.0")
                .map { ValueType.Minutes.textFor(it) }
        )
    }

    @Test
    fun `seconds show their minutes from 60 on`() {
        assertEquals(
            listOf(null, null, null, "1:00", "1:01", "2:10", "166:39"),
            listOf("", "45", "59", "60", "61", "130", "9999").map { ValueType.Seconds.textFor(it) }
        )
    }

    @Test
    fun `a value that is no time shows none`() {
        listOf(ValueType.Weight, ValueType.Reps, ValueType.Speed, ValueType.Incline).forEach {
            assertNull(it.textFor("130"), "$it")
        }
    }

    private fun ValueType.textFor(typed: String) = parse(typed)?.let(::minutesAndSeconds)?.text
}
