package com.bigsky033.monkmode.gymlog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoutineTest {
    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
    private val wallSit = newExercise("월 싯", ExerciseType.Time, WeightUnit.Kg)
    private val routine = Routine(
        id = "routine",
        name = "맨몸 데이",
        entries = listOf(
            RoutineEntry("a", "elliptical", targetSets = 3),
            RoutineEntry("b", airSquat.id, 4, "20–25", note = "천천히 내려가기"),
            RoutineEntry("c", "box jump", 3, "10")
        )
    )
    private val Routine.order get() = entries.joinToString("") { it.id }

    @Test
    fun `a new Routine has a name without spaces around it, and no entries`() {
        val new = newRoutine(" 벤치 데이 ")

        assertEquals("벤치 데이", new.name)
        assertEquals(emptyList(), new.entries)
        assertTrue(new.id != newRoutine("벤치 데이").id)
    }

    @Test
    fun `a Routine without a name cannot exist`() {
        assertFailsWith<IllegalArgumentException> { newRoutine(" ") }
        assertFailsWith<IllegalArgumentException> { routine.rename("") }
        assertFailsWith<IllegalArgumentException> { routine.duplicate("\n") }
    }

    @Test
    fun `another name changes nothing else`() {
        assertEquals(routine.copy(name = "데드리프트 데이"), routine.rename(" 데드리프트 데이 "))
    }

    @Test
    fun `a copy has the same entries, but shares nothing with the original`() {
        val copy = routine.duplicate("맨몸 데이 2")

        assertEquals("맨몸 데이 2", copy.name)
        assertEquals(
            routine.entries.map { it.copy(id = "") },
            copy.entries.map { it.copy(id = "") }
        )
        val ids = listOf(routine, copy).flatMap { it.entries.map(RoutineEntry::id) + it.id }
        assertEquals(8, ids.toSet().size)
    }

    @Test
    fun `an Exercise is added at the end, without a Target, and also a second time`() {
        val added = routine.add(wallSit).add(airSquat)

        assertEquals(routine.entries, added.entries.take(3))
        assertEquals(
            listOf(RoutineEntry("", wallSit.id), RoutineEntry("", airSquat.id)),
            added.entries.drop(3).map { it.copy(id = "") }
        )
        assertEquals(5, added.entries.map { it.id }.toSet().size)
    }

    @Test
    fun `an entry moves by one place, but never past the end`() {
        assertEquals("bac", routine.moveUp("b").order)
        assertEquals("bca", routine.moveDown("a").moveDown("a").order)
        assertEquals(routine, routine.moveUp("a").moveDown("c").moveUp("d"))
        assertEquals(routine, routine.moveDown("a").moveUp("a"))
    }

    @Test
    fun `removes only the one entry`() {
        assertEquals(
            routine.copy(entries = routine.entries - routine.entries[1]),
            routine.removeEntry("b")
        )
        assertEquals(routine, routine.removeEntry("d"))
    }

    @Test
    fun `changes each part of an entry alone`() {
        val entry = routine.entries[1]
        fun Routine.changed() = entries[1].also {
            assertEquals(routine.entries - entry, entries - it)
        }

        assertEquals(entry.copy(targetSets = 5), routine.changeTargetSets("b", 5).changed())
        assertEquals(entry.copy(targetSets = null), routine.changeTargetSets("b", null).changed())
        assertEquals(
            entry.copy(targetReps = "8–12"),
            routine.changeTargetReps("b", " 8–12 ").changed()
        )
        assertEquals(entry.copy(targetReps = ""), routine.changeTargetReps("b", " ").changed())
        assertEquals(
            entry.copy(note = "벨트 없이\n안장 4칸"),
            routine.changeNoteOfEntry("b", "벨트 없이\n안장 4칸\n").changed()
        )
    }

    @Test
    fun `the number of Sets is from 1 to 99, or missing`() {
        listOf("", "1", "10", "99").forEach { assertTrue(isTargetSetsInput(it), it) }
        listOf("0", "05", "100", "3.", "-3", " 3", "3세트").forEach {
            assertFalse(isTargetSetsInput(it), it)
        }
        listOf(0, 100, -3).forEach {
            assertFailsWith<IllegalArgumentException> { routine.changeTargetSets("a", it) }
        }
    }
}
