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

    @Test
    fun `an entry from a Routine keeps the Target, and not the note from there`() {
        val fromRoutine = entry.copy(
            routineId = "routine",
            targetSets = 3,
            targetReps = "8–12",
            routineNote = "천천히 내려가기"
        )

        val (old, new) = workout.copy(entries = listOf(fromRoutine))
            .swap("b", legExtension).entries

        // What was done with the old one was done with its note
        assertEquals(fromRoutine.copy(sets = listOf(warmUp, ticked)), old)
        val withoutRoutine = new.copy(routineId = null, targetSets = null, targetReps = "")
        assertNew(withoutRoutine.copy(sets = new.sets.take(1)))
        assertEquals("routine", new.routineId)
        assertEquals(3 to "8–12", new.targetSets to new.targetReps)
        assertEquals(3, new.sets.size)
    }

    @Test
    fun `the new entry starts with what was done last time, first of all in the same Routine`() {
        val values = PartValues(6_500, WeightUnit.Lb, reps = 20)
        val inRoutine = WorkoutEntry(
            "y",
            legExtension.id,
            listOf(WorkoutSet("5", listOf(values), performed = true)),
            routineId = "routine"
        )
        val later = inRoutine.copy(
            sets = listOf(WorkoutSet("6", listOf(values.copy(reps = 18)), performed = true)),
            routineId = null
        )
        val earlier = listOf(later, inRoutine)
        fun swapped(old: WorkoutEntry) = workout.copy(entries = listOf(old))
            .swap("b", legExtension, earlier).entries.last().sets.single()

        val sameRoutine = swapped(entry.copy(routineId = "routine"))
        assertEquals(listOf(values) to false, sameRoutine.values to sameRoutine.performed)
        assertEquals(listOf(values.copy(reps = 18)), swapped(entry).values)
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
