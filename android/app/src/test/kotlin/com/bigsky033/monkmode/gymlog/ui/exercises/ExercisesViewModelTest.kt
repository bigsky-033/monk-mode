package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class ExercisesViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val catalog = CatalogStore(database, WriteQueue())
    private val viewModel = ExercisesViewModel(SavedStateHandle(), catalog)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `says that the catalog is empty, but only after reading it`() = runTest {
        assertFalse(viewModel.state.value.isCatalogEmpty)

        viewModel.state.first { it.isCatalogEmpty }
    }

    @Test
    fun `shows a new Exercise at once`() = runTest {
        viewModel.state.first { it.isCatalogEmpty }

        catalog.save(newExercise("Plank", ExerciseType.Time, WeightUnit.Kg))

        val state = viewModel.state.first { !it.isCatalogEmpty && it.search.found.isNotEmpty() }
        assertEquals(listOf("Plank"), state.search.found.map { it.name })
    }

    @Test
    fun `a catalog with only hidden Exercises looks empty`() = runTest {
        val plank = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)
        catalog.save(plank.copy(hidden = true))

        assertEquals(emptyList(), viewModel.state.first { it.isCatalogEmpty }.search.found)
    }

    @Test
    fun `shows only what the search finds`() = runTest {
        catalog.save(newExercise("Plank", ExerciseType.Time, WeightUnit.Kg))
        catalog.save(newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg))

        viewModel.search("legpress")

        val state = viewModel.state.first { it.search.found.isNotEmpty() }
        assertEquals(listOf("Leg Press"), state.search.found.map { it.name })
    }
}
