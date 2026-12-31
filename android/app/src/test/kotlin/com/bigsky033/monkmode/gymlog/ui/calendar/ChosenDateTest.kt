package com.bigsky033.monkmode.gymlog.ui.calendar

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
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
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

/** What happens when the user goes to another date than the one the app has chosen. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChosenDateTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val saved = SavedStateHandle()
    private val viewModel by lazy { newCalendarViewModel(database, writes, clock, saved) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.minusDays(1)
    private val tuesday = monday.plusDays(1)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val workout = Workout(monday).add(legPress)
    private val set = workout.entries.single().sets.single().id
    private val reps = legPress.columns.last()

    @AfterTest
    fun close() = database.close()

    @Test
    fun `starts a Workout on a past date, and only there`() = onScreen {
        goTo(sunday)
        state<CalendarState.NoWorkout>(sunday)
        assertNull(workouts.observe(sunday).first())

        viewModel.startEmpty()

        waitForSearch(sunday)
        assertEquals(Workout(sunday), workouts.observe(sunday).first())
        assertNull(workouts.observe(monday).first())
    }

    @Test
    fun `nothing starts on a future date, until that day has come`() = onScreen {
        goTo(tuesday)
        state<CalendarState.NoWorkout>(tuesday)

        viewModel.startEmpty()
        runCurrent()
        writes.run { }
        assertNull(workouts.observe(tuesday).first())
        assertNull(workouts.observe(monday).first())

        clock.time = tuesday.atTime(0, 0)
        viewModel.startEmpty()
        state<CalendarState.Logging>(tuesday)
        assertEquals(Workout(tuesday), workouts.observe(tuesday).first())
    }

    @Test
    fun `a chosen date stays when the user is back within 5 minutes`() = onScreen {
        goTo(sunday)

        viewModel.leave()
        clock.time = clock.time.plusMinutes(4)
        viewModel.comeToFront().join()
        state<CalendarState.NoWorkout>(sunday)

        // The time counts again from the last time the user has left
        viewModel.leave()
        clock.time = clock.time.plusMinutes(4)
        viewModel.comeToFront().join()
        state<CalendarState.NoWorkout>(sunday)

        viewModel.leave()
        clock.time = clock.time.plusMinutes(5)
        viewModel.comeToFront().join()
        state<CalendarState.NoWorkout>(monday)
    }

    @Test
    fun `after a longer time, a Workout starts on the date on screen, not on the old one`() =
        onScreen {
            goTo(sunday)
            viewModel.leave()
            clock.time = clock.time.plusMinutes(6)
            viewModel.comeToFront().join()

            viewModel.startEmpty()

            state<CalendarState.Logging>(monday)
            assertNull(workouts.observe(sunday).first())
        }

    @Test
    fun `a chosen date does not stay when the clock was moved back meanwhile`() = onScreen {
        goTo(sunday)
        viewModel.leave()
        clock.time = clock.time.minusMinutes(1)

        viewModel.comeToFront().join()

        state<CalendarState.NoWorkout>(monday)
    }

    @Test
    fun `a chosen date also stays when Android has ended the app for a short time`() = onScreen {
        goTo(sunday)
        viewModel.leave()
        clock.time = clock.time.plusMinutes(4)

        val restarted = newCalendarViewModel(database, writes, clock, saved)
        restarted.comeToFront()

        val state = restarted.state.first(::isOfDate)
        assertEquals(sunday, assertIs<CalendarState.NoWorkout>(state).date)
        restarted.viewModelScope.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun `after a restart, the search is only open on the date it was for`() = onScreen(workout) {
        goTo(sunday)
        viewModel.startEmpty()
        waitForSearch(sunday)

        suspend fun restart(minutesLater: Long, test: suspend (CalendarViewModel) -> Unit) {
            viewModel.leave()
            clock.time = clock.time.plusMinutes(minutesLater)
            val restarted = newCalendarViewModel(database, writes, clock, saved)
            restarted.comeToFront().join()
            test(restarted)
            restarted.viewModelScope.coroutineContext.job.cancelAndJoin()
        }
        suspend fun CalendarViewModel.logging(date: LocalDate) =
            state.first { it is CalendarState.Logging && it.date == date } as CalendarState.Logging

        restart(minutesLater = 4) { assertEquals(true, it.logging(sunday).isAdding) }
        restart(minutesLater = 6) {
            assertEquals(false, it.logging(monday).isAdding)
            it.goTo(sunday).join()
            assertEquals(false, it.logging(sunday).isAdding)
        }
    }

    @Test
    fun `whoever goes back to today sees the new day after midnight`() = onScreen {
        clock.time = monday.atTime(23, 58)
        goTo(sunday)
        viewModel.goToToday().join()
        state<CalendarState.NoWorkout>(monday)

        viewModel.leave()
        clock.time = tuesday.atTime(0, 1)
        viewModel.comeToFront().join()

        assertEquals(tuesday, state<CalendarState.NoWorkout>(tuesday).calendar.today)
    }

    @Test
    fun `today is the new day when the user goes there after midnight`() = onScreen {
        goTo(sunday)
        clock.time = tuesday.atTime(0, 1)

        viewModel.goToToday().join()

        assertEquals(tuesday, state<CalendarState.NoWorkout>(tuesday).calendar.today)
    }

    @Test
    fun `what was typed is saved before another date is shown, and there again on the way back`() =
        onScreen(workout) {
            viewModel.changeValue(set, reps, "8")
            goTo(sunday)

            state<CalendarState.NoWorkout>(sunday)
            val typed = workout.changeValue(set, reps, 8)
            assertEquals(typed, workouts.observe(monday).first())
            goTo(monday)
            val entries = state<CalendarState.Logging>(monday).entries
            assertEquals(typed.entries, entries.map { it.entry })
            assertEquals(listOf(true), entries.map { it.isOpen })
        }

    @Test
    fun `a Workout that cannot be saved stays on screen, and is still saved later`() =
        onScreen(workout) {
            execute(
                "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
            viewModel.changeValue(set, reps, "8")
            goTo(sunday)
            state<CalendarState.Logging>(monday)
            assertEquals(workout, workouts.observe(monday).first())

            execute("DROP TRIGGER refuse")
            goTo(sunday)
            state<CalendarState.NoWorkout>(sunday)
            assertEquals(workout.changeValue(set, reps, 8), workouts.observe(monday).first())
        }

    @Test
    fun `Undo and an open search end with the date they were for`() {
        val done = workout.changeValue(set, reps, 8).tick(set, legPress)
        onScreen(done) {
            viewModel.finish()
            val undo = assertNotNull(viewModel.message.value)
            goTo(sunday)
            assertNull(viewModel.message.value)
            viewModel.undo(undo)

            goTo(monday)
            state<CalendarState.Reading>(monday)
            assertEquals(done.finish(), workouts.observe(monday).first())

            viewModel.edit()
            viewModel.startAdding()
            goTo(sunday)
            state<CalendarState.OfDate>(sunday)
            goTo(monday)
            assertEquals(false, state<CalendarState.Logging>(monday).isAdding)
        }
    }

    @Test
    fun `of two quick steps, the last one counts, also when the first one takes longer`() =
        onScreen {
            val slowDatabase = CompletableDeferred<Unit>()
            launch { writes.run { slowDatabase.await() } }
            runCurrent()

            val first = viewModel.goTo(sunday)
            runCurrent()
            // This one is still on screen, so nothing has to be read for it
            val second = viewModel.goTo(monday)
            runCurrent()
            slowDatabase.complete(Unit)
            joinAll(first, second)

            viewModel.startEmpty()
            state<CalendarState.Logging>(monday)
            assertNull(workouts.observe(sunday).first())
        }

    private suspend fun goTo(date: LocalDate) = viewModel.goTo(date).join()

    private fun isOfDate(state: CalendarState) = state is CalendarState.OfDate

    /** Waits until the [date] is on screen. */
    private suspend inline fun <reified T : CalendarState.OfDate> state(date: LocalDate): T =
        viewModel.state.first { it is T && it.date == date } as T

    /** Waits until the user can choose an Exercise for the [date]. A new Workout is on screen a moment before that. */
    private suspend fun waitForSearch(date: LocalDate) {
        viewModel.state.first { it is CalendarState.Logging && it.date == date && it.isAdding }
    }

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    /** Runs [test] on Monday, with the [workout] if there is one, and ends everything that still uses the database. */
    private fun onScreen(workout: Workout? = null, test: suspend TestScope.() -> Unit) = runTest {
        catalog.save(legPress).getOrThrow()
        workouts.edit(monday) { workout }.getOrThrow()
        val screen = launch { viewModel.state.collect { } }
        try {
            viewModel.comeToFront().join()
            viewModel.state.first(::isOfDate)
            test()
        } finally {
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
