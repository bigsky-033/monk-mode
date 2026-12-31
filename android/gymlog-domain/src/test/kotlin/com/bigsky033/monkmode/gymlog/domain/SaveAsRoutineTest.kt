package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class SaveAsRoutineTest {
    private val stretching = newExercise("스트레칭", ExerciseType.Done, WeightUnit.Kg)
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val curls = newSuperset(
        name = "프리처 컬 + 해머 컬",
        parts = listOf("프리처", "해머").map {
            Part(ExerciseType.WeightAndReps, WeightUnit.Kg, name = it)
        },
        sharedWeight = true
    )
    private val empty = Workout(LocalDate.of(2027, 1, 4))

    @Test
    fun `has the same Exercises in the same order, also one that is there twice`() {
        val routine = finished(entry(stretching), entry(curls), entry(squat), entry(stretching))
            .toRoutine("스쿼트 데이")

        val exercises = listOf(stretching, curls, squat, stretching)
        assertEquals(exercises.map { it.id }, routine.entries.map { it.exerciseId })
    }

    @Test
    fun `the Target counts the Sets, but no Warm-up Sets`() {
        val workout = finished(
            entry(squat, sets = 3, warmUps = 2),
            entry(curls, sets = 3),
            entry(stretching)
        )

        assertEquals(listOf(3, 3, 1), workout.targets())
    }

    @Test
    fun `with only Warm-up Sets, the Target does not say a number`() {
        assertEquals(listOf(null), finished(entry(squat, sets = 0, warmUps = 2)).targets())
    }

    @Test
    fun `with more Sets than a Target can say, it does not say a number either`() {
        val workout = finished(
            entry(stretching, sets = 99),
            entry(stretching, sets = 99, warmUps = 1),
            entry(stretching, sets = 100)
        )

        assertEquals(listOf(99, 99, null), workout.targets())
    }

    @Test
    fun `nothing but the Sets counts, also for an entry from a Routine`() {
        val fromRoutine = entry(squat, sets = 3).copy(
            note = "안장 4칸",
            routineId = "A",
            targetSets = 4,
            targetReps = "5",
            routineNote = "벨트 없이"
        )

        val routine = finished(fromRoutine).toRoutine("스쿼트 데이")

        val entry = routine.entries.single()
        assertEquals(RoutineEntry(entry.id, squat.id, targetSets = 3), entry)
        assertNotEquals("A", routine.id)
    }

    @Test
    fun `everything has a new ID each time, and the name has no spaces around it`() {
        val workout = finished(entry(squat), entry(squat))

        val routines = List(2) { workout.toRoutine(" 스쿼트 데이 ") }

        assertEquals(listOf("스쿼트 데이", "스쿼트 데이"), routines.map { it.name })
        val ids = workout.entries.map { it.id } + routines.map { it.id } +
            routines.flatMap { routine -> routine.entries.map { it.id } }
        assertEquals(8, ids.toSet().size)
    }

    private fun Workout.targets() = toRoutine("스쿼트 데이").entries.map { it.targetSets }

    private fun finished(vararg entries: WorkoutEntry) =
        empty.copy(entries = entries.toList(), finished = true)

    private fun entry(exercise: Exercise, sets: Int = 1, warmUps: Int = 0) =
        empty.add(exercise).entries.single().let { entry ->
            val set = entry.sets.single().copy(performed = true)
            entry.copy(sets = List(warmUps) { set.copy(warmUp = true) } + List(sets) { set })
        }
}
