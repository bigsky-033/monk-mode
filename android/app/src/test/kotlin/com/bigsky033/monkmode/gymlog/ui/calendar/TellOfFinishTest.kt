package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.FinishedWorkouts
import com.bigsky033.monkmode.gymlog.data.GymLogData
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** An Automatic Backup starts after each Finish, so the Calendar has to tell of each one. */
@OptIn(ExperimentalCoroutinesApi::class)
class TellOfFinishTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val finished = FinishedWorkouts()
    private val viewModel by lazy {
        newCalendarViewModel(database, writes, clock, finished = finished)
    }

    private val monday = LocalDate.of(2027, 1, 4)
    private val airSquat = newExercise("Air squat", ExerciseType.WeightAndReps, WeightUnit.Lb)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `each Finish counts once, also after an edit, and Undo does not count`() =
        onMonday(ticked(monday)) {
            // The second one is the other half of a double tap
            repeat(2) { viewModel.finish() }
            assertEquals(1, finished.count.value)

            viewModel.undo(viewModel.message.value!!)
            assertEquals(1, finished.count.value)

            viewModel.finish()
            viewModel.edit()
            viewModel.finish()
            assertEquals(3, finished.count.value)

            viewModel.delete(monday)
            viewModel.undo(viewModel.message.value!!)
            assertEquals(3, finished.count.value)
            assertEquals(3, finished.countByUser.value)
        }

    @Test
    fun `without a tick, nothing was finished`() = onMonday(filledIn) {
        viewModel.finish()

        assertEquals(0, finished.count.value)
    }

    @Test
    fun `a Backup that starts then has the finished Workout`() = onMonday(ticked(monday)) {
        val slowDatabase = CompletableDeferred<Unit>()
        launch { writes.run { slowDatabase.await() } }
        runCurrent()
        val backup = async {
            finished.count.first { it > 0 }
            GymLogData(database, writes, clock).readAll()
        }
        runCurrent()

        viewModel.finish()
        runCurrent()
        slowDatabase.complete(Unit)

        assertEquals(ticked(monday).finish(), backup.await().workouts.single().workout)
    }

    @Test
    fun `forgotten Workouts that are finished count, and those that are only deleted do not`() =
        onMonday(filledIn, Workout(monday.minusDays(1)).changeNote("벨트 없이")) {
            openLater()
            assertEquals(null, workouts.observe(monday).first())
            assertEquals(0, finished.count.value)

            val tuesday = LocalDate.now(clock)
            workouts.edit(tuesday) { ticked(tuesday) }.getOrThrow()
            openLater()
            assertEquals(true, workouts.observe(tuesday).first()?.finished)
            assertEquals(1, finished.count.value)
            assertEquals(0, finished.countByUser.value)
        }

    private suspend fun openLater() {
        viewModel.leave()
        clock.time = clock.time.plusDays(1)
        viewModel.comeToFront().join()
    }

    private fun ticked(date: LocalDate) = example.copy(date = date)

    private val example = Workout(monday).add(airSquat).let {
        val set = it.entries.single().sets.single().id
        it.changeValue(set, airSquat.columns.last(), 8).tick(set, airSquat)
    }

    /** With the numbers of last time, but without a tick. */
    private val filledIn = Workout(monday).add(airSquat, example.entries)

    /** Runs [test] with the first of the [saved] Workouts on screen. */
    private fun onMonday(vararg saved: Workout, test: suspend TestScope.() -> Unit) = runTest {
        CatalogStore(database, writes).save(airSquat).getOrThrow()
        saved.forEach { workouts.edit(it.date) { _ -> it }.getOrThrow() }
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront()
            viewModel.state.first { it is CalendarState.Logging }
            test()
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
