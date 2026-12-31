package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** The question on the page of an Exercise, and what follows from the answer. */
class DeleteExerciseViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val monday = LocalDate.of(2027, 1, 4)
    private val savedState = SavedStateHandle()
    private val viewModel by lazy { ExerciseViewModel(squat.id, savedState, catalog) }

    private val oneSet = ExerciseUse(workouts = 1, sets = 1)

    /** Ends everything that still uses the database first. Otherwise it fails later, in another test. */
    @AfterTest
    fun close() = runBlocking {
        viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
        writes.run { }
        database.close()
    }

    @Test
    fun `asks with what goes, also in a new process, and deletes that`() = onScreen {
        workouts.edit(monday) { Workout(monday).add(squat) }.getOrThrow()
        assertNull(viewModel.useToDelete.value)

        viewModel.askToDelete()

        assertEquals(oneSet, question())
        val restored = ExerciseViewModel(squat.id, savedState, catalog)
        assertEquals(oneSet, restored.useToDelete.first { it != null })
        restored.viewModelScope.coroutineContext.job.cancelAndJoin()

        // Two quick taps
        repeat(2) { viewModel.delete(confirmed = oneSet) }
        viewModel.state.first { it == ExerciseState.Deleted }
        viewModel.useToDelete.first { it == null }
        assertEquals(emptyList(), catalog.observeAll().first())
        assertEquals(Workout(monday), workouts.observe(monday).first())

        // A late tap on the page finds nothing to change, and so nothing that fails
        viewModel.setHidden(true)
        writes.run { }
        assertNull(writes.failure.value)
    }

    @Test
    fun `an answer to the question before deletes nothing, and the question stays`() = onScreen {
        viewModel.askToDelete()
        assertEquals(ExerciseUse(), question())
        val workout = Workout(monday).add(squat)
        workouts.edit(monday) { workout }.getOrThrow()

        viewModel.delete(confirmed = ExerciseUse())

        writes.run { }
        assertEquals(workout, workouts.observe(monday).first())
        assertEquals(oneSet, viewModel.useToDelete.first { it == oneSet })
        // The page learns of the refusal a moment after it, and until then does nothing
        while (catalog.observeAll().first().isNotEmpty()) viewModel.delete(confirmed = oneSet)
        viewModel.state.first { it == ExerciseState.Deleted }
    }

    @Test
    fun `without an answer, nothing happens`() = onScreen {
        viewModel.askToDelete()
        assertNotNull(question())

        viewModel.stopAskingToDelete()

        viewModel.useToDelete.first { it == null }
        writes.run { }
        assertEquals(listOf(squat), catalog.observeAll().first())
    }

    @Test
    fun `the question closes when it fails, so that the message about it can be read`() = onScreen {
        execute(
            "CREATE TRIGGER refuse BEFORE DELETE ON exercise " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )
        viewModel.askToDelete()
        question()

        viewModel.delete(confirmed = ExerciseUse())

        assertNotNull(writes.failure.first { it != null })
        viewModel.useToDelete.first { it == null }
        // Everything goes on as before
        execute("DROP TRIGGER refuse")
        viewModel.setHidden(true)
        writes.run { }
        assertEquals(listOf(squat.copy(hidden = true)), catalog.observeAll().first())
    }

    private suspend fun question() = viewModel.useToDelete.first { it != null }

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }

    private fun onScreen(test: suspend TestScope.() -> Unit) = runTest {
        catalog.save(squat).getOrThrow()
        val screen = launch(Dispatchers.Unconfined) {
            launch { viewModel.state.collect { } }
            viewModel.useToDelete.collect { }
        }
        viewModel.state.first { it is ExerciseState.Shown }
        test()
        screen.cancel()
    }
}
