package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfEntry
import com.bigsky033.monkmode.gymlog.domain.changeTargetReps
import com.bigsky033.monkmode.gymlog.domain.changeTargetSets
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finishForgotten
import com.bigsky033.monkmode.gymlog.domain.moveDown
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.removeEntry
import com.bigsky033.monkmode.gymlog.domain.rename
import com.bigsky033.monkmode.gymlog.domain.tick
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/** What is stored of a Workout that was started from a Routine. */
class WorkoutOfRoutineTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock()
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)
    private val workouts = WorkoutStore(database, writes, clock)

    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
    private val wallSit = newExercise("월 싯", ExerciseType.Time, WeightUnit.Kg)
    private val exercises = listOf(airSquat, wallSit)

    private val routine = Routine(
        id = "C",
        name = "맨몸 데이",
        entries = listOf(
            RoutineEntry("a", airSquat.id, 4, "20–25", "천천히 내려가기"),
            RoutineEntry("b", wallSit.id, targetReps = "45–60"),
            RoutineEntry("c", airSquat.id, targetSets = 3)
        )
    )
    private val other = routine.copy(id = "A", name = "스쿼트 데이", entries = emptyList())

    private val monday = LocalDate.of(2027, 1, 4)
    private val workout = Workout(monday).add(routine, exercises).add(wallSit)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `an entry keeps its Routine, its Target and both notes apart`() = runTest {
        val id = workout.entries.first().id
        train(workout.changeNoteOfEntry(id, "출장지 헬스장"))

        assertEquals(workout.changeNoteOfEntry(id, "출장지 헬스장"), saved())
    }

    @Test
    fun `no change to the Routine changes the Workout`() = runTest {
        train()
        val before = tablesWithoutRoutines()

        listOf<(Routine) -> Routine>(
            { it.rename("벤치 데이") },
            { it.changeTargetSets("a", 5) },
            { it.changeTargetReps("a", "8–12") },
            { it.changeNoteOfEntry("a", "") },
            { it.add(wallSit) },
            { it.moveDown("a") },
            { it.removeEntry("a") }
        ).forEach { change ->
            val old = routines.edit(routine.id, change).getOrThrow()
            assertNotEquals(old, routines.observe(routine.id).first())
        }
        routines.move(routine.id, places = 1).getOrThrow()

        assertEquals(before, tablesWithoutRoutines())
    }

    @Test
    fun `without its Routine, the Workout only loses the link`() = runTest {
        train()

        routines.delete(other.id).getOrThrow()
        assertEquals(workout, saved())
        routines.delete(routine.id).getOrThrow()

        assertEquals(workout.withoutLink(), saved())
    }

    @Test
    fun `a merge changes nothing but the Exercise`() = runTest {
        val duplicate = newExercise("맨몸 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
        train()
        catalog.save(duplicate).getOrThrow()

        val merged = catalog.merge(airSquat.id, into = duplicate.id).getOrThrow()

        assertEquals(MergeResult.Merged, merged)
        val entries = workout.entries.map {
            if (it.exerciseId == airSquat.id) it.copy(exerciseId = duplicate.id) else it
        }
        assertEquals(workout.copy(entries = entries), saved())
    }

    @Test
    fun `without one of its Exercises, the other entries stay as they are`() = runTest {
        train()
        val use = catalog.observeUse(airSquat.id).first()
        assertEquals(ExerciseUse(workouts = 1, sets = 2, routines = 1), use)

        assertEquals(true, catalog.delete(airSquat.id, confirmed = use).getOrThrow())

        val others = workout.entries.filter { it.exerciseId == wallSit.id }
        assertEquals(2, others.size)
        assertEquals(workout.copy(entries = others), saved())
    }

    /** The screen can still have the link, such as when the change before could not be saved. */
    @Test
    fun `a Workout is saved without the link when its Routine is gone by then`() = runTest {
        train()
        routines.delete(routine.id).getOrThrow()

        val changed = workout.changeNote("출장지 헬스장")
        workouts.edit(monday) { changed }.getOrThrow()

        assertEquals(changed.withoutLink(), saved())
    }

    @Test
    fun `a Backup has it without the link, too, while it is not saved`() = runTest {
        train()
        routines.delete(routine.id).getOrThrow()

        val changed = workout.changeNote("출장지 헬스장")
        workouts.setUnsaved(changed, screen = this)

        val backup = GymLogData(database, writes, clock).readAll()
        assertEquals(changed.withoutLink(), backup.workouts.single().workout)
    }

    @Test
    fun `Undo brings a Forgotten Workout back, also without its Routine`() = runTest {
        val set = workout.entries.first().sets.single().id
        val ticked = workout.changeValue(set, airSquat.columns.single(), 25).tick(set, airSquat)
        train()

        // One is finished, and the other one deleted
        listOf(ticked, workout).forEach { before ->
            routines.delete(routine.id).getOrThrow()
            routines.add(routine).getOrThrow()
            workouts.edit(monday) { before }.getOrThrow()
            clock.time = clock.time.plusDays(3)
            val forgotten = workouts.finishForgotten(onScreen = null).getOrThrow()
            assertEquals(listOf(before), forgotten)

            routines.delete(routine.id).getOrThrow()
            val broughtBack = workouts.bringBack(forgotten, Workout::finishForgotten).getOrThrow()

            assertEquals(forgotten, broughtBack)
            assertEquals(before.withoutLink(), saved())
        }
    }

    private fun Workout.withoutLink() = copy(entries = entries.map { it.copy(routineId = null) })

    private suspend fun train(workout: Workout = this.workout) {
        exercises.forEach { catalog.save(it).getOrThrow() }
        listOf(routine, other).forEach { routines.add(it).getOrThrow() }
        workouts.edit(monday) { workout }.getOrThrow()
    }

    private suspend fun tablesWithoutRoutines() =
        database.tables().filterKeys { !it.startsWith("routine") }

    private suspend fun saved() = workouts.observe(monday).first()
}
