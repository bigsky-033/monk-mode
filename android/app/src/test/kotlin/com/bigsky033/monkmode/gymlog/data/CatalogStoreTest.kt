package com.bigsky033.monkmode.gymlog.data

import androidx.room3.withWriteTransaction
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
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
            Part(ExerciseType.WeightAndReps, WeightUnit.Kg, "Shrug"),
            Part(ExerciseType.Reps, null, "Burpee"),
            Part(ExerciseType.WeightAndReps, WeightUnit.Lb, "Pullover")
        )
        catalog.save(Exercise(id = "1", name = "Shrug + Burpee + Pullover", parts))

        assertEquals(parts, catalog.observeAll().first().single().parts)
    }

    @Test
    fun `reads whether the Parts share a weight`() = runTest {
        val parts = listOf("Preacher", "Hammer").map {
            Part(ExerciseType.WeightAndReps, WeightUnit.Lb, it)
        }
        val shared = newSuperset("Preacher curl + Hammer curl", parts, sharedWeight = true)
        val separate = newSuperset("Hammer curl + Preacher curl", parts)

        listOf(shared, separate).forEach { catalog.save(it) }

        assertEquals(setOf(shared, separate), catalog.observeAll().first().toSet())
    }

    @Test
    fun `reads the Aliases in their order`() = runTest {
        val rdl = exercise("바벨 RDL").copy(aliases = listOf("루마니안 데드", "Barbell RDL", "RDL"))

        catalog.save(rdl)

        assertEquals(listOf(rdl), catalog.observeAll().first())
    }

    @Test
    fun `reads the Tags, and different Exercises can have the same one`() = runTest {
        val squat = exercise("백 스쿼트").copy(tags = setOf("하체", "바벨"))
        val deadlift = exercise("데드리프트").copy(tags = setOf("등", "바벨"))

        catalog.save(squat)
        catalog.save(deadlift)

        assertEquals(setOf(squat, deadlift), catalog.observeAll().first().toSet())
    }

    @Test
    fun `reads the Fixed Note as it was written`() = runTest {
        val legPress = exercise("Leg Press").copy(fixedNote = " 안장 4칸,\n\"발판\" 2 ")

        catalog.save(legPress)

        assertEquals(listOf(legPress), catalog.observeAll().first())
    }

    @Test
    fun `reads a hidden Exercise too, and its names stay taken`() = runTest {
        val legPress = exercise("Leg Press").copy(aliases = listOf("레그 프레스"), hidden = true)

        catalog.save(legPress)

        assertEquals(listOf(legPress), catalog.observeAll().first())
        val taken = Result.success(SaveResult.NameTaken(legPress))
        assertEquals(taken, catalog.save(exercise("legpress")))
        assertEquals(taken, catalog.save(exercise("레그프레스")))
    }

    @Test
    fun `a name and an Alias cannot be the same`() = runTest {
        val rdl = exercise("바벨 RDL").copy(aliases = listOf("루마니안 데드"))
        catalog.save(rdl)
        val taken = Result.success(SaveResult.NameTaken(rdl))

        assertEquals(taken, catalog.save(exercise("루마니안데드")))
        val other = exercise("데드리프트")
        assertEquals(taken, catalog.save(other.copy(aliases = listOf("deadlift", "바벨 rdl"))))
        assertEquals(taken, catalog.save(other.copy(aliases = listOf("루마니안 데드"))))
        assertEquals(listOf(rdl), catalog.observeAll().first())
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

    private fun exercise(name: String) =
        newExercise(name, ExerciseType.WeightAndReps, WeightUnit.Kg)
}
