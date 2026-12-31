package com.bigsky033.monkmode.gymlog.domain

import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AddRoutineTest {
    private val stretching = newExercise("스트레칭", ExerciseType.Done, Kg)
    private val legExtension = newExercise("레그 익스텐션", ExerciseType.WeightAndReps, Lb)
    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, Kg)
    private val exercises = listOf(airSquat, legExtension, stretching)

    private val routine = Routine(
        id = "routine",
        name = "스쿼트 데이",
        entries = listOf(
            RoutineEntry("a", stretching.id, targetSets = 1),
            RoutineEntry("b", legExtension.id, targetReps = "15–20"),
            RoutineEntry("c", airSquat.id, 4, "20–25", "천천히 내려가기"),
            RoutineEntry("d", stretching.id)
        )
    )
    private val empty = Workout(LocalDate.of(2027, 1, 4))

    @Test
    fun `its entries are there in order, with a copy of the Target and the note`() {
        val entries = empty.add(routine, exercises).entries

        assertEquals(routine.entries.map { it.exerciseId }, entries.map { it.exerciseId })
        assertEquals(List(4) { routine.id }, entries.map { it.routineId })
        assertEquals(listOf(1, null, 4, null), entries.map { it.targetSets })
        assertEquals(listOf("", "15–20", "20–25", ""), entries.map { it.targetReps })
        assertEquals(listOf("", "", "천천히 내려가기", ""), entries.map { it.routineNote })
        // That one is about the day, and the user writes it
        assertEquals(List(4) { "" }, entries.map { it.note })
    }

    @Test
    fun `apart from that, each entry is like one that was added alone`() {
        val fromRoutine = empty.add(routine, exercises).entries[1]
        val alone = empty.add(legExtension).entries.single()

        assertEquals(alone.sets.map { it.values }, fromRoutine.sets.map { it.values })
        assertEquals(listOf(PartValues(unit = Lb)), fromRoutine.sets.single().values)
        assertEquals(false, fromRoutine.sets.single().performed)
    }

    @Test
    fun `without a last time, each entry has as many empty Sets as its Target says`() {
        val entries = empty.add(routine, exercises).entries

        assertEquals(listOf(1, 1, 4, 1), entries.map { it.sets.size })
    }

    @Test
    fun `each entry starts with what was done last time in the same Routine`() {
        fun entry(exercise: Exercise, values: PartValues, routineId: String?) = WorkoutEntry(
            "earlier",
            exercise.id,
            listOf(WorkoutSet("1", listOf(values), performed = true, label = "와이드")),
            routineId = routineId
        )
        val fromRoutine = PartValues(6_500, Lb, reps = 20)
        val earlier = listOf(
            entry(legExtension, fromRoutine.copy(reps = 18), routineId = null),
            entry(airSquat, PartValues(reps = 25), routineId = null),
            entry(legExtension, fromRoutine, routine.id)
        )

        val entries = empty.add(routine, exercises, earlier).entries

        val (_, extension, squat, _) = entries.map { it.sets.single() }
        assertEquals(listOf(fromRoutine) to "와이드", extension.values to extension.label)
        assertEquals(listOf(PartValues(reps = 25)), squat.values)
        assertEquals(emptyList(), entries.flatMap { it.sets }.filter { it.performed })
        assertEquals(listOf(1, null, 4, null), entries.map { it.targetSets })
    }

    @Test
    fun `the entries come below the ones that are there, which stay as they are`() {
        val before = empty.add(airSquat).changeNote("출장지 헬스장")

        val after = before.add(routine, exercises)

        assertEquals(before, after.copy(entries = after.entries.take(1)))
        assertEquals(5, after.entries.size)
    }

    @Test
    fun `nothing has the same ID, also when the Routine is there twice`() {
        val entries = empty.add(routine, exercises).add(routine, exercises).entries

        val ids = entries.map { it.id } + entries.flatMap { it.sets }.map { it.id }
        assertEquals(22, (ids - routine.entries.map { it.id }.toSet()).toSet().size)
    }

    @Test
    fun `a hidden Exercise is there, too`() {
        val hidden = exercises.map { it.copy(hidden = true) }

        assertEquals(4, empty.add(routine, hidden).entries.size)
    }

    @Test
    fun `an entry whose Exercise is gone is left out`() {
        val entries = empty.add(routine, exercises - stretching).entries

        assertEquals(listOf(legExtension.id, airSquat.id), entries.map { it.exerciseId })
    }

    @Test
    fun `a finished Workout is in progress again`() {
        assertEquals(false, empty.copy(finished = true).add(routine, exercises).finished)
    }

    /** Its notes were not written on that day, so nothing gets lost. */
    @Test
    fun `a forgotten Workout with nothing but the Routine goes away`() {
        assertNull(empty.add(routine, exercises).finishForgotten())
    }

    @Test
    fun `without entries it changes nothing, also not that a Workout is finished`() {
        listOf(empty, empty.copy(finished = true)).forEach {
            assertEquals(it, it.add(newRoutine("맨몸 데이"), exercises))
        }
    }
}
