package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class WorkoutTest {
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val empty = Workout(LocalDate.of(2027, 1, 4))

    @Test
    fun `an added Exercise is the last entry, and has one empty Set in its Default Unit`() {
        val workout = empty.add(legPress).add(legCurl)

        assertEquals(listOf(legPress.id, legCurl.id), workout.entries.map { it.exerciseId })
        assertEquals(
            listOf(PartValues(weight = null, unit = WeightUnit.Lb, reps = null)),
            workout.entries.first().sets.single().values
        )
        assertFalse(workout.entries.first().sets.single().performed)
    }

    @Test
    fun `an Exercise can be in a Workout twice`() {
        val workout = empty.add(legPress).add(legPress)

        assertEquals(2, workout.entries.map { it.id }.distinct().size)
        assertEquals(2, workout.entries.flatMap { it.sets }.map { it.id }.distinct().size)
    }

    @Test
    fun `an added Set copies the values and the unit of the Set above, but not its tick`() {
        val above = WorkoutSet("1", listOf(PartValues(10_000, WeightUnit.Lb, 8)), performed = true)
        val workout = empty.copy(entries = listOf(WorkoutEntry("a", legPress.id, listOf(above))))

        val sets = workout.addSet("a").entries.single().sets

        assertEquals(above, sets.first())
        assertEquals(above.copy(id = sets.last().id, performed = false), sets.last())
        assertEquals(2, sets.map { it.id }.distinct().size)
    }

    @Test
    fun `an added Set changes no other entry`() {
        val workout = empty.add(legPress).add(legCurl)

        val changed = workout.addSet(workout.entries.last().id)

        assertEquals(workout.entries.first(), changed.entries.first())
        assertEquals(2, changed.entries.last().sets.size)
    }
}
