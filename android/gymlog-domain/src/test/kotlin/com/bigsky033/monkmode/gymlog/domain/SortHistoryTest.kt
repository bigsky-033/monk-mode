package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.SortOrder.Ascending
import com.bigsky033.monkmode.gymlog.domain.SortOrder.Descending
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class SortHistoryTest {
    private val pullover = newExercise("Pullover machine", ExerciseType.WeightAndReps, Lb)
    private val weight = pullover.columns.first()
    private val reps = pullover.columns.last()

    @Test
    fun `the newest date comes first, and its Sets are in the order performed`() {
        val rows = listOf(
            row("first", day = 4),
            row("second", day = 4),
            row("newest", day = 18),
            row("oldest", day = 1)
        )

        assertEquals(
            listOf("newest", "first", "second", "oldest"),
            sortHistory(rows, column = null, Descending).names
        )
        assertEquals(
            listOf("oldest", "first", "second", "newest"),
            sortHistory(rows, column = null, Ascending).names
        )
    }

    @Test
    fun `100 lb is between 45 kg and 46 kg`() {
        val rows = listOf(
            row("45 kg", PartValues(4_500, Kg)),
            row("100 lb", PartValues(10_000, Lb)),
            row("46 kg", PartValues(4_600, Kg)),
            row("99 lb", PartValues(9_900, Lb))
        )

        assertEquals(
            listOf("46 kg", "100 lb", "45 kg", "99 lb"),
            sortHistory(rows, weight, Descending).names
        )
        assertEquals(
            listOf("99 lb", "45 kg", "100 lb", "46 kg"),
            sortHistory(rows, weight, Ascending).names
        )
    }

    @Test
    fun `with equal values, the newest date is first in both directions`() {
        val rows = listOf(
            row("old", PartValues(7_500, Lb), day = 4),
            row("new, first", PartValues(7_500, Lb), day = 18),
            row("new, second", PartValues(7_500, Lb), day = 18),
            row("light", PartValues(3_400, Kg), day = 11)
        )
        val equal = listOf("new, first", "new, second", "old")

        assertEquals(equal + "light", sortHistory(rows, weight, Descending).names)
        assertEquals(listOf("light") + equal, sortHistory(rows, weight, Ascending).names)
    }

    @Test
    fun `empty values are last in both directions, and 0 is not empty`() {
        val rows = listOf(
            row("empty, old", PartValues(unit = Lb, reps = 15), day = 4),
            row("empty, new", PartValues(unit = Kg, reps = 12), day = 18),
            row("0 kg", PartValues(0, Kg, reps = 13), day = 11),
            row("70 lb", PartValues(7_000, Lb, reps = 14), day = 11)
        )
        val empty = listOf("empty, new", "empty, old")

        assertEquals(
            listOf("70 lb", "0 kg") + empty,
            sortHistory(rows, weight, Descending).names
        )
        assertEquals(
            listOf("0 kg", "70 lb") + empty,
            sortHistory(rows, weight, Ascending).names
        )
    }

    @Test
    fun `the unit changes nothing for the reps`() {
        val rows = listOf(
            row("13 in lb", PartValues(7_500, Lb, reps = 13)),
            row("12 in kg", PartValues(3_400, Kg, reps = 12)),
            row("15 in lb", PartValues(7_500, Lb, reps = 15))
        )

        assertEquals(
            listOf("15 in lb", "13 in lb", "12 in kg"),
            sortHistory(rows, reps, Descending).names
        )
    }

    @Test
    fun `sorts by the value of one Part, not by the same one of another`() {
        val curls = newSuperset(
            "Preacher curl + Hammer curl",
            listOf("Preacher", "Hammer").map { partOf(ExerciseType.WeightAndReps, Kg, it) },
            sharedWeight = true
        )
        val rows = listOf(
            row("9, 11, 12", PartValues(900, Kg, reps = 11), PartValues(900, Kg, reps = 12)),
            row("8, 12, 10", PartValues(800, Kg, reps = 12), PartValues(800, Kg, reps = 10)),
            row("7, 10, 11", PartValues(700, Kg, reps = 10), PartValues(700, Kg, reps = 11))
        )

        val orders = curls.columns.map { sortHistory(rows, it, Descending).names }

        assertEquals(
            listOf(
                listOf("9, 11, 12", "8, 12, 10", "7, 10, 11"),
                listOf("8, 12, 10", "9, 11, 12", "7, 10, 11"),
                listOf("9, 11, 12", "7, 10, 11", "8, 12, 10")
            ),
            orders
        )
    }

    @Test
    fun `sorts by each value of a cardio Exercise`() {
        val elliptical = newExercise("Elliptical", ExerciseType.Cardio, Kg)
        val rows = listOf(
            row("6, 12, 1", PartValues(speed = 600, seconds = 720, incline = 100)),
            row("9, 3, 4", PartValues(speed = 900, seconds = 180, incline = 400)),
            row("6.5, 4, 0", PartValues(speed = 650, seconds = 240, incline = 0))
        )

        val orders = elliptical.columns.map { sortHistory(rows, it, Descending).names }

        assertEquals(
            listOf(
                listOf("9, 3, 4", "6.5, 4, 0", "6, 12, 1"),
                listOf("6, 12, 1", "6.5, 4, 0", "9, 3, 4"),
                listOf("9, 3, 4", "6, 12, 1", "6.5, 4, 0")
            ),
            orders
        )
    }

    @Test
    fun `sorts by the weight or by the time of an Exercise that has both`() {
        val (weight, seconds) = newExercise("Plank", ExerciseType.WeightAndTime, Kg).columns
        val rows = listOf(
            row("45 kg, 50", PartValues(4_500, Kg, seconds = 50)),
            row("100 lb, 45", PartValues(10_000, Lb, seconds = 45)),
            row("60", PartValues(unit = Kg, seconds = 60))
        )

        assertEquals(
            listOf("100 lb, 45", "45 kg, 50", "60"),
            sortHistory(rows, weight, Descending).names
        )
        assertEquals(
            listOf("45 kg, 50", "100 lb, 45", "60"),
            sortHistory(rows, weight, Ascending).names
        )
        assertEquals(
            listOf("60", "45 kg, 50", "100 lb, 45"),
            sortHistory(rows, seconds, Descending).names
        )
    }

    private val List<HistoryRow>.names get() = map { it.set.id }

    /** The Set has the [name] as its ID. */
    private fun row(name: String, vararg values: PartValues, day: Int = 4) = HistoryRow(
        date = LocalDate.of(2027, 1, day),
        entryId = "Entry of day $day",
        noteOfEntry = "",
        set = WorkoutSet(name, values.toList(), performed = true)
    )
}
