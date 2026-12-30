package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class SetLabelTest {
    private val airSquat = newExercise("Air squat", ExerciseType.Reps, WeightUnit.Kg)
    private val elliptical = newExercise("Elliptical", ExerciseType.Cardio, WeightUnit.Kg)

    private val workout = Workout(
        LocalDate.of(2027, 1, 4),
        listOf(
            entry("a", airSquat, "와이드", "", "내로우"),
            entry("b", elliptical, "준비", "본운동"),
            entry("c", airSquat, "와이드", "정리")
        )
    )

    @Test
    fun `knows the labels of an Exercise in all its entries, the last one first and each once`() {
        val inAirSquat = workout.labelsOf(airSquat.id, exceptSetId = "")

        assertEquals(listOf("정리", "와이드", "내로우"), inAirSquat)
        assertEquals(listOf("본운동", "준비"), workout.labelsOf(elliptical.id, exceptSetId = ""))
    }

    @Test
    fun `leaves out the label of the Set that gets one, unless another Set has it too`() {
        assertEquals(listOf("정리", "와이드"), workout.labelsOf(airSquat.id, "a3"))
        assertEquals(
            listOf("정리", "내로우", "와이드"),
            workout.labelsOf(airSquat.id, "c1")
        )
    }

    @Test
    fun `a label gets the spelling that is used already`() {
        val used = listOf("본운동", "Wide")

        mapOf(
            "본 운동" to "본운동",
            " wide " to "Wide",
            "와이드" to "와이드",
            " 내로우 " to "내로우",
            "  " to ""
        ).forEach { (typed, expected) ->
            assertEquals(expected, workout.changeLabel("a2", typed, used).label("a2"), typed)
        }
    }

    @Test
    fun `a new label changes nothing else, and an empty one removes it`() {
        val changed = workout.changeLabel("a2", "와이드", emptyList())

        assertEquals("와이드", changed.label("a2"))
        assertEquals(workout, changed.changeLabel("a2", "", emptyList()))
    }

    @Test
    fun `an added Set has the label of the one above`() {
        val sets = workout.addSet("a").entries.first().sets

        assertEquals(listOf("와이드", "", "내로우", "내로우"), sets.map { it.label })
    }

    private fun Workout.label(setId: String) =
        entries.flatMap { it.sets }.single { it.id == setId }.label

    /** Its Sets have the ID of the entry and their number. */
    private fun entry(id: String, exercise: Exercise, vararg labels: String): WorkoutEntry {
        val sets = labels.mapIndexed { index, it ->
            WorkoutSet("$id${index + 1}", listOf(PartValues(reps = 25)), label = it)
        }
        return WorkoutEntry(id, exercise.id, sets)
    }
}
