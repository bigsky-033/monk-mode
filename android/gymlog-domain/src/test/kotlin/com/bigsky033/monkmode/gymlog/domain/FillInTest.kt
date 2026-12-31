package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import kotlin.test.Test
import kotlin.test.assertEquals

class FillInTest {
    private val pullover = newExercise("풀오버 머신", ExerciseType.WeightAndReps, Lb)
    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, Kg)

    /** Each Part has another Default Unit. */
    private val curls = newSuperset(
        "프리처 컬 + 해머 컬",
        listOf(
            partOf(ExerciseType.WeightAndReps, Kg, "프리처"),
            partOf(ExerciseType.WeightAndReps, Lb, "해머")
        )
    )

    private val usual = PartValues(7_500, Lb, reps = 15)
    private val elsewhere = PartValues(3_200, Kg, reps = 15)

    @Test
    fun `case 1 is the latest entry from the same Routine, also when there is a later one`() {
        val earlier = listOf(
            entry(usual.copy(reps = 12), routineId = "B"),
            entry(usual.copy(reps = 13), routineId = null),
            entry(usual.copy(reps = 14), routineId = "D"),
            entry(usual, routineId = "D")
        )

        assertEquals(listOf(usual.copy(reps = 14)), fillIn(earlier, routineId = "D"))
    }

    @Test
    fun `case 1 only counts in the Default Unit`() {
        val earlier = listOf(
            entry(elsewhere, routineId = "D"),
            entry(usual.copy(reps = 14), routineId = "B"),
            entry(usual, routineId = "D")
        )

        assertEquals(listOf(usual), fillIn(earlier, routineId = "D"))
    }

    @Test
    fun `case 2 is the latest entry in the Default Unit, from anywhere`() {
        val earlier = listOf(
            entry(elsewhere, routineId = "D"),
            entry(usual, routineId = "B"),
            entry(usual.copy(reps = 14))
        )

        assertEquals(listOf(usual), fillIn(earlier, routineId = "D"))
        assertEquals(listOf(usual), fillIn(earlier, routineId = null))
    }

    /** Having no Routine is nothing that two entries have in common. */
    @Test
    fun `an Exercise that is added alone gets the latest entry, also from a Routine`() {
        val earlier = listOf(
            entry(usual, routineId = "D"),
            entry(usual.copy(reps = 14), routineId = null)
        )

        assertEquals(listOf(usual), fillIn(earlier, routineId = null))
    }

    @Test
    fun `case 3 is the latest entry in any unit, and keeps its unit`() {
        val earlier = listOf(
            entry(elsewhere, routineId = "B"),
            entry(elsewhere.copy(reps = 14), routineId = "D")
        )

        assertEquals(listOf(elsewhere), fillIn(earlier, routineId = "D"))
    }

    @Test
    fun `one weight in another unit is enough for case 3`() {
        val mixed = entry(usual, elsewhere)

        assertEquals(listOf(usual), fillIn(listOf(mixed, entry(usual))))
        assertEquals(listOf(usual, elsewhere), fillIn(listOf(mixed)))
    }

    @Test
    fun `case 4 has as many empty rows as the Target says, or else one`() {
        val empty = PartValues(unit = Lb)
        val ofAnother = entry(PartValues(reps = 25), exercise = airSquat)

        assertEquals(List(4) { empty }, fillIn(listOf(ofAnother), targetSets = 4))
        assertEquals(listOf(empty), fillIn(emptyList()))
    }

    @Test
    fun `last time has as many rows as it had, whatever the Target says`() {
        val earlier = listOf(entry(usual, usual.copy(reps = 14)))

        assertEquals(2, fillIn(earlier, targetSets = 4).size)
    }

    @Test
    fun `an Exercise without a weight always gets its latest entry`() {
        val earlier = listOf(
            entry(PartValues(reps = 22), exercise = airSquat),
            entry(PartValues(reps = 25), exercise = airSquat)
        )

        assertEquals(listOf(PartValues(reps = 22)), fillIn(earlier, airSquat))
    }

    @Test
    fun `an empty weight fits every unit, and gets the Default Unit`() {
        val withoutWeight = entry(PartValues(unit = Kg, reps = 14), usual)

        val filledIn = fillIn(listOf(withoutWeight, entry(usual)))

        assertEquals(listOf(PartValues(unit = Lb, reps = 14), usual), filledIn)
    }

    @Test
    fun `in a Superset, each Part has a Default Unit of its own`() {
        val inDefaultUnits = listOf(PartValues(900, Kg, 12), PartValues(900, Lb, 12))
        val inOneUnit = listOf(PartValues(900, Kg, 11), PartValues(900, Kg, 11))
        val earlier = listOf(inOneUnit, inDefaultUnits).map {
            WorkoutEntry("", curls.id, listOf(WorkoutSet("", it, performed = true)))
        }

        fun rows(earlier: List<WorkoutEntry>) =
            fillIn(curls, routineId = null, targetSets = null, earlier).map { it.values }

        assertEquals(listOf(inDefaultUnits), rows(earlier))
        assertEquals(listOf(inOneUnit), rows(earlier.take(1)))
        assertEquals(
            listOf(listOf(PartValues(unit = Kg), PartValues(unit = Lb))),
            rows(emptyList())
        )
    }

    @Test
    fun `labels and warm-up marks are copied, ticks and notes are not`() {
        val warmUp = WorkoutSet("1", listOf(usual), performed = true, warmUp = true)
        val labelled =
            WorkoutSet("2", listOf(usual), performed = true, label = "와이드", note = "벨트 없이")
        val last = WorkoutEntry("a", pullover.id, listOf(warmUp, labelled), note = "출장지 헬스장")

        val sets = fillIn(pullover, routineId = null, targetSets = null, listOf(last))

        assertEquals(
            listOf(
                warmUp.copy(id = sets[0].id, performed = false),
                labelled.copy(id = sets[1].id, performed = false, note = "")
            ),
            sets
        )
        assertEquals(4, setOf("1", "2", sets[0].id, sets[1].id).size)
    }

    /** Only a Workout that is still in progress has one. */
    @Test
    fun `a weight that was converted last time is copied as it was ticked`() {
        val converted = elsewhere.copy(originalWeight = 7_000)

        assertEquals(listOf(elsewhere), fillIn(listOf(entry(converted))))
        val inDefaultUnit = usual.copy(originalWeight = 3_400)
        assertEquals(listOf(usual), fillIn(listOf(entry(inDefaultUnit))))
    }

    private fun fillIn(
        earlier: List<WorkoutEntry>,
        exercise: Exercise = pullover,
        routineId: String? = null,
        targetSets: Int? = null
    ) = fillIn(exercise, routineId, targetSets, earlier).map { it.values.single() }

    private fun entry(
        vararg values: PartValues,
        exercise: Exercise = pullover,
        routineId: String? = null
    ) = WorkoutEntry(
        id = "",
        exerciseId = exercise.id,
        sets = values.map { WorkoutSet("", listOf(it), performed = true) },
        routineId = routineId
    )
}
