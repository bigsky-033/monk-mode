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

    @Test
    fun `once used, only reps can become something else, and only weight and reps`() {
        val changes = ExerciseType.entries.flatMap { old ->
            ExerciseType.entries.filter { it != old && old.canBecome(it) }.map { old to it }
        }

        assertEquals(listOf(ExerciseType.Reps to ExerciseType.WeightAndReps), changes)
    }

    @Test
    fun `another type has a Default Unit only with a weight`() {
        val plank = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)

        val withWeight = plank.changeType(ExerciseType.WeightAndReps, WeightUnit.Lb)

        assertEquals(listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb)), withWeight.parts)
        assertEquals(plank, withWeight.changeType(ExerciseType.Time, WeightUnit.Lb))
    }

    @Test
    fun `a Superset cannot lose its Parts to a new type`() {
        val plank = newExercise("Plank + Curl", ExerciseType.Time, WeightUnit.Kg)
        val superset = plank.copy(parts = plank.parts + plank.parts)

        assertFailsWith<IllegalArgumentException> {
            superset.changeType(ExerciseType.Reps, WeightUnit.Kg)
        }
    }
}
