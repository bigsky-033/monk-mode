package com.bigsky033.monkmode.gymlog.ui.exercises

import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class CreateExerciseViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val viewModel = CreateExerciseViewModel(catalog)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `weight and reps in kg is preselected`() = runTest {
        viewModel.changeName("Leg Press")
        viewModel.create()
        viewModel.state.first { it.isCreated }

        assertEquals(listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Kg)), savedParts())
    }

    @Test
    fun `saves the chosen Exercise Type and Default Unit`() = runTest {
        viewModel.changeName("Leg Press")
        viewModel.changeType(ExerciseType.Reps)
        viewModel.changeType(ExerciseType.WeightAndReps)
        viewModel.changeUnit(WeightUnit.Lb)
        viewModel.create()
        viewModel.state.first { it.isCreated }

        assertEquals(listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb)), savedParts())
    }

    @Test
    fun `needs a name`() {
        assertFalse(viewModel.state.value.canCreate)

        viewModel.changeName(" ")
        assertFalse(viewModel.state.value.canCreate)
        viewModel.create()

        viewModel.changeName("Leg Press")
        assertTrue(viewModel.state.value.canCreate)
    }

    @Test
    fun `says which Exercise has the name, until the name changes`() = runTest {
        val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg)
        catalog.save(legPress)

        viewModel.changeName("legpress")
        viewModel.create()

        val refused = viewModel.state.first { it.nameTakenBy != null }
        assertEquals(legPress, refused.nameTakenBy)
        assertFalse(refused.isCreated)

        viewModel.changeName("legpress 2")
        assertNull(viewModel.state.value.nameTakenBy)
    }

    @Test
    fun `keeps what was entered when it could not be saved`() = runTest {
        viewModel.changeName("Leg Press")
        val entered = viewModel.state.value
        database.close()

        viewModel.create()
        writes.failure.first { it != null }

        assertEquals(entered, viewModel.state.value)
    }

    private suspend fun savedParts() = catalog.observeAll().first().single().parts
}
