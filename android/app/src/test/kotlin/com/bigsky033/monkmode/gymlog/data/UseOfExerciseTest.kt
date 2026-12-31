package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.addSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class UseOfExerciseTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val routines = RoutineStore(database, writes)

    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val thrust = newExercise("힙 쓰러스트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val monday = LocalDate.of(2027, 1, 4)
    private val tuesday = monday.plusDays(1)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `counts what is saved, and again after each change`() = runTest {
        saveBoth()
        assertUse(ExerciseUse())

        save(Workout(monday, note = "출장지 헬스장").add(squat).add(thrust).add(squat))
        save(Workout(tuesday).add(squat).copy(finished = true))
        save(Workout(tuesday.plusDays(1)).add(thrust))
        assertUse(ExerciseUse(workouts = 2, sets = 3, lostWorkouts = 1))

        routines.add(newRoutine("스쿼트 데이").add(squat).add(thrust)).getOrThrow()
        routines.add(newRoutine("맨몸 데이").add(thrust)).getOrThrow()
        assertUse(ExerciseUse(workouts = 2, sets = 3, lostWorkouts = 1, routines = 1))

        workouts.edit(tuesday) { null }.getOrThrow()
        assertUse(ExerciseUse(workouts = 1, sets = 2, routines = 1))
    }

    @Test
    fun `a Workout that is not saved yet counts, too, and only once`() = runTest {
        saveBoth()
        val saved = Workout(monday).add(squat)
        save(saved)
        save(Workout(tuesday).add(squat))

        workouts.setUnsaved(saved.addSet(saved.entries.single().id))
        assertUse(ExerciseUse(workouts = 2, sets = 3))
        workouts.setUnsaved(saved.copy(finished = true))
        assertUse(ExerciseUse(workouts = 2, sets = 2, lostWorkouts = 1))
        // It is still in the one that is saved
        workouts.setUnsaved(Workout(monday).add(thrust))
        assertUse(ExerciseUse(workouts = 2, sets = 2))
        workouts.setUnsaved(Workout(tuesday.plusDays(1)).add(squat))
        assertUse(ExerciseUse(workouts = 3, sets = 3))
    }

    @Test
    fun `a Routine that is not saved yet counts, too, and only once`() = runTest {
        saveBoth()
        val squatDay = newRoutine("스쿼트 데이")
        val bodyweight = newRoutine("맨몸 데이")
        routines.add(squatDay.add(squat)).getOrThrow()
        routines.add(bodyweight).getOrThrow()

        routines.setUnsaved(bodyweight.add(squat))
        assertUse(ExerciseUse(routines = 2))
        routines.setUnsaved(squatDay.add(thrust))
        assertUse(ExerciseUse(routines = 2))
    }

    @Test
    fun `what only an Undo would bring back is not there, and does not count`() = runTest {
        saveBoth()

        workouts.setForUndo(listOf(Workout(monday).add(squat)))

        assertUse(ExerciseUse())
    }

    private suspend fun saveBoth() = listOf(squat, thrust).forEach { catalog.save(it).getOrThrow() }

    private suspend fun save(workout: Workout) {
        workouts.edit(workout.date) { workout }.getOrThrow()
    }

    /** Of the [squat]. */
    private suspend fun assertUse(use: ExerciseUse) =
        assertEquals(use, catalog.observeUse(squat.id).first())
}
