package com.bigsky033.monkmode.gymlog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class ExerciseTest {
    @Test
    fun `a new Exercise with a weight has a Default Unit`() {
        val exercise = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)

        assertEquals(listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb)), exercise.parts)
    }

    @Test
    fun `a new Exercise without a weight has no Default Unit`() {
        val withoutWeight = ExerciseType.entries - ExerciseType.WeightAndReps

        withoutWeight.forEach { type ->
            assertEquals(listOf(Part(type, null)), newExercise("Plank", type, WeightUnit.Kg).parts)
        }
    }

    @Test
    fun `an Exercise needs a name, and spaces are none`() {
        listOf("", " ", "\u3000\n").forEach { name ->
            assertFailsWith<IllegalArgumentException> {
                newExercise(name, ExerciseType.Reps, WeightUnit.Kg)
            }
        }
    }

    @Test
    fun `spaces around the name of a new Exercise are removed`() {
        assertEquals("레그 프레스", newExercise(" 레그 프레스\u3000", ExerciseType.Reps, WeightUnit.Kg).name)
    }

    @Test
    fun `every new Exercise has its own ID`() {
        val first = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)
        val second = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)

        assertNotEquals(first.id, second.id)
    }
}
