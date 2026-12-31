package com.bigsky033.monkmode.gymlog.ui.history

import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.HistoryRow
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class HistoryTextsTest {
    private val squat = newExercise("Back squat", ExerciseType.WeightAndReps, Kg)

    @Test
    fun `a weight has its own unit, and an empty value nothing`() {
        // The Original Weight is no record of what was done
        val inKg = PartValues(3_400, Kg, reps = 12, originalWeight = 7_500)

        assertEquals(listOf("34 kg", "12"), texts(squat, inKg))
        assertEquals(listOf("62.5 lb", "5"), texts(squat, PartValues(6_250, Lb, reps = 5)))
        assertEquals(listOf("0 kg", ""), texts(squat, PartValues(0, Kg)))
        assertEquals(listOf("", "5"), texts(squat, PartValues(unit = Kg, reps = 5)))
    }

    @Test
    fun `a time that can be mistaken also says what it means`() {
        val wallSit = newExercise("Wall sit", ExerciseType.Time, Kg)
        val elliptical = newExercise("Elliptical", ExerciseType.Cardio, Kg)

        assertEquals(listOf("45"), texts(wallSit, PartValues(seconds = 45)))
        assertEquals(listOf("60 (1:00)"), texts(wallSit, PartValues(seconds = 60)))
        assertEquals(
            listOf("6.5", "4", "1"),
            texts(elliptical, PartValues(speed = 650, seconds = 240, incline = 100))
        )
        assertEquals(
            listOf("9", "12.3 (12:18)", ""),
            texts(elliptical, PartValues(speed = 900, seconds = 738))
        )
    }

    @Test
    fun `a weight and a time are next to each other, and each one can be alone`() {
        val plank = newExercise("Plank", ExerciseType.WeightAndTime, Kg)

        assertEquals(
            listOf("7.5 kg", "130 (2:10)"),
            texts(plank, PartValues(750, Kg, seconds = 130))
        )
        assertEquals(listOf("", "45"), texts(plank, PartValues(unit = Kg, seconds = 45)))
    }

    @Test
    fun `a Superset has a text for each value of each Part`() {
        val superset = newSuperset(
            "Leg extension + Back squat",
            listOf(
                partOf(ExerciseType.WeightAndReps, Lb, "Leg extension"),
                partOf(ExerciseType.WeightAndReps, Kg, "Back squat")
            )
        )

        val values = arrayOf(PartValues(6_500, Lb, 20), PartValues(6_250, Kg, 5))
        assertEquals(listOf("65 lb", "20", "62.5 kg", "5"), texts(superset, *values))
    }

    @Test
    fun `label and note say what there is, and the note of the entry only when asked`() {
        val plain = row()
        val all = row(warmUp = true, label = "와이드", note = "벨트 없이", noteOfEntry = "출장지")

        assertEquals("", plain.labelAndNote(withNoteOfEntry = true))
        assertEquals("W · 와이드 · 벨트 없이 · 출장지", all.labelAndNote(withNoteOfEntry = true))
        assertEquals("W · 와이드 · 벨트 없이", all.labelAndNote(withNoteOfEntry = false))
        assertEquals("출장지", row(noteOfEntry = "출장지").labelAndNote(withNoteOfEntry = true))
    }

    @Test
    fun `only the few different forms of the texts have to be measured`() {
        val weights = listOf(6_250 to Kg, 4_250 to Kg, 7_500 to Lb, 7_000 to Lb, null to Kg)
        val rows = weights.map { (weight, unit) -> row(PartValues(weight, unit, reps = 5)) } +
            row(PartValues(9_500, Kg, reps = 12), label = "와이드", noteOfEntry = "출장지")

        val widest = widestTexts(rows, squat.columns)

        assertEquals(
            listOf(setOf("00.0 kg", "00 lb", "", "00 kg"), setOf("0", "00")),
            squat.columns.map(widest.values::getValue)
        )
        assertEquals("와이드 · 출장지", widest.labelAndNote)
    }

    private fun texts(exercise: Exercise, vararg values: PartValues) =
        exercise.columns.map { WorkoutSet("a", values.toList()).textIn(it) }

    private fun row(
        values: PartValues = PartValues(),
        warmUp: Boolean = false,
        label: String = "",
        note: String = "",
        noteOfEntry: String = ""
    ) = HistoryRow(
        date = LocalDate.of(2027, 1, 4),
        entryId = "a",
        noteOfEntry = noteOfEntry,
        set = WorkoutSet("a", listOf(values), performed = true, warmUp, label, note)
    )
}
