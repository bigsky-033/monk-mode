package com.bigsky033.monkmode.gymlog.domain

import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class BackupTest {
    private val squat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)

    private fun backup(values: PartValues) = Workout(LocalDate.of(2030, 5, 14), emptyList())
        .add(squat)
        .let {
            it.changeSet(it.entries.single().sets.single().id) { it.copy(values = listOf(values)) }
        }
        .let { Backup(listOf(squat), listOf(SavedWorkout(it, Instant.EPOCH))) }

    @Test
    fun `two Backups are the same in a file when only their IDs and Original Weights differ`() {
        val one = backup(PartValues(6250, WeightUnit.Kg, reps = 5))
        val other = backup(PartValues(6250, WeightUnit.Kg, reps = 5, originalWeight = 13_800))
        assertNotEquals(one, other)

        assertEquals(one.asInFile(), other.asInFile())
        assertNotEquals(one.asInFile(), backup(PartValues(6250, WeightUnit.Kg, 4)).asInFile())
    }
}
