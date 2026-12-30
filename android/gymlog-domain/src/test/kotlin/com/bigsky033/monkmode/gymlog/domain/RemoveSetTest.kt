package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class RemoveSetTest {
    private val first = entry("a", "1", "2", "3")
    private val last = entry("b", "4").copy(note = "천천히 내려가기")
    private val workout = Workout(LocalDate.of(2027, 1, 4), listOf(first, last), note = "출장지 헬스장")

    @Test
    fun `the other Sets stay as they are, and are numbered again`() {
        val changed = workout.markWarmUp("1", true).removeSet("2")

        val sets = listOf(first.sets.first().copy(warmUp = true), first.sets.last())
        assertEquals(workout.copy(entries = listOf(first.copy(sets = sets), last)), changed)
        assertEquals(listOf(null, 1), changed.entries.first().setNumbers)
    }

    @Test
    fun `an entry goes together with its only Set, and the note of the day stays`() {
        assertEquals(workout.copy(entries = listOf(first)), workout.removeSet("4"))
        val onlyLast = workout.copy(entries = listOf(last))
        assertEquals(workout.copy(entries = emptyList()), onlyLast.removeSet("4"))
    }

    @Test
    fun `a Set that is gone already changes nothing`() {
        val changed = workout.removeSet("2")

        assertEquals(changed, changed.removeSet("2"))
    }

    private fun entry(id: String, vararg setIds: String) = WorkoutEntry(
        id,
        "back squat",
        setIds.map { WorkoutSet(it, listOf(PartValues(6_250, WeightUnit.Kg, 5)), performed = true) }
    )
}
