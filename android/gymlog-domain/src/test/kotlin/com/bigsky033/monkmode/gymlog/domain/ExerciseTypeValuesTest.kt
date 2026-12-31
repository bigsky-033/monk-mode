package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Cardio
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Done
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Reps
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Time
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndReps
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndTime
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExerciseTypeValuesTest {
    @Test
    fun `each Exercise Type has its values, in the order on screen`() {
        val values = ExerciseType.entries.associateWith { it.values }

        val expected = mapOf(
            WeightAndReps to listOf(ValueType.Weight, ValueType.Reps),
            Reps to listOf(ValueType.Reps),
            WeightAndTime to listOf(ValueType.Weight, ValueType.Seconds),
            Time to listOf(ValueType.Seconds),
            Cardio to listOf(ValueType.Speed, ValueType.Minutes, ValueType.Incline),
            Done to emptyList()
        )
        assertEquals(expected, values)
        assertEquals(
            listOf(WeightAndReps, WeightAndTime),
            ExerciseType.entries.filter { it.hasWeight }
        )
    }

    @Test
    fun `a Set can be ticked with the required values of its type, and not without them`() {
        fun typesTickedWith(values: PartValues) = ExerciseType.entries.filter { type ->
            val start = logged(type, values)
            val ticked = start.tick("1", exercise(type))
            ticked.set.performed.also { if (!it) assertEquals(start, ticked) }
        }

        assertEquals(listOf(Done), typesTickedWith(PartValues()))
        assertEquals(
            listOf(WeightAndReps, Reps, Done),
            typesTickedWith(PartValues(reps = 8))
        )
        assertEquals(
            listOf(WeightAndTime, Time, Cardio, Done),
            typesTickedWith(PartValues(seconds = 720))
        )
        assertEquals(
            listOf(Done),
            typesTickedWith(PartValues(9_000, WeightUnit.Kg, speed = 850, incline = 400))
        )
    }

    @Test
    fun `with several Parts, each one needs its own values`() {
        val parts = listOf(Part(Reps, null, "Air squat"), Part(Time, null, "Wall sit"))
        val exercise = newSuperset("Air squat + Wall sit", parts)
        fun isTicked(first: PartValues, second: PartValues) =
            workoutOf(listOf(first, second)).tick("1", exercise).set.performed

        assertTrue(isTicked(PartValues(reps = 25), PartValues(seconds = 60)))
        assertFalse(isTicked(PartValues(reps = 25), PartValues()))
        assertFalse(isTicked(PartValues(), PartValues(seconds = 60)))
        assertFalse(isTicked(PartValues(seconds = 60), PartValues(reps = 25)))
    }

    @Test
    fun `a ticked Set keeps its required values, and an optional one can be emptied`() {
        ExerciseType.entries.forEach { type ->
            val columns = exercise(type).columns
            val ticked = columns
                .fold(logged(type, PartValues())) { workout, column ->
                    workout.changeValue("1", column, 700)
                }
                .tick("1", exercise(type))
            assertTrue(ticked.set.performed)

            columns.forEach {
                val emptied = ticked.changeValue("1", it, null).set[it]
                assertEquals(if (it.type.isRequired) 700 else null, emptied, "$it of $type")
                assertEquals(800, ticked.changeValue("1", it, 800).set[it])
            }
        }
    }

    @Test
    fun `each value has its own place, and an empty one is not 0`() {
        val (speed, minutes, incline) = exercise(Cardio).columns
        val typed = mapOf(speed to "8.5", minutes to "12")
        val workout = typed.entries.fold(logged(Cardio, PartValues())) { workout, (column, text) ->
            workout.changeValue("1", column, column.type.parse(text))
        }
        assertEquals(PartValues(seconds = 720, speed = 850), workout.set.values.single())

        val flat = workout.changeValue("1", incline, incline.type.parse("0"))
        assertEquals(
            PartValues(seconds = 720, speed = 850, incline = 0),
            flat.set.values.single()
        )
        val seconds = exercise(Time).columns.single()
        assertEquals(
            PartValues(seconds = 45),
            logged(Time, PartValues()).changeValue("1", seconds, 45).set.values.single()
        )
    }

    @Test
    fun `a value is shown as it was typed`() {
        val typed = listOf(
            ValueType.Weight to listOf("7.5", "102.25", "0"),
            ValueType.Speed to listOf("8.5", "12", "12.25"),
            ValueType.Incline to listOf("4", "0.5", "0"),
            ValueType.Minutes to listOf("12", "12.5", "0.1"),
            ValueType.Seconds to listOf("45", "9999"),
            ValueType.Reps to listOf("12", "0")
        )

        assertEquals(ValueType.entries.toSet(), typed.map { it.first }.toSet())
        typed.forEach { (type, texts) ->
            assertTrue(texts.all(type::accepts), "$type")
            assertEquals(texts, texts.map { type.textOf(type.parse(it)!!) }, "$type")
        }
    }

    @Test
    fun `only a value with decimals takes a decimal point`() {
        ValueType.entries.forEach { assertEquals(it.hasDecimals, it.accepts("7.5"), "$it") }
        assertFalse(ValueType.Minutes.accepts("7.55"))
        assertTrue(ValueType.Speed.accepts("7.55") && ValueType.Incline.accepts("7.55"))
    }

    @Test
    fun `an added Set copies the values of every type`() {
        val cardio = PartValues(seconds = 720, speed = 850, incline = null)

        val sets = logged(Cardio, cardio).addSet("entry").entries.single().sets

        assertEquals(listOf(cardio, cardio), sets.map { it.values.single() })
    }

    private fun exercise(type: ExerciseType) = newExercise(type.name, type, WeightUnit.Kg)

    /** One Set with the ID 1. */
    private fun logged(type: ExerciseType, values: PartValues) =
        workoutOf(listOf(values), exercise(type).id)

    private fun workoutOf(values: List<PartValues>, exerciseId: String = "a") = Workout(
        LocalDate.of(2027, 1, 4),
        listOf(WorkoutEntry("entry", exerciseId, listOf(WorkoutSet("1", values))))
    )

    private val Workout.set get() = entries.single().sets.first()
}
