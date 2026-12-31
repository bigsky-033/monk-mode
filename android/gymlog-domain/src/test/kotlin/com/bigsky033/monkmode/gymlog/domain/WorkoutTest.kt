package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkoutTest {
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val empty = Workout(LocalDate.of(2027, 1, 4))
    private val weight = legPress.columns.first()
    private val reps = legPress.columns.last()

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
    fun `an added Exercise starts with what was done last time`() {
        val last = WorkoutSet("1", listOf(PartValues(10_000, WeightUnit.Lb, 8)), performed = true)
        val earlier = listOf(WorkoutEntry("a", legPress.id, listOf(last)))

        val set = empty.add(legPress, earlier).entries.single().sets.single()

        assertEquals(last.copy(id = set.id, performed = false), set)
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

    @Test
    fun `a Set without reps cannot be ticked`() {
        val workout = workoutOf(PartValues(10_000, WeightUnit.Kg, reps = null))

        assertEquals(workout, workout.tick("1", legPress))
    }

    @Test
    fun `a Set without a weight can be ticked, and the tick can be removed`() {
        val workout = workoutOf(PartValues(weight = null, unit = WeightUnit.Kg, reps = 8))

        val ticked = workout.tick("1", legPress)

        assertTrue(ticked.firstSet.performed)
        assertEquals(workout, ticked.untick("1"))
    }

    @Test
    fun `ticking changes no other Set`() {
        val workout = workoutOf(PartValues(reps = 8), PartValues(reps = 8))

        val sets = workout.tick("2", legPress).entries.single().sets

        assertEquals(listOf(false, true), sets.map { it.performed })
    }

    @Test
    fun `the values of a ticked Set can still be changed`() {
        val workout = workoutOf(PartValues(10_000, WeightUnit.Kg, 8)).tick("1", legPress)

        val changed = workout
            .changeValue("1", weight, null)
            .changeValue("1", reps, 10)

        assertEquals(PartValues(null, WeightUnit.Kg, 10), changed.firstSet.values.single())
        assertTrue(changed.firstSet.performed)
    }

    @Test
    fun `a ticked Set keeps its reps until new ones are typed`() {
        val workout = workoutOf(PartValues(reps = 8)).tick("1", legPress)

        val emptied = workout.changeValue("1", reps, null)

        assertEquals(workout, emptied)
        assertEquals(12, emptied.changeValue("1", reps, 12).firstSet.values.single().reps)
    }

    @Test
    fun `the reps of a Set without a tick can be emptied`() {
        val workout = workoutOf(PartValues(reps = 8))

        val emptied = workout.changeValue("1", reps, null)

        assertNull(emptied.firstSet.values.single().reps)
    }

    @Test
    fun `continues with the first entry that has a Set without a tick, or with the last one`() {
        fun entry(id: String, vararg performed: Boolean) =
            WorkoutEntry(id, legPress.id, performed.map { WorkoutSet(id, listOf(), it) })

        fun continued(vararg entries: WorkoutEntry) =
            empty.copy(entries = entries.toList()).entryToContinue()?.id

        assertNull(continued())
        assertEquals("b", continued(entry("a", true), entry("b", true, false), entry("c", false)))
        assertEquals("b", continued(entry("a", true), entry("b", true, true)))
    }

    /** One entry with a Set for each of [values]. Their IDs are 1, 2 and so on. */
    private fun workoutOf(vararg values: PartValues): Workout {
        val sets = values.mapIndexed { index, it -> WorkoutSet("${index + 1}", listOf(it)) }
        return empty.copy(entries = listOf(WorkoutEntry("a", legPress.id, sets)))
    }

    private val Workout.firstSet get() = entries.first().sets.first()

    @Test
    fun `a new Default Unit is for new entries, and an old one stays in its unit`() {
        val inKg = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg)
        val inLb = inKg.changeDefaultUnit(inKg.columns.first(), WeightUnit.Lb)

        val workout = Workout(LocalDate.of(2027, 1, 4)).add(inKg)
        val changed = workout.addSet(workout.entries.single().id).add(inLb)

        val units = changed.entries.map { entry -> entry.sets.map { it.values.single().unit } }
        assertEquals(listOf(listOf(WeightUnit.Kg, WeightUnit.Kg), listOf(WeightUnit.Lb)), units)
    }
}
