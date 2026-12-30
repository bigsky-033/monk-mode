package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class WarmUpTest {
    private val sets = (1..4).map {
        WorkoutSet("$it", listOf(PartValues(6_250, WeightUnit.Kg, 5)), performed = it < 3)
    }
    private val entry = WorkoutEntry("a", "back squat", sets)
    private val workout = Workout(LocalDate.of(2027, 1, 4), listOf(entry))

    @Test
    fun `Warm-up Sets have no number, and the others are numbered from 1`() {
        assertEquals(listOf(1, 2, 3, 4), entry.setNumbers)

        assertEquals(listOf(null, null, 1, 2), workout.withWarmUps("1", "2").setNumbers)
        assertEquals(listOf(1, null, 2, null), workout.withWarmUps("2", "4").setNumbers)
        assertEquals(List(4) { null }, workout.withWarmUps("1", "2", "3", "4").setNumbers)
    }

    @Test
    fun `the mark changes nothing else, and can be taken away again`() {
        val marked = workout.markWarmUp("2", true)

        val expected = sets.map { if (it.id == "2") it.copy(warmUp = true) else it }
        assertEquals(expected, marked.entries.single().sets)
        assertEquals(marked, marked.markWarmUp("2", true))
        assertEquals(workout, marked.markWarmUp("2", false))
    }

    @Test
    fun `an added Set is no Warm-up Set, also when the one above is`() {
        val changed = workout.markWarmUp("4", true).addSet("a").entries.single()

        assertEquals(listOf(1, 2, 3, null, 4), changed.setNumbers)
    }

    @Test
    fun `a ticked Warm-up Set stays one after Finish`() {
        val finished = workout.markWarmUp("1", true).markWarmUp("3", true).finish()

        assertEquals(listOf(null, 1), finished.entries.single().setNumbers)
    }

    private fun Workout.withWarmUps(vararg setIds: String) =
        setIds.fold(this) { workout, id -> workout.markWarmUp(id, true) }.entries.single()
}
