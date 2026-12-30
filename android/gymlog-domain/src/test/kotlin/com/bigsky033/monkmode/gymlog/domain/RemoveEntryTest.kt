package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class RemoveEntryTest {
    private val entries = listOf("a", "b").map {
        WorkoutEntry(it, "back squat", listOf(WorkoutSet("Set of $it", emptyList())))
    }
    private val workout = Workout(LocalDate.of(2027, 1, 4), entries, note = "출장지 헬스장")

    @Test
    fun `an entry goes with all its Sets, and the others stay as they are`() {
        assertEquals(workout.copy(entries = entries.drop(1)), workout.removeEntry("a"))
    }

    @Test
    fun `without any entry left, the Workout is still in progress and keeps its note`() {
        val empty = workout.removeEntry("a").removeEntry("b")

        assertEquals(workout.copy(entries = emptyList()), empty)
    }

    @Test
    fun `an entry that is gone already changes nothing`() {
        assertEquals(workout, workout.removeEntry("c"))
    }
}
