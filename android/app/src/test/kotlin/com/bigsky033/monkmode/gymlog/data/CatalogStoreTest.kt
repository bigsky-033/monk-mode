package com.bigsky033.monkmode.gymlog.data

import androidx.room3.withWriteTransaction
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class CatalogStoreTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `reads back what was saved`() = runTest {
        val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)
        val plank = newExercise("플랭크", ExerciseType.Time, WeightUnit.Kg)

        assertEquals(Result.success(SaveResult.Saved), catalog.save(legPress))
        assertEquals(Result.success(SaveResult.Saved), catalog.save(plank))

        assertEquals(setOf(legPress, plank), catalog.observeAll().first().toSet())
    }

    @Test
    fun `reads the Parts in their order`() = runTest {
        val parts = listOf(
            Part(ExerciseType.WeightAndReps, WeightUnit.Kg),
            Part(ExerciseType.Reps, null),
            Part(ExerciseType.WeightAndReps, WeightUnit.Lb)
        )
        catalog.save(Exercise(id = "1", name = "Row + Push-up + Curl", parts))

        assertEquals(parts, catalog.observeAll().first().single().parts)
    }

    @Test
    fun `refuses a name that is taken, also in another spelling, and says which Exercise has it`() =
        runTest {
            val legPress = newExercise("레그프레스", ExerciseType.WeightAndReps, WeightUnit.Kg)
            catalog.save(legPress)

            val result = catalog.save(newExercise("레그 프레스", ExerciseType.Reps, WeightUnit.Kg))

            assertEquals(Result.success(SaveResult.NameTaken(legPress)), result)
            assertEquals(listOf(legPress), catalog.observeAll().first())
        }

    @Test
    fun `cannot save inside the transaction of another write`() = runTest(timeout = 5.seconds) {
        val plank = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)

        val result = writes.run { database.withWriteTransaction { catalog.save(plank) } }

        assertTrue(result.isFailure)
        assertEquals(emptyList(), catalog.observeAll().first())
    }
}
