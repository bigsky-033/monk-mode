package com.bigsky033.monkmode.gymlog.domain

import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TablePeriodTest {
    private val airSquat =
        Exercise("ex-1", "에어 스쿼트", listOf(partOf(ExerciseType.Reps, WeightUnit.Kg)))
    private val trained = listOf(9, 10, 12, 14, 15).map(::may)
    private val log = log(trained.map { workout(it, performed = true) })

    @Test
    fun `without a period, every Workout is in the table`() {
        assertEquals(trained, datesIn(log, period = null))
        assertTrue(log.hasPerformedSets(period = null))
    }

    @Test
    fun `the first and the last date are in the period, and the days next to it are not`() {
        assertEquals(listOf(may(10), may(12), may(14)), datesIn(log, Period(may(10), may(14))))
    }

    @Test
    fun `a period can have a single day`() {
        val day = Period(may(12), may(12))

        assertEquals(listOf(may(12)), datesIn(log, day))
        assertTrue(log.hasPerformedSets(day))
    }

    @Test
    fun `a period can start before the first Workout and end after the last one`() {
        assertEquals(trained, datesIn(log, Period(may(1), may(31))))
    }

    @Test
    fun `a period without a ticked Set has no table`() {
        val notTicked = log(
            listOf(workout(may(10), performed = true), workout(may(12), performed = false))
        )
        listOf(Period(may(11), may(11)), Period(may(11), may(13))).forEach {
            assertNull(encodeTable(notTicked, it))
            assertFalse(notTicked.hasPerformedSets(it))
        }
    }

    @Test
    fun `a period cannot end before it starts`() {
        assertFailsWith<IllegalArgumentException> { Period(may(12), may(11)) }
    }

    private fun may(day: Int) = LocalDate.of(2030, 5, day)

    private fun workout(date: LocalDate, performed: Boolean): Workout {
        val set = WorkoutSet("", listOf(PartValues(reps = 25)), performed)
        return Workout(date, listOf(WorkoutEntry("", airSquat.id, listOf(set))))
    }

    private fun log(workouts: List<Workout>) = Backup(
        exercises = listOf(airSquat),
        routines = emptyList(),
        workouts = workouts.map { SavedWorkout(it, Instant.EPOCH) }
    )

    private fun datesIn(log: Backup, period: Period?): List<LocalDate> =
        encodeTable(log, period)!!.lines().drop(1).filter { it.isNotEmpty() }
            .map { LocalDate.parse(it.substringBefore(',')) }
}
