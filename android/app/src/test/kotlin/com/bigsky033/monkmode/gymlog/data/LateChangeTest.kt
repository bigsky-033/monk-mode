package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.duplicate
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.domain.rename
import com.bigsky033.monkmode.gymlog.domain.tick
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

/** A change that was made before an Exercise was deleted, and is saved only after that. */
class LateChangeTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, clock)
    private val routines = RoutineStore(database, writes)
    private val data = GymLogData(database, writes, clock)

    private val stretching = newExercise("스트레칭", ExerciseType.Done, WeightUnit.Kg)
    private val squat = newExercise("백 스쿼트", ExerciseType.Done, WeightUnit.Kg)
    private val monday = LocalDate.of(2027, 1, 4)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `is saved to a Workout without the Exercise`() = afterDeletion {
        val workout = Workout(monday, note = "출장지 헬스장").add(squat)

        workouts.edit(monday) { workout.add(stretching) }.getOrThrow()

        assertEquals(workout, saved())
    }

    @Test
    fun `leaves no finished Workout with nothing in it, but keeps one with a note`() =
        afterDeletion {
            val finished = Workout(monday).add(stretching).copy(finished = true)
            workouts.edit(monday) { finished }.getOrThrow()
            assertNull(saved())

            val noted = finished.copy(note = "출장지 헬스장")
            workouts.edit(monday) { noted }.getOrThrow()
            assertEquals(noted.copy(entries = emptyList()), saved())
        }

    @Test
    fun `is saved to a Routine without the Exercise, also to a new one`() = afterDeletion {
        val routine = newRoutine("스쿼트 데이").add(squat)
        routines.add(routine).getOrThrow()

        routines.edit(routine.id) { it.add(stretching).add(squat) }.getOrThrow()
        val both = routines.observeAll().first().single()
        assertEquals(listOf(squat.id, squat.id), both.entries.map { it.exerciseId })
        assertEquals(routine.entries, both.entries.take(1))

        val copy = both.add(stretching).duplicate("스쿼트 데이")
        routines.add(copy).getOrThrow()
        assertEquals(copy.entries.take(2), routines.observe(copy.id).first()?.entries)
    }

    @Test
    fun `is not unsaved any more when the Routine is saved without the Exercise`() = afterDeletion {
        val routine = newRoutine("스쿼트 데이").add(squat)
        routines.add(routine).getOrThrow()
        val late = routine.add(stretching).add(squat)

        routines.setUnsaved(late)
        routines.edit(routine.id) { late }.getOrThrow()

        assertNull(routines.findUnsaved(routine.id))
        // Otherwise, this would be taken back
        routines.edit(routine.id) { it.rename("맨몸 데이") }.getOrThrow()
        routines.saveUnsaved()
        assertEquals("맨몸 데이", routines.observe(routine.id).first()?.name)
    }

    @Test
    fun `stays unsaved until it is its turn, also when an equal one from before is saved`() =
        afterDeletion {
            val routine = newRoutine("스쿼트 데이").add(squat)
            routines.add(routine).getOrThrow()
            val late = routine.add(stretching).add(squat)
            val mayWrite = CompletableDeferred<Unit>()
            coroutineScope {
                launch(start = CoroutineStart.UNDISPATCHED) { writes.run { mayWrite.await() } }
                // The user changes it, takes that back, and then changes it to the same again
                listOf(late, routine).forEach {
                    routines.setUnsaved(it)
                    launch(start = CoroutineStart.UNDISPATCHED) { routines.edit(it.id) { _ -> it } }
                }
                routines.setUnsaved(late.copy())
                mayWrite.complete(Unit)
            }
            assertEquals(routine, routines.observe(routine.id).first())
            val left = assertNotNull(routines.findUnsaved(routine.id))
            assertEquals(listOf(squat.id, squat.id), left.entries.map { it.exerciseId })

            routines.saveUnsaved()

            assertEquals(left, routines.observe(routine.id).first())
            assertNull(routines.findUnsaved(routine.id))
        }

    @Test
    fun `is in a Backup without the Exercise while it is not saved`() = afterDeletion {
        val workout = Workout(monday).add(squat)
        val routine = newRoutine("스쿼트 데이")
        routines.add(routine).getOrThrow()

        workouts.setUnsaved(workout.add(stretching))
        routines.setUnsaved(routine.add(stretching))

        val backup = data.readAll()
        assertEquals(listOf(workout), backup.workouts.map { it.workout })
        assertEquals(listOf(routine), backup.routines)
    }

    /** The Undo comes later than the deletion, and brings back all others. */
    @Test
    fun `brings back a Forgotten Workout without the Exercise`() = runTest {
        saveBoth()
        val tuesday = monday.plusDays(1)
        val both = Workout(monday).add(stretching).add(squat).tick(squat)
        val withoutTicks = Workout(tuesday).add(stretching).add(squat)
        listOf(both, withoutTicks).forEach { forgotten ->
            workouts.edit(forgotten.date) { forgotten }.getOrThrow()
        }
        clock.time = clock.time.plusDays(3)
        val forgotten = workouts.finishForgotten(onScreen = null).getOrThrow()
        assertEquals(listOf(both, withoutTicks), forgotten)
        delete(stretching)

        workouts.bringBack(forgotten).getOrThrow()

        assertEquals(both.copy(entries = both.entries.drop(1)), saved())
        val expected = withoutTicks.copy(entries = withoutTicks.entries.drop(1))
        assertEquals(expected, workouts.observe(tuesday).first())
    }

    @Test
    fun `brings back what was not ticked, also when the ticked Exercise was deleted`() = runTest {
        saveBoth()
        val both = Workout(monday).add(stretching).add(squat).tick(stretching)
        workouts.edit(monday) { both }.getOrThrow()
        clock.time = clock.time.plusDays(3)
        val forgotten = workouts.finishForgotten(onScreen = null).getOrThrow()
        val use = catalog.observeUse(stretching.id).first()
        assertEquals(Result.success(true), catalog.delete(stretching.id, confirmed = use))

        workouts.bringBack(forgotten).getOrThrow()

        assertEquals(both.copy(entries = both.entries.drop(1)), saved())
    }

    @Test
    fun `an import can bring the Exercise back`() = runTest {
        saveBoth()
        val workout = Workout(monday).add(stretching)
        workouts.edit(monday) { workout }.getOrThrow()
        val backup = data.readAll()
        workouts.edit(monday) { null }.getOrThrow()
        delete(stretching)

        data.replaceAll(backup) { _, _ -> }

        val newScreen = WorkoutStore(database, writes, clock)
        assertEquals(workout, newScreen.observe(monday).first())
        newScreen.edit(monday) { it?.add(stretching) }.getOrThrow()
        assertEquals(2, newScreen.observe(monday).first()?.entries?.size)
    }

    /** Runs [test] when the [stretching] is gone. */
    private fun afterDeletion(test: suspend () -> Unit) = runTest {
        saveBoth()
        delete(stretching)
        test()
        assertNull(writes.failure.value)
    }

    private suspend fun saveBoth() =
        listOf(stretching, squat).forEach { catalog.save(it).getOrThrow() }

    private suspend fun delete(exercise: Exercise) =
        assertEquals(Result.success(true), catalog.delete(exercise.id))

    private fun Workout.tick(exercise: Exercise) =
        tick(entries.single { it.exerciseId == exercise.id }.sets.single().id, exercise)

    private suspend fun saved() = workouts.observe(monday).first()
}
