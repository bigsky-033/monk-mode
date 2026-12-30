package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class SwapEntryTest {
    private val hipThrust = newExercise("Hip thrust", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val legExtension =
        newExercise("Leg extension", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val warmUp = WorkoutSet(
        "1",
        listOf(PartValues(4_500, WeightUnit.Kg, 12, originalWeight = 9_900)),
        performed = true,
        warmUp = true
    )
    private val ticked = WorkoutSet(
        "2",
        listOf(PartValues(7_500, WeightUnit.Kg, 11)),
        performed = true,
        label = "와이드",
        note = "벨트 없이"
    )
    private val notTicked = ticked.copy(id = "3", performed = false)
    private val entry = WorkoutEntry(
        "b",
        hipThrust.id,
        listOf(warmUp, notTicked, ticked),
        note = "천천히 내려가기"
    )
    private val others = listOf("a", "c").map { entry.copy(id = it, sets = listOf(notTicked)) }
    private val workout = Workout(
        LocalDate.of(2027, 1, 4),
        listOf(others.first(), entry, others.last()),
        note = "출장지 헬스장"
    )

    @Test
    fun `without ticked Sets, the new entry takes the place of the old one`() {
        val untouched = workout.copy(entries = others)

        val swapped = untouched.swap("a", legExtension)

        val new = swapped.entries.first()
        assertEquals(untouched.copy(entries = listOf(new, others.last())), swapped)
        assertNew(new)
    }

    @Test
    fun `ticked Sets stay as they are with the note, and the new entry comes right below`() {
        val swapped = workout.swap("b", legExtension)

        val new = swapped.entries[2]
        val old = entry.copy(sets = listOf(warmUp, ticked))
        assertEquals(
            workout.copy(entries = listOf(others.first(), old, new, others.last())),
            swapped
        )
        assertNew(new)
    }

    /** Like an added one, with an ID of its own. */
    private fun assertNew(entry: WorkoutEntry) {
        val added = workout.add(legExtension).entries.last()
        assertEquals(
            added.copy(
                id = entry.id,
                sets = added.sets.map {
                    it.copy(id = entry.sets.single().id)
                }
            ),
            entry
        )
        assertEquals(false, entry.id in workout.entries.map { it.id })
    }

    @Test
    fun `the Exercise that the entry has already changes nothing`() {
        assertEquals(workout, workout.swap("b", hipThrust))
    }

    @Test
    fun `an entry that is gone already changes nothing`() {
        assertEquals(workout, workout.swap("d", legExtension))
    }
}
