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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
        assertEquals(legPress, shown { true }.exercise)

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

    @Test
    fun `offers all Tags of the catalog, and gives and takes them with a tap`() = runTest {
        catalog.save(legPress.copy(tags = setOf("하체")))
        val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)
        catalog.save(legCurl.copy(tags = setOf("머신", "하체")))
        assertEquals(listOf("머신", "하체"), shown { true }.tags)

        viewModel.setTag("머신", true)
        viewModel.setTag("하체", false)

        shown { it.exercise.tags == setOf("머신") }
    }

    @Test
    fun `a Tag that was taken from the last Exercise can be tapped again`() = runTest {
        catalog.save(legPress.copy(tags = setOf("하체")))
        val screen = launch(Dispatchers.Unconfined) { viewModel.state.collect { } }
        shown { true }

        viewModel.setTag("하체", false)

        assertEquals(listOf("하체"), shown { it.exercise.tags.isEmpty() }.tags)
        screen.cancel()
    }

    @Test
    fun `changes the Default Unit`() = runTest {
        catalog.save(legPress)

        viewModel.changeUnit(WeightUnit.Lb)

        shown { it.exercise.parts == listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb)) }
    }

    /** The page as soon as it is as [expected]. */
    private suspend fun shown(expected: (ExerciseState.Shown) -> Boolean) =
        viewModel.state.filterIsInstance<ExerciseState.Shown>().first(expected)

    private suspend fun saved() = catalog.observeAll().first().single()
}
