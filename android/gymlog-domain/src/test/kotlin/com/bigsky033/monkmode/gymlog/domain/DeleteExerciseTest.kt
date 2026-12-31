package com.bigsky033.monkmode.gymlog.domain

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class DeleteExerciseTest {
    private val squat = entry("a", "back squat", note = "벨트 없이")
    private val thrust = entry("b", "hip thrust", note = "벤치 낮은 쪽")
    private val squatAgain = entry("c", "back squat")
    private val workout = Workout(
        date = LocalDate.of(2027, 1, 4),
        entries = listOf(squat, thrust, squatAgain),
        finished = true,
        note = "출장지 헬스장"
    )
    private val routine = Routine(
        id = "1",
        name = "스쿼트 데이",
        entries = listOf(
            RoutineEntry("d", "back squat", 4, "5"),
            RoutineEntry("e", "hip thrust", 3, "8–12", "벤치 낮은 쪽")
        )
    )

    @Test
    fun `every entry of the Exercise goes, and the rest of the Workout stays as it is`() {
        val expected = workout.copy(entries = listOf(thrust))

        assertEquals(expected, workout.withoutExercises(setOf("back squat")))
        val inProgress = workout.copy(finished = false)
        assertEquals(
            expected.copy(finished = false),
            inProgress.withoutExercises(setOf("back squat"))
        )
    }

    @Test
    fun `a finished Workout goes when it had nothing else, but not with a note`() {
        val all = setOf("back squat", "hip thrust")

        assertNull(workout.copy(note = "").withoutExercises(all))
        assertEquals(workout.copy(entries = emptyList()), workout.withoutExercises(all))
        // Notes about a Set or an entry are about the Exercise
        val only = workout.copy(entries = listOf(squat), note = "")
        assertNull(only.withoutExercises(setOf("back squat")))
    }

    @Test
    fun `a Workout in progress stays, also with nothing in it`() {
        val inProgress = workout.copy(entries = listOf(squat), finished = false, note = "")

        assertEquals(
            inProgress.copy(entries = emptyList()),
            inProgress.withoutExercises(setOf("back squat"))
        )
    }

    @Test
    fun `without the Exercise, nothing changes, also in an empty Workout`() {
        listOf(workout, workout.copy(entries = emptyList(), note = "")).forEach {
            assertSame(it, it.withoutExercises(setOf("bench press")))
            assertSame(it, it.withoutExercises(emptySet()))
        }
        assertSame(routine, routine.withoutExercises(setOf("bench press")))
    }

    @Test
    fun `a Routine loses only the entries of the Exercise, and can be empty then`() {
        val (_, thrust) = routine.entries
        val withoutSquat = routine.withoutExercises(setOf("back squat"))
        assertEquals(routine.copy(entries = listOf(thrust)), withoutSquat)

        val empty = withoutSquat.withoutExercises(setOf("hip thrust"))
        assertEquals(routine.copy(entries = emptyList()), empty)
    }

    private fun entry(id: String, exerciseId: String, note: String = "") = WorkoutEntry(
        id,
        exerciseId,
        listOf(WorkoutSet("Set of $id", listOf(PartValues(reps = 5)), performed = true)),
        note
    )
}
