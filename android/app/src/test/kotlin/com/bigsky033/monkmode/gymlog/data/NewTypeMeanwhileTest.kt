package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.tick
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/**
 * An Exercise that no Workout uses can get any type. For a moment, a list can still have it with the old one, and then a
 * new entry has Values that the new type does not have.
 */
class NewTypeMeanwhileTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val data = GymLogData(database, writes, TestClock())

    private val monday = LocalDate.of(2027, 1, 4)
    private val hipThrust = newExercise("힙 쓰러스트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
    private val onlyReps = PartValues(reps = 5)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `no unit is saved without a weight`() = runTest {
        save(hipThrust)
        changeType(hipThrust, ExerciseType.Reps)

        val onScreen = withFiveReps(hipThrust)
        workouts.setUnsaved(onScreen)
        assertEquals(onlyReps, data.readAsImport().onlyValues())
        workouts.edit(monday) { onScreen }.getOrThrow()
        workouts.setUnsaved(null)

        assertEquals(onlyReps, saved()?.onlyValues())
        assertEquals(onlyReps, data.readAsImport().onlyValues())
    }

    @Test
    fun `neither is it when the Exercise was merged after that`() = runTest {
        save(hipThrust, airSquat)
        changeType(hipThrust, ExerciseType.Reps)
        val merged = catalog.merge(hipThrust.id, airSquat.id)
        assertEquals(Result.success(MergeResult.Merged), merged)

        workouts.edit(monday) { withFiveReps(hipThrust) }.getOrThrow()

        assertEquals(airSquat.id, saved()?.entries?.single()?.exerciseId)
        assertEquals(onlyReps, saved()?.onlyValues())
        assertEquals(onlyReps, data.readAsImport().onlyValues())
    }

    @Test
    fun `a Set without its new required Value has no tick, and the Workout is not finished`() =
        runTest {
            save(hipThrust)
            changeType(hipThrust, ExerciseType.Time)
            val onScreen = withFiveReps(hipThrust).let {
                it.tick(it.entries.single().sets.single().id, hipThrust).finish()
            }

            workouts.edit(monday) { onScreen }.getOrThrow()

            val set = saved()?.entries?.single()?.sets?.single()
            assertEquals(false to listOf(PartValues()), set?.performed to set?.values)
            assertEquals(false, saved()?.finished)
            assertEquals(saved()?.finished, data.readAsImport().workouts.single().workout.finished)
        }

    @Test
    fun `saving the same again changes nothing`() = runTest {
        save(hipThrust)
        changeType(hipThrust, ExerciseType.Reps)
        val onScreen = withFiveReps(hipThrust)
        workouts.edit(monday) { onScreen }.getOrThrow()
        val before = data.readAll()

        workouts.edit(monday) { onScreen }.getOrThrow()

        assertEquals(before, data.readAll())
        assertNull(writes.failure.value)
    }

    @Test
    fun `a Backup also leaves out what an earlier version has saved`() = runTest {
        save(hipThrust)
        changeType(hipThrust, ExerciseType.Reps)
        // Not through the store, which does not do that any more
        database.workouts().insert(withFiveReps(hipThrust), changedAt = 0)

        assertEquals(onlyReps, data.readAsImport().onlyValues())
    }

    private suspend fun save(vararg exercises: Exercise) =
        exercises.forEach { catalog.save(it).getOrThrow() }

    private suspend fun changeType(exercise: Exercise, type: ExerciseType) {
        val result = catalog.edit(exercise.id) { it.changeType(type, WeightUnit.Kg) }
        assertEquals(Result.success(SaveResult.Saved), result)
    }

    /** With one entry, as the [exercise] was when the list was read. */
    private fun withFiveReps(exercise: Exercise): Workout {
        val workout = Workout(monday).add(exercise)
        val set = workout.entries.single().sets.single().id
        return workout.changeValue(set, exercise.columns.last(), 5)
    }

    private suspend fun saved() = workouts.observe(monday).first()

    private fun Workout.onlyValues() = entries.single().sets.single().values.single()

    private fun Backup.onlyValues() = workouts.single().workout.onlyValues()
}
