package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class NotesTest {
    private val sets = (1..2).map { WorkoutSet("$it", listOf(PartValues(6_250, WeightUnit.Kg, 5))) }
    private val entries = listOf(
        WorkoutEntry("a", "back squat", sets),
        WorkoutEntry("b", "hip thrust", sets.map { it.copy(id = "b${it.id}") })
    )
    private val workout = Workout(LocalDate.of(2027, 1, 4), entries)

    @Test
    fun `a Set, an entry and the whole Workout have a note of their own`() {
        val changed = workout.changeNoteOfSet("2", "벨트 없이")
            .changeNoteOfEntry("b", "천천히 내려가기")
            .changeNote("출장지 헬스장")

        val withNotes = listOf(
            entries.first().copy(sets = listOf(sets.first(), sets.last().copy(note = "벨트 없이"))),
            entries.last().copy(note = "천천히 내려가기")
        )
        assertEquals(workout.copy(entries = withNotes, note = "출장지 헬스장"), changed)
        assertEquals(
            workout,
            changed.changeNoteOfSet("2", "").changeNoteOfEntry("b", "").changeNote("")
        )
    }

    @Test
    fun `a note keeps its lines, but not the spaces and empty lines around it`() {
        val typed = " 벨트 없이\n\n천천히 내려가기 \n"
        val expected = "벨트 없이\n\n천천히 내려가기"

        val changed = workout.changeNoteOfSet("1", typed).changeNoteOfEntry("a", typed)
            .changeNote(typed)

        val entry = changed.entries.first()
        listOf(entry.sets.first().note, entry.note, changed.note).forEach {
            assertEquals(expected, it)
        }
        assertEquals("", workout.changeNote(" \n ").note)
    }

    @Test
    fun `an added Set does not have the note of the one above`() {
        val changed = workout.changeNoteOfSet("2", "벨트 없이").addSet("a").entries.first()

        assertEquals(listOf("", "벨트 없이", ""), changed.sets.map { it.note })
    }

    @Test
    fun `Finish keeps the notes and labels of what was done`() {
        val noted = workout.changeNote("출장지 헬스장")
            .changeNoteOfEntry("a", "천천히 내려가기").changeNoteOfEntry("b", "벤치 낮은 쪽")
            .changeNoteOfSet("1", "벨트 없이").changeLabel("1", "와이드", emptyList())
        val ticked = noted.changeSet("1") { it.copy(performed = true) }

        val finished = ticked.finish()

        val done = ticked.entries.first().copy(sets = ticked.entries.first().sets.take(1))
        assertEquals(ticked.copy(entries = listOf(done), finished = true), finished)
    }

    @Test
    fun `a note alone cannot be finished`() {
        val noted = workout.changeNote("출장지 헬스장").changeNoteOfSet("1", "벨트 없이")

        assertEquals(noted, noted.finish())
        assertFalse(noted.finish().finished)
    }
}
