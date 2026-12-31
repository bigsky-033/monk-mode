package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.newExercise
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ExerciseInRoutineTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val routines = RoutineStore(database, writes)

    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
    private val wallSit = newExercise("월 싯", ExerciseType.Time, WeightUnit.Kg)
    private val routine = Routine(
        id = "routine",
        name = "맨몸 데이",
        entries = listOf(
            RoutineEntry("a", airSquat.id, 4, "20–25", "천천히 내려가기"),
            RoutineEntry("b", wallSit.id, targetReps = "45–60")
        )
    )

    @AfterTest
    fun close() = database.close()

    @Test
    fun `an Exercise that a Routine uses is not deleted, unless the user has agreed to it`() =
        runTest {
            saveAll()
            assertTrue(catalog.observeIsInRoutine(airSquat.id).first())
            assertFalse(catalog.observeIsInWorkout(airSquat.id).first())

            assertEquals(Result.success(false), catalog.delete(airSquat.id))
            assertEquals(setOf(airSquat, wallSit), catalog.observeAll().first().toSet())

            routines.delete(routine.id).getOrThrow()
            assertFalse(catalog.observeIsInRoutine(airSquat.id).first())
            assertEquals(Result.success(true), catalog.delete(airSquat.id))
        }

    @Test
    fun `it can be hidden, and stays in the Routine`() = runTest {
        saveAll()

        val result = catalog.edit(airSquat.id) { it.copy(hidden = true) }

        assertEquals(Result.success(SaveResult.Saved), result)
        assertEquals(listOf(routine), routines.observeAll().first())
    }

    @Test
    fun `its type can still change in every way, because a Routine has no values`() = runTest {
        saveAll()

        val result = catalog.edit(airSquat.id) { it.changeType(ExerciseType.Time, WeightUnit.Kg) }

        assertEquals(Result.success(SaveResult.Saved), result)
        assertEquals(listOf(routine), routines.observeAll().first())
    }

    @Test
    fun `the same is true for a Routine that is not saved yet`() = runTest {
        saveAll()
        val unused = newExercise("일립티컬", ExerciseType.Cardio, WeightUnit.Kg)
        catalog.save(unused).getOrThrow()

        routines.setUnsaved(routine.copy(entries = listOf(RoutineEntry("c", unused.id))))

        assertTrue(catalog.observeIsInRoutine(unused.id).first())
        assertEquals(Result.success(false), catalog.delete(unused.id))
        // It is still in the one that is saved
        assertEquals(Result.success(false), catalog.delete(airSquat.id))
    }

    private suspend fun saveAll() {
        listOf(airSquat, wallSit).forEach { catalog.save(it).getOrThrow() }
        routines.add(routine).getOrThrow()
    }
}
