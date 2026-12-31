package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.MergeResult
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** The Calendar keeps its Workout behind the other tabs, while the user merges an Exercise that it has. */
@OptIn(ExperimentalCoroutinesApi::class)
class MergeWhileLoggingTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val viewModel by lazy {
        CalendarViewModel(SavedStateHandle(), workouts, catalog, clock)
    }

    private val monday = LocalDate.of(2027, 1, 4)
    private val duplicate = newExercise("바벨 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val deadlift = newExercise("데드리프트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val reps = squat.columns.last()

    @AfterTest
    fun close() = database.close()

    @Test
    fun `the open entry of the removed one stays open, and goes on with the other one`() =
        logging { set ->
            viewModel.changeValue(set, reps, "5")
            viewModel.tick(set, duplicate)
            viewModel.leave()

            assertMerged()
            viewModel.comeToFront().join()

            val names = listOf("백 스쿼트", "데드리프트")
            viewModel.state.first { state -> state.names() == names }
            val open = entries().single { it.isOpen }
            assertEquals("백 스쿼트", open.exercise.name)

            viewModel.addSet(open.entry.id)
            val next = entries().first().entry.sets.last().id
            viewModel.changeValue(next, reps, "4")
            assertTrue(viewModel.tick(next, open.exercise))
            val values = listOf(5, 4).map { PartValues(null, WeightUnit.Lb, reps = it) }
            val saved = saved().entries.first()
            assertEquals(squat.id, saved.exerciseId)
            assertEquals(values, saved.sets.map { it.values.single() })
        }

    @Test
    fun `what the user types about a Set of the removed one is still saved`() = logging { set ->
        val entry = entries().first().entry.id
        fun type(end: String) {
            viewModel.changeNoteOfSet(set, "천천히$end")
            viewModel.changeLabel(set, "와이드$end", used = emptyList())
            viewModel.changeNoteOfEntry(entry, "벨트 없이$end")
            viewModel.changeNote(monday, "출장지 헬스장$end")
        }
        suspend fun assertSaved(exercise: Exercise, end: String) {
            val saved = saved()
            assertEquals("출장지 헬스장$end", saved.note)
            val first = saved.entries.first()
            assertEquals(exercise.id to "벨트 없이$end", first.exerciseId to first.note)
            assertEquals(set, first.sets.single().id)
            assertEquals("천천히$end", first.sets.single().note)
            assertEquals("와이드$end", first.sets.single().label)
        }
        type("")
        assertSaved(duplicate, "")

        assertMerged()

        // At once, when the Calendar may not know of the merge yet
        type(" 1")
        assertSaved(squat, " 1")
        viewModel.state.first { it.names()?.first() == "백 스쿼트" }
        type(" 2")
        assertSaved(squat, " 2")
        assertNull(writes.failure.value)
    }

    @Test
    fun `an Exercise that Undo would bring back is only merged when Undo is over`() =
        logging { set ->
            viewModel.changeValue(set, reps, "5")
            viewModel.tick(set, duplicate)
            val before = saved()
            viewModel.finish()

            assertEquals(MergeResult.WorkoutNotSaved, merge())
            viewModel.undo(assertNotNull(viewModel.message.value))
            assertEquals(before, saved())

            viewModel.finish()
            viewModel.leave()
            assertNull(viewModel.message.value)
            assertMerged()
            assertEquals(listOf(squat.id), saved().entries.map { it.exerciseId })
        }

    @Test
    fun `a swapped Exercise is only merged when Undo is over, and then its ticked Sets stay`() =
        logging { set ->
            viewModel.changeValue(set, reps, "5")
            viewModel.tick(set, duplicate)
            val before = saved()
            val swapped = before.entries.first()
            viewModel.swap(swapped.id, squat)

            assertEquals(MergeResult.WorkoutNotSaved, merge())
            viewModel.undo(assertNotNull(viewModel.message.value))
            assertEquals(before, saved())

            viewModel.swap(swapped.id, squat)
            viewModel.closeMessage(assertNotNull(viewModel.message.value))
            assertMerged()
            val entries = saved().entries
            val exercises = listOf(squat, squat, deadlift)
            assertEquals(exercises.map { it.id }, entries.map { it.exerciseId })
            assertEquals(swapped.sets, entries.first().sets)
        }

    @Test
    fun `an Exercise in a Workout that could not be saved is only merged after it is saved`() =
        logging { set ->
            execute(
                "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
            viewModel.changeValue(set, reps, "5")
            viewModel.leave()
            writes.run { }

            execute("DROP TRIGGER refuse")
            assertEquals(MergeResult.WorkoutNotSaved, merge())
            assertEquals(listOf("바벨 스쿼트", "데드리프트"), entries().map { it.exercise.name })

            viewModel.comeToFront().join()
            viewModel.leave()
            assertMerged()
            val saved = saved().entries.first()
            assertEquals(squat.id, saved.exerciseId)
            assertEquals(5, saved.sets.single().values.single().reps)
        }

    /** Not before the Calendar knows that its last change is saved. Nobody taps that fast. */
    private suspend fun assertMerged() {
        writes.unsavedWorkouts.first { !it.use(duplicate.id) }
        assertEquals(MergeResult.Merged, merge())
    }

    private suspend fun merge(): MergeResult {
        writes.run { }
        return catalog.merge(duplicate.id, squat.id).getOrThrow()
    }

    private suspend fun saved(): Workout {
        writes.run { }
        return checkNotNull(workouts.observe(monday).first())
    }

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    private fun CalendarState.names() =
        (this as? CalendarState.Logging)?.entries?.map { it.exercise.name }

    private fun TestScope.entries(): List<EntryState> {
        runCurrent()
        return (viewModel.state.value as CalendarState.Logging).entries
    }

    /**
     * Runs [test] with a Workout in progress on screen. It gets the ID of the only Set of the [duplicate], whose entry is
     * open. Then it ends everything that still uses the database.
     */
    private fun logging(test: suspend TestScope.(setId: String) -> Unit) = runTest {
        listOf(duplicate, squat, deadlift).forEach { catalog.save(it).getOrThrow() }
        val workout = Workout(monday).add(duplicate).add(deadlift)
        workouts.edit(monday) { workout }.getOrThrow()
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront()
            viewModel.state.first { it is CalendarState.Logging }
            test(workout.entries.first().sets.single().id)
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
