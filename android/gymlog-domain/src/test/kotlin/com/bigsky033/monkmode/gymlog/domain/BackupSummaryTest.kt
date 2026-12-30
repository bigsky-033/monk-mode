package com.bigsky033.monkmode.gymlog.domain

import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupSummaryTest {
    private val squat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val first = LocalDate.of(2030, 5, 12)
    private val last = LocalDate.of(2030, 6, 1)

    @Test
    fun `counts everything, in any order`() {
        val hidden = newExercise("Wall sit", ExerciseType.Time, WeightUnit.Kg).copy(hidden = true)
        val dates = listOf(last, first, first.plusDays(2))
        val workouts = dates.map { SavedWorkout(Workout(it, emptyList()), Instant.EPOCH) }

        val summary = Backup(listOf(squat, hidden), workouts).summary()

        assertEquals(BackupSummary(exercises = 2, workouts = 3, dates = first..last), summary)
        assertFalse(summary.isEmpty)
    }

    @Test
    fun `without a Workout there are no dates`() {
        val summary = Backup(listOf(squat), emptyList()).summary()

        assertEquals(BackupSummary(exercises = 1, workouts = 0, dates = null), summary)
        assertFalse(summary.isEmpty)
        assertTrue(Backup(emptyList(), emptyList()).summary().isEmpty)
    }
}
