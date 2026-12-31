package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.finishForgotten
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.domain.reopen
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ImportedDataTest {
    private val date = LocalDate.of(2030, 5, 14)
    private val squat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)

    private fun set(id: String, reps: Int?, performed: Boolean) =
        WorkoutSet(id, listOf(PartValues(6250, WeightUnit.Kg, reps)), performed)

    private fun workout(date: LocalDate, vararg sets: WorkoutSet) =
        Workout(date, listOf(WorkoutEntry("entry $date", squat.id, sets.toList())))

    /** One Set is done, and the next one has only its weight. */
    private val inProgress = workout(date, set("1", 4, performed = true), set("2", null, false))
    private val untouched = workout(date.minusDays(1), set("3", null, performed = false))
    private val finished = workout(date.minusDays(2), set("4", 4, true)).copy(finished = true)

    private val routine = newRoutine("스쿼트 데이").add(squat)

    private fun log(vararg workouts: Workout?, time: Long = 0) = Backup(
        listOf(squat),
        listOf(routine),
        workouts.filterNotNull().map { SavedWorkout(it, Instant.ofEpochSecond(time)) }
    )

    private val imported = ImportedData(log(inProgress, untouched, finished))

    private fun isSame(vararg workouts: Workout?) = imported.isSameAs(log(*workouts, time = 100))

    @Test
    fun `what the app does with a Forgotten Workout is no change`() {
        assertTrue(isSame(finished, untouched, inProgress))
        // On different days, and in any order
        assertTrue(isSame(finished, null, inProgress))
        assertTrue(isSame(finished, untouched, inProgress.finishForgotten()))
        assertTrue(isSame(finished, untouched.finishForgotten(), inProgress.finishForgotten()))
    }

    @Test
    fun `everything that the user enters in a Workout in progress is a change`() {
        val entry = inProgress.entries.single()
        fun with(vararg sets: WorkoutSet) =
            inProgress.copy(entries = listOf(entry.copy(sets = sets.toList())))
        val (done, open) = entry.sets

        // None of these has a tick, so finishing it would drop them
        assertFalse(isSame(finished, untouched, with(done, open, set("5", null, false))))
        assertFalse(isSame(finished, untouched, with(done, set("2", 4, false))))
        assertFalse(isSame(finished, untouched, with(done, open.copy(label = "벨트 없이"))))
        assertFalse(isSame(finished, untouched, with(done)))
        assertFalse(isSame(finished, untouched, inProgress.copy(note = "출장지 헬스장")))
    }

    @Test
    fun `everything else that the user does is a change`() {
        // Without what is done, or without anything
        assertFalse(isSame(finished, untouched, null))
        assertFalse(isSame(null, untouched, inProgress))
        assertFalse(isSame(finished, untouched, inProgress.finishForgotten()?.reopen()))
        assertFalse(isSame(finished.reopen(), untouched, inProgress))
        assertFalse(isSame(finished, untouched, inProgress, workout(date.plusDays(1))))
        val renamed = log(finished, untouched, inProgress)
            .copy(exercises = listOf(squat.copy(aliases = listOf("백 스쿼트"))))
        assertFalse(imported.isSameAs(renamed))
        listOf(
            emptyList(),
            listOf(routine.add(squat)),
            listOf(routine, routine.copy(id = "2"))
        ).forEach {
            val withOthers = log(finished, untouched, inProgress).copy(routines = it)
            assertFalse(imported.isSameAs(withOthers))
        }
    }
}
