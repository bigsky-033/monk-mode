package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.MergeResult
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.fail
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Rule

/** An Exercise was merged, and the Calendar does not know it yet. What the user does there is still saved. */
@OptIn(ExperimentalCoroutinesApi::class)
class SaveAfterMergeTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val viewModel by lazy { newCalendarViewModel(database, writes, clock) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val duplicate = newExercise("바벨 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val deadlift = newExercise("데드리프트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val squatDay = newRoutine("스쿼트 데이").add(duplicate)
    private val choice = RoutineChoice(squatDay, listOf(duplicate))

    @AfterTest
    fun close() = database.close()

    @Test
    fun `Undo brings an entry back with the Exercise that is left`() {
        val before = Workout(monday).add(duplicate).add(deadlift)
        logging(before) {
            // Busy right behind the merge, so the Workout on screen still has the removed Exercise
            val isFree = CompletableDeferred<Unit>()
            merge(andThen = { isFree.await() })

            viewModel.removeEntry(before.entries.first().id)
            viewModel.undo(assertNotNull(viewModel.message.value))
            isFree.complete(Unit)

            val after = before.entries.first().copy(exerciseId = squat.id)
            assertEquals(listOf(after, before.entries.last()), saved().entries)
            assertSavedAndShown(squat, deadlift)
        }
    }

    @Test
    fun `a new entry gets the Exercise that is left`() = logging(Workout(monday).add(deadlift)) {
        merge()

        viewModel.add(duplicate).join()

        assertSavedAndShown(deadlift, squat)
    }

    @Test
    fun `a swapped entry gets the Exercise that is left`() {
        val before = Workout(monday).add(deadlift)
        logging(before) {
            merge()

            viewModel.swap(before.entries.single().id, duplicate).join()

            assertSavedAndShown(squat)
        }
    }

    @Test
    fun `the entries of a Routine get the Exercise that is left`() =
        logging(Workout(monday).add(deadlift)) {
            merge()

            viewModel.add(choice).join()

            assertSavedAndShown(deadlift, squat)
        }

    @Test
    fun `a Workout from a Routine starts with the Exercise that is left`() = onScreen(null) {
        viewModel.state.waitFor { it is CalendarState.NoWorkout }
        merge()

        viewModel.start(choice)

        assertSavedAndShown(squat)
    }

    /** The database does [andThen] right behind the merge, before anything that the screen asks for. */
    private suspend fun TestScope.merge(andThen: suspend () -> Unit = {}) {
        writes.unsaved.waitFor { !it.isInWorkout(duplicate.id) }
        val merging = async(start = CoroutineStart.UNDISPATCHED) {
            catalog.merge(duplicate.id, squat.id)
        }
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { andThen() } }
        assertEquals(MergeResult.Merged, merging.await().getOrThrow())
    }

    /** Also what the user types later, into the new entry and about the day. */
    private suspend fun assertSavedAndShown(vararg exercises: Exercise) {
        writes.run { }
        assertNull(writes.failure.value)
        val names = exercises.map { it.name }
        val shown = viewModel.state.waitFor { state ->
            (state as? CalendarState.Logging)?.entries?.map { it.exercise.name } == names
        } as CalendarState.Logging
        val entry = shown.entries.single { it.exercise.id == squat.id }.entry
        viewModel.changeValue(entry.sets.single().id, squat.columns.last(), "5")
        viewModel.changeNote(monday, "출장지 헬스장")

        val saved = saved()
        assertEquals(exercises.map { it.id }, saved.entries.map { it.exerciseId })
        val set = saved.entries.single { it.id == entry.id }.sets.single()
        assertEquals(5, set.values.single().reps)
        assertEquals("출장지 헬스장", saved.note)
        assertNull(writes.failure.value)
        writes.unsaved.waitFor { it.onScreen == null }
    }

    /** Fails when it does not come. In real time, because the database does not know the time of the test. */
    private suspend fun <T : Any> StateFlow<T>.waitFor(isExpected: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeoutOrNull(WAIT_LIMIT) { first(isExpected) } }
            ?: fail("It stays $value")

    private suspend fun saved(): Workout {
        writes.run { }
        return checkNotNull(workouts.observe(monday).first())
    }

    private fun logging(workout: Workout, test: suspend TestScope.() -> Unit) = onScreen(workout) {
        viewModel.state.waitFor { it is CalendarState.Logging }
        test()
    }

    /** Runs [test] with this [workout] on screen. Then it ends everything that still uses the database. */
    private fun onScreen(workout: Workout?, test: suspend TestScope.() -> Unit) = runTest {
        listOf(duplicate, squat, deadlift).forEach { catalog.save(it).getOrThrow() }
        RoutineStore(database, writes).add(squatDay).getOrThrow()
        workouts.edit(monday) { workout }.getOrThrow()
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront().join()
            test()
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
