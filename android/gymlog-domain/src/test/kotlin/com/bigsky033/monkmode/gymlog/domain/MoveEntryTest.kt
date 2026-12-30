package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class MoveEntryTest {
    private val workout = Workout(
        LocalDate.of(2027, 1, 4),
        listOf("a", "b", "c").map {
            WorkoutEntry(it, "back squat", listOf(WorkoutSet("Set of $it", emptyList())))
        },
        note = "출장지 헬스장"
    )
    private val Workout.order get() = entries.joinToString("") { it.id }

    @Test
    fun `an entry moves by one place, up or down`() {
        assertEquals("bac", workout.moveUp("b").order)
        assertEquals("acb", workout.moveDown("b").order)
        assertEquals("bca", workout.moveDown("a").moveDown("a").order)
        assertEquals("cab", workout.moveUp("c").moveUp("c").order)
    }

    @Test
    fun `the first entry cannot move up, and the last one cannot move down`() {
        assertEquals(workout, workout.moveUp("a"))
        assertEquals(workout, workout.moveDown("c"))

        val only = workout.copy(entries = workout.entries.take(1))
        assertEquals(only, only.moveUp("a").moveDown("a"))
    }

    @Test
    fun `an entry that is gone already changes nothing`() {
        assertEquals(workout, workout.moveUp("d").moveDown("d"))
    }

    @Test
    fun `everything but the order stays as it is`() {
        val moved = workout.moveDown("a")

        assertEquals(workout.copy(entries = moved.entries), moved)
        assertEquals(workout.entries.toSet(), moved.entries.toSet())
        assertEquals(workout, moved.moveUp("a"))
    }
}
