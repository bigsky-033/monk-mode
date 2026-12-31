package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ValueColumnTest {
    private val parts = listOf(
        Part(ExerciseType.WeightAndReps, WeightUnit.Lb, "Pullover"),
        Part(ExerciseType.Done, null, "Stretching"),
        Part(ExerciseType.WeightAndReps, WeightUnit.Kg, "Shrug")
    )
    private val exercise = Exercise("a", "Pullover + Stretching + Shrug", parts)

    @Test
    fun `the columns are the values of one Part after the other`() {
        val expected = listOf(
            ValueColumn(ValueType.Weight, listOf(0)),
            ValueColumn(ValueType.Reps, listOf(0)),
            ValueColumn(ValueType.Weight, listOf(2)),
            ValueColumn(ValueType.Reps, listOf(2))
        )

        assertEquals(expected, exercise.columns)
    }

    @Test
    fun `each weight has a Default Unit of its own`() {
        val (weightOfPullover, _, weightOfShrug) = exercise.columns
        val units = exercise.columns.map(exercise::defaultUnitOf)
        assertEquals(listOf(WeightUnit.Lb, null, WeightUnit.Kg, null), units)

        val inKg = exercise.changeDefaultUnit(weightOfPullover, WeightUnit.Kg)
        val shrugInLb = inKg.changeDefaultUnit(weightOfShrug, WeightUnit.Lb)

        assertEquals(
            listOf(WeightUnit.Kg, null, WeightUnit.Lb),
            shrugInLb.parts.map {
                it.defaultUnit
            }
        )
    }

    @Test
    fun `up to three values without cardio fit into one row, and one Part always does`() {
        fun fits(vararg types: ExerciseType, sharedWeight: Boolean = false): Boolean {
            val parts = types.mapIndexed { index, it -> partOf(it, WeightUnit.Kg, "Part $index") }
            return newSuperset("Superset", parts, sharedWeight).fitsOneRow
        }
        val withWeight = ExerciseType.WeightAndReps
        val reps = ExerciseType.Reps
        val timed = ExerciseType.WeightAndTime

        assertTrue(fits(withWeight, withWeight, sharedWeight = true))
        assertTrue(fits(withWeight, reps))
        assertTrue(fits(reps, ExerciseType.Time, reps, ExerciseType.Done))
        assertTrue(fits(timed, reps))
        assertTrue(fits(withWeight, timed, sharedWeight = true))
        assertFalse(fits(withWeight, timed))
        assertFalse(fits(withWeight, withWeight))
        assertFalse(fits(withWeight, withWeight, withWeight, sharedWeight = true))
        assertFalse(fits(reps, reps, reps, reps))
        assertFalse(fits(ExerciseType.Cardio, ExerciseType.Done))
        ExerciseType.entries.forEach {
            assertTrue(newExercise("Exercise", it, WeightUnit.Kg).fitsOneRow)
        }
    }

    @Test
    fun `a number that is entered in a column is only in that one`() {
        val empty = Workout(LocalDate.of(2027, 1, 4)).add(exercise)
        val id = empty.entries.single().sets.single().id

        exercise.columns.forEach { column ->
            val set = empty.changeValue(id, column, 800).entries.single().sets.single()

            val numbers = exercise.columns.associateWith { set[it] }.filterValues { it != null }
            assertEquals(mapOf(column to 800), numbers)
            assertEquals(listOf(WeightUnit.Lb, null, WeightUnit.Kg), set.values.map { it.unit })
        }
    }
}
