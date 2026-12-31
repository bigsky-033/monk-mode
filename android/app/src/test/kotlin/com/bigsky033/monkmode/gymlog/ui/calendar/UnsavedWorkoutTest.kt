package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.GymLogData
import com.bigsky033.monkmode.gymlog.data.MergeResult
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/**
 * How long a Workout counts that could not be saved. Until then, the Exercise that only its new entry has cannot be merged
 * into another one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UnsavedWorkoutTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val viewModel by lazy { newCalendarViewModel(database, writes, clock) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.minusDays(1)
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val legExtension =
        newExercise("레그 익스텐션", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val saved = Workout(monday).add(legExtension)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `it stays on screen and counts, wherever the user wants to go, until it is saved`() =
        withUnsaved {
            val ways = listOf(
                { viewModel.goTo(sunday) },
                { viewModel.turnCalendar(-1) },
                { viewModel.goToPreviousWorkout() },
                {
                    viewModel.leave()
                    clock.time = clock.time.plusDays(1)
                    viewModel.comeToFront()
                },
                { viewModel.goToToday() },
                { viewModel.startEmpty() }
            )
            ways.forEach { go ->
                untilDone(go)
                runCurrent()
                assertEquals(monday, (viewModel.state.value as CalendarState.OfDate).date)
                assertEquals(MergeResult.WorkoutNotSaved, merge())
            }

            allowWorkouts()
            viewModel.goTo(sunday).join()

            viewModel.state.first { it is CalendarState.OfDate && it.date == sunday }
            assertEquals(listOf(legExtension.id, squat.id), savedExercises(monday))
            assertEquals(MergeResult.Merged, merge())
            assertEquals(listOf(legExtension.id, legExtension.id), savedExercises(monday))
        }

    @Test
    fun `it counts until Undo is over after the user has deleted it`() = withUnsaved {
        viewModel.delete(monday)
        writes.run { }
        assertNull(savedExercises(monday))
        assertEquals(MergeResult.WorkoutNotSaved, merge())

        viewModel.closeMessage(assertNotNull(viewModel.message.value))

        assertEquals(MergeResult.Merged, merge())
    }

    @Test
    fun `it does not count any more when an import has replaced the gym log`() = withUnsaved {
        val new = Backup(listOf(squat, legExtension), emptyList(), emptyList())
        GymLogData(database, writes, clock).replaceAll(new) { _, _ -> }

        // The old screen can still be there for a moment
        viewModel.add(squat).join()
        writes.run { }

        val catalog = CatalogStore(database, writes)
        assertEquals(MergeResult.Merged, merge(catalog))
    }

    @Test
    fun `it is lost and does not count any more when Android ends the screen`() = withUnsaved {
        viewModel.end()

        assertEquals(MergeResult.Merged, merge())
        assertEquals(listOf(legExtension.id), savedExercises(monday))
    }

    @Test
    fun `a change right after that is still saved, and does not count for ever`() = withUnsaved {
        viewModel.end()
        allowWorkouts()

        viewModel.changeNote(monday, "출장지 헬스장")
        writes.run { }

        assertEquals(listOf(legExtension.id, squat.id), savedExercises(monday))
        assertEquals(MergeResult.Merged, merge())
    }

    @Test
    fun `it still counts when Android ends an older screen only now`() = withUnsaved {
        val older = viewModel
        val newer = newCalendarViewModel(database, writes, clock)
        newer.comeToFront().join()
        newer.add(squat).join()
        writes.run { }

        older.end()
        assertEquals(MergeResult.WorkoutNotSaved, merge())

        newer.end()
        assertEquals(MergeResult.Merged, merge())
    }

    private suspend fun CalendarViewModel.end() {
        ViewModelStore().also { it.put("calendar", this) }.clear()
        viewModelScope.coroutineContext.job.join()
    }

    private suspend fun merge(catalog: CatalogStore = this.catalog) =
        catalog.merge(from = squat.id, into = legExtension.id).getOrThrow()

    private suspend fun savedExercises(date: LocalDate) =
        workouts.observe(date).first()?.entries?.map { it.exerciseId }

    /** Waits for the end of everything that [go] starts, such as a move that is not possible. */
    private suspend fun untilDone(go: () -> Any) {
        val work = viewModel.viewModelScope.coroutineContext.job
        val before = work.children.toSet()
        go()
        (work.children.toSet() - before).joinAll()
    }

    private suspend fun allowWorkouts() = execute("DROP TRIGGER refuse")

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    /**
     * Runs [test] with the Workout of Monday on screen. An entry with the [squat] was added to it, which the database
     * refuses. Then it ends everything that still uses the database.
     */
    private fun withUnsaved(test: suspend TestScope.() -> Unit) = runTest {
        listOf(squat, legExtension).forEach { catalog.save(it).getOrThrow() }
        workouts.edit(sunday) { Workout(sunday).add(legExtension) }.getOrThrow()
        workouts.edit(monday) { saved }.getOrThrow()
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront().join()
            viewModel.state.first { it is CalendarState.Logging }
            execute(
                "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
            viewModel.add(squat).join()
            writes.run { }
            assertNotNull(writes.failure.value)
            test()
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
