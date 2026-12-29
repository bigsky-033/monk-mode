package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import com.bigsky033.monkmode.gymlog.ui.exercises.ExercisesState
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class PickExerciseViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val viewModel by lazy { PickExerciseViewModel(SavedStateHandle(), catalog, workouts) }

    @AfterTest
    fun close() = database.close()

    @Test
    fun `recently used Exercises come first, and stay in place when one is picked`() = runTest {
        val names = listOf("Bench Press", "Leg Curl", "Leg Press", "Shoulder Press")
        val (_, legCurl, legPress, _) = names.map { save(it, ExerciseType.WeightAndReps) }
        val monday = LocalDate.of(2027, 1, 4)
        workouts.edit(monday) { Workout(monday).add(legPress) }
        workouts.edit(monday.plusDays(2)) { Workout(monday.plusDays(2)).add(legCurl) }
        val order = listOf("Leg Curl", "Leg Press", "Bench Press", "Shoulder Press")

        assertEquals(order, viewModel.state.first { it.search.found.isNotEmpty() }.names)

        workouts.edit(monday.plusDays(2)) { it?.add(legPress) }
        viewModel.search("Press")
        val found = viewModel.state.first { it.searchText == "Press" && it.names.size == 3 }
        assertEquals(order - "Leg Curl", found.names)
    }

    @Test
    fun `other Exercise Types cannot be chosen yet, and their names are taken`() = runTest {
        save("Plank", ExerciseType.Time)

        viewModel.search("Plank")

        val state = viewModel.state.first { it.isCatalogEmpty }
        assertEquals(emptyList(), state.names)
        assertNull(state.search.newName)
    }

    @Test
    fun `a hidden Exercise cannot be chosen`() = runTest {
        val legPress = save("Leg Press", ExerciseType.WeightAndReps)
        viewModel.state.first { it.names == listOf("Leg Press") }

        catalog.edit(legPress.id) { it.copy(hidden = true) }

        assertEquals(emptyList(), viewModel.state.first { it.isCatalogEmpty }.names)
    }

    private suspend fun save(name: String, type: ExerciseType): Exercise =
        newExercise(name, type, WeightUnit.Kg).also { catalog.save(it).getOrThrow() }

    private val ExercisesState.names get() = search.found.map { it.name }
}
