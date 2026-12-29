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
import kotlin.test.assertEquals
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

    @Test
    fun `removes one Alias, also with two quick taps`() = runTest {
        catalog.save(legPress.copy(aliases = listOf("레그 프레스", "다리 밀기")))

        repeat(2) { viewModel.removeAlias("레그 프레스") }

        writes.run { }
        assertEquals(listOf("다리 밀기"), saved().aliases)
    }

    private suspend fun saved() = catalog.observeAll().first().single()
}
