package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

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
