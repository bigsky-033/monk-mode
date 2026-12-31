package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FinishWorkoutTest {
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val monday = LocalDate.of(2027, 1, 4)

    @Test
    fun `Finish leaves only the ticked Sets, in their order, and no entry without one`() {
        val workout = workoutOf(
            entry("a", set("1"), set("2")),
            entry("b", set("3", performed = true), set("4"), set("5", performed = true)),
            entry("c", set("6")),
            entry("d", set("7", performed = true))
        )

        val finished = workout.finish()

        val expected = workoutOf(
            entry("b", set("3", performed = true), set("5", performed = true)),
            entry("d", set("7", performed = true))
        )
        assertEquals(expected.copy(finished = true), finished)
    }

    @Test
    fun `Finish changes nothing when no Set is ticked`() {
        listOf(workoutOf(), workoutOf(entry("a", set("1"), set("2")))).forEach {
            assertEquals(it, it.finish())
            assertFalse(it.finish().finished)
        }
    }

    @Test
    fun `a forgotten Workout is finished in the same way, but nothing stays without a tick`() {
        val ticked = workoutOf(
            entry("a", set("1", performed = true), set("2")),
            entry("b", set("3"))
        )
        assertEquals(ticked.finish(), ticked.finishForgotten())

        listOf(workoutOf(), workoutOf(entry("a", set("1"), set("2")))).forEach {
            assertNull(it.finishForgotten())
        }
    }

    @Test
    fun `a forgotten Workout with only a note stays as it is, wherever the note is`() {
        val workout = workoutOf(entry("a", set("1"), set("2")), entry("b", set("3")))
        val notes = listOf<Workout.(String) -> Workout>(
            { changeNoteOfSet("2", it) },
            { changeNoteOfEntry("b", it) },
            { changeNote(it) }
        )
        notes.forEach { write ->
            val noted = workout.write("벨트 없이")
            assertEquals(noted, noted.finishForgotten())

            assertNull(workout.write(" \n ").finishForgotten())

            val ticked = noted.changeSet("1") { it.copy(performed = true) }
            assertEquals(ticked.finish(), ticked.finishForgotten())
        }
    }

    @Test
    fun `Finish forgets the Original Weight, but keeps every other value`() {
        val values = PartValues(4_500, WeightUnit.Kg, 8, 720, 850, 400, originalWeight = 10_000)
        val switched = WorkoutSet("1", listOf(values), performed = true)

        val finished = workoutOf(entry("a", switched)).finish()

        assertEquals(
            listOf(values.copy(originalWeight = null)),
            finished.performedSets.single().values
        )
    }

    @Test
    fun `finishing twice is the same as once`() {
        val finished = workoutOf(entry("a", set("1", performed = true), set("2"))).finish()

        assertEquals(finished, finished.finish())
    }

    @Test
    fun `a Workout from before gets only the units that it does not have yet`() {
        val reps = PartValues(reps = 25)
        val inKg = PartValues(2_200, WeightUnit.Kg, reps = 15)
        fun setOf(id: String, values: PartValues) = WorkoutSet(id, listOf(values))
        val newer = workoutOf(
            entry("a", setOf("1", PartValues(4_500, WeightUnit.Lb, reps = 8))),
            entry("b", setOf("3", inKg.copy(unit = WeightUnit.Lb)))
        )
        fun before(unit: WeightUnit?) = workoutOf(
            entry("a", setOf("1", reps.copy(unit = unit)), setOf("2", reps.copy(unit = unit))),
            entry("b", setOf("3", inKg)),
            entry("c", setOf("4", reps))
        )

        assertEquals(before(WeightUnit.Lb), before(unit = null).withNewUnitsOf(newer))
    }

    @Test
    fun `a finished Workout that is edited again is in progress, with all its Sets`() {
        val workout = workoutOf(entry("a", set("1", performed = true)))

        assertEquals(workout, workout.finish().reopen())
    }

    @Test
    fun `an added Exercise puts a finished Workout in progress again`() {
        val finished = workoutOf(entry("a", set("1", performed = true))).finish()
        assertTrue(finished.finished)

        val workout = finished.add(legPress)

        assertFalse(workout.finished)
        assertEquals(finished.entries, workout.entries.dropLast(1))
    }

    private fun workoutOf(vararg entries: WorkoutEntry) = Workout(monday, entries.toList())

    private fun entry(id: String, vararg sets: WorkoutSet) =
        WorkoutEntry(id, legPress.id, sets.toList())

    private fun set(id: String, performed: Boolean = false) =
        WorkoutSet(id, listOf(PartValues(10_000, WeightUnit.Lb, 8)), performed)
}
