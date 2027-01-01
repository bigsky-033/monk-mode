package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.duplicate
import com.bigsky033.monkmode.gymlog.domain.newExercise
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/** A screen can still have the Exercise that a merge has removed a moment ago, and put it into a Routine. */
class RoutineAfterMergeTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)
    private val data = GymLogData(database, writes, TestClock())

    private val duplicate = newExercise("바벨 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val deadlift = newExercise("데드리프트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val squatDay =
        Routine("1", "스쿼트 데이", listOf(RoutineEntry("a", duplicate.id, 4, "5", "벨트 없이")))

    @AfterTest
    fun close() = database.close()

    @Test
    fun `a new entry with it is saved with the one that is left`() = runTest {
        saveAll()
        merge(duplicate, squat)
        val onScreen = squatDay.add(duplicate).add(deadlift)

        routines.setUnsaved(onScreen)
        routines.edit("1") { onScreen }.getOrThrow()

        assertEquals(onScreen.with(squat, squat, deadlift), saved())
        // The very same change is saved now, so nothing waits any more
        assertNull(routines.findUnsaved("1"))
        assertNull(writes.failure.value)
    }

    @Test
    fun `a new Routine with it is saved with the one that is left`() = runTest {
        saveAll()
        merge(duplicate, squat)
        merge(squat, deadlift)
        val copy = squatDay.add(squat).duplicate("데드리프트 데이")

        routines.add(copy).getOrThrow()

        assertEquals(copy.with(deadlift, deadlift), routines.observe(copy.id).first())
    }

    @Test
    fun `its entry is left out when the other Exercise was deleted later`() = runTest {
        saveAll()
        merge(duplicate, squat)
        val use = ExerciseUse(routines = 1)
        assertEquals(Result.success(true), catalog.delete(squat.id, confirmed = use))

        routines.edit("1") { squatDay.add(duplicate).add(deadlift) }.getOrThrow()

        assertEquals(listOf(deadlift.id), saved()?.entries?.map { it.exerciseId })
    }

    @Test
    fun `until it is saved, the other Exercise counts as used, and a Backup has it`() = runTest {
        saveAll()
        merge(duplicate, squat)
        val onScreen = squatDay.add(duplicate)

        routines.setUnsaved(onScreen)

        val expected = onScreen.with(squat, squat)
        assertEquals(expected, routines.findUnsaved("1"))
        assertEquals(listOf(expected), data.readAll().routines)
        val entries = data.readAsImport().routines.single().entries
        assertEquals(listOf(squat.id, squat.id), entries.map { it.exerciseId })
        val refused = Result.success(MergeResult.RoutineNotSaved)
        assertEquals(refused, catalog.merge(squat.id, deadlift.id))
    }

    private suspend fun saveAll() {
        listOf(duplicate, squat, deadlift).forEach { catalog.save(it).getOrThrow() }
        routines.add(squatDay).getOrThrow()
    }

    private suspend fun merge(from: Exercise, into: Exercise) =
        assertEquals(Result.success(MergeResult.Merged), catalog.merge(from.id, into.id))

    private suspend fun saved() = routines.observe("1").first()

    /** With these [exercises] in its entries, and nothing else changed. */
    private fun Routine.with(vararg exercises: Exercise) = copy(
        entries = entries.zip(exercises) { entry, exercise -> entry.copy(exerciseId = exercise.id) }
    )
}
