package com.bigsky033.monkmode.gymlog.ui.exercises

import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class ExerciseViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val viewModel by lazy { ExerciseViewModel(legPress.id, catalog) }

    @AfterTest
    fun close() = database.close()

    @Test
    fun `shows the Exercise, and notices when it is gone`() = runTest {
        catalog.save(legPress)
        viewModel.state.first { it == ExerciseState.Shown(legPress) }

        catalog.delete(legPress.id)

        viewModel.state.first { it == ExerciseState.Deleted }
    }
}
