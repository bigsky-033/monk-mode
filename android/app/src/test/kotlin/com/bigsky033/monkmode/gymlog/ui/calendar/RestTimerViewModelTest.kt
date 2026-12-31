package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.viewModelScope
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.InMemorySettings
import com.bigsky033.monkmode.gymlog.data.RestTimer
import com.bigsky033.monkmode.gymlog.data.SettingsStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** The Rest Timer together with the Workouts that it is for. */
@OptIn(ExperimentalCoroutinesApi::class)
class RestTimerViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val settings = SettingsStore(InMemorySettings(), writes)
    private val workouts = WorkoutStore(database, writes, clock)
    private val viewModel by lazy {
        newCalendarViewModel(database, writes, clock, settings = settings)
    }

    private val monday = LocalDate.of(2027, 1, 4)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `Start counts up, and Stop resets it`() = test(ticked(monday)) {
        assertEquals("0:00 stopped", shown())

        viewModel.startRestTimer()
        assertEquals("0:00 runs", shown())
        clock.time = clock.time.plusSeconds(83)
        assertEquals("1:23 runs", shown())

        viewModel.stopRestTimer()
        assertEquals("0:00 stopped", shown())
    }

    @Test
    fun `nothing counts while nobody looks`() = test(ticked(monday)) {
        viewModel.startRestTimer()
        val seen = viewModel.restTimer.first { it?.isRunning == true }

        clock.time = clock.time.plusSeconds(5)
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals(seen, viewModel.restTimer.value)
    }

    @Test
    fun `the last tap counts while the database is busy`() = test(ticked(monday)) {
        rest(seconds = 40)

        whileBusy {
            viewModel.stopRestTimer()
            viewModel.startRestTimer()
        }

        assertEquals("0:00 runs", shown())
    }

    @Test
    fun `both also save what could not be saved before`() = test(ticked(monday)) {
        listOf(viewModel::startRestTimer, viewModel::stopRestTimer).forEach { tap ->
            execute(
                "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
            viewModel.changeNote(monday, "$tap")
            execute("DROP TRIGGER refuse")

            tap()

            runCurrent()
            writes.run { }
            assertEquals("$tap", workouts.observe(monday).first()?.note)
        }
    }

    /** Starts the Rest Timer, and lets this time pass. */
    private fun TestScope.rest(seconds: Long) {
        viewModel.startRestTimer()
        runCurrent()
        clock.time = clock.time.plusSeconds(seconds)
    }

    /** Everything in [change] happens before the database can save any of it. */
    private fun TestScope.whileBusy(change: () -> Unit) {
        val busy = CompletableDeferred<Unit>()
        launch { writes.run { busy.await() } }
        runCurrent()
        change()
        busy.complete(Unit)
    }

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    /** What is on screen as soon as everything is saved. Without the time from when somebody has looked last. */
    private suspend fun TestScope.shown(): String {
        // Twice, because the end of one write can lead to another
        repeat(2) {
            runCurrent()
            writes.run { }
        }
        val now = RestTimer(settings, clock).state.first()
        viewModel.restTimer.first { it == now }
        return now.time.text + if (now.isRunning) " runs" else " stopped"
    }

    private fun ticked(date: LocalDate): Workout {
        val workout = Workout(date).add(legPress)
        val set = workout.entries.single().sets.single().id
        return workout.changeValue(set, legPress.columns.last(), 8).tick(set, legPress)
    }

    /** Runs [test] with the [saved] Workouts, and ends everything that still uses the database. */
    private fun test(vararg saved: Workout, test: suspend TestScope.() -> Unit) = runTest {
        CatalogStore(database, writes).save(legPress).getOrThrow()
        saved.forEach { workouts.edit(it.date) { _ -> it }.getOrThrow() }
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
