package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ExerciseUseTest {
    private val monday = LocalDate.of(2027, 1, 4)

    @Test
    fun `counts each Workout once, and every Set of the Exercise there`() {
        val workouts = listOf(
            workout(0, entry("back squat", 3), entry("hip thrust", 4), entry("back squat", 1)),
            workout(1, entry("back squat", 2), entry("hip thrust", 1)),
            workout(2, entry("hip thrust", 4))
        )

        assertEquals(ExerciseUse(workouts = 2, sets = 6), use(workouts))
    }

    @Test
    fun `a Set counts also without a tick, because it goes, too`() {
        val open = entry("back squat", 2, performed = false)

        val use = use(listOf(workout(0, open).copy(finished = false)))

        assertEquals(ExerciseUse(workouts = 1, sets = 2), use)
    }

    @Test
    fun `counts the Workouts that are deleted completely`() {
        fun only(day: Long) = workout(day, entry("back squat", 1), entry("back squat", 1))
        val workouts = listOf(
            only(0),
            only(1).copy(note = "출장지 헬스장"),
            only(2).copy(finished = false),
            // It has nothing to do with the Exercise
            workout(3)
        )

        assertEquals(ExerciseUse(workouts = 3, sets = 6, lostWorkouts = 1), use(workouts))
    }

    @Test
    fun `counts each Routine once`() {
        val squat = RoutineEntry("a", "back squat", 4, "5")
        val thrust = RoutineEntry("b", "hip thrust", 3, "8–12")
        val routines = listOf(
            Routine("1", "스쿼트 데이", listOf(squat, thrust, squat.copy(id = "c"))),
            Routine("2", "맨몸 데이", listOf(squat.copy(id = "d"))),
            Routine("3", "데드리프트 데이", listOf(thrust.copy(id = "e")))
        )

        assertEquals(ExerciseUse(routines = 2), use(routines = routines))
    }

    @Test
    fun `of a Workout that could not be saved, everything counts that either version has`() {
        val saved = workout(0, entry("back squat", 2))
        val onScreen = saved.addSet(saved.entries.single().id).copy(finished = false)
        assertEquals(ExerciseUse(workouts = 1, sets = 3), use(listOf(saved, onScreen)))
        assertEquals(
            ExerciseUse(workouts = 1, sets = 3, lostWorkouts = 1),
            use(listOf(onScreen, saved))
        )

        // The user has already removed it there, but it is still saved
        val removed = saved.copy(entries = listOf(entry("hip thrust", 1)))
        assertEquals(ExerciseUse(workouts = 1, sets = 2), use(listOf(saved, removed)))
    }

    @Test
    fun `the same is true for a Routine`() {
        val saved = Routine("1", "스쿼트 데이", listOf(RoutineEntry("a", "back squat")))
        val renamed = saved.copy(name = "맨몸 데이")
        val removed = saved.copy(entries = emptyList())

        listOf(renamed, removed).forEach {
            assertEquals(ExerciseUse(routines = 1), use(routines = listOf(saved, it)))
        }
    }

    @Test
    fun `an Exercise that nothing uses takes nothing with it`() {
        val workouts = listOf(workout(0, entry("hip thrust", 4)), workout(1))

        assertEquals(ExerciseUse(), use(workouts, listOf(Routine("1", "스쿼트 데이"))))
    }

    private fun use(workouts: List<Workout> = emptyList(), routines: List<Routine> = emptyList()) =
        useOfExercise("back squat", workouts, routines)

    private fun workout(day: Long, vararg entries: WorkoutEntry) =
        Workout(monday.plusDays(day), entries.toList(), finished = true)

    private fun entry(exerciseId: String, sets: Int, performed: Boolean = true) = WorkoutEntry(
        id = newId(),
        exerciseId = exerciseId,
        sets = List(sets) { WorkoutSet(newId(), listOf(PartValues(reps = 5)), performed) }
    )
}
