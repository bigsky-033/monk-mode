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
import java.time.YearMonth
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** Which month or week the calendar shows, and which of its dates have a dot. */
@OptIn(ExperimentalCoroutinesApi::class)
class ShownCalendarTest {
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
    private val january = YearMonth.of(2027, 1)
    private val december = YearMonth.of(2026, 12)
    private val plank = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)

    private fun ticked(date: LocalDate) = Workout(date).add(plank).let {
        val set = it.entries.single().sets.single().id
        it.changeValue(set, plank.columns.single(), 60).tick(set, plank)
    }

    /** With the numbers of last time, but without a tick. */
    private fun filledIn(date: LocalDate) =
        Workout(date).add(plank, earlier = ticked(date.minusDays(7)).entries)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `shows the week while the Workout is in progress, and otherwise the month`() =
        onScreen(ticked(monday), ticked(sunday).finish()) {
            waitFor { !it.isMonth && it.selected == monday }

            viewModel.finish()
            waitFor { it.isMonth }
            viewModel.undo(assertNotNull(viewModel.message.value))
            waitFor { !it.isMonth }

            goTo(sunday)
            waitFor { it.isMonth && it.selected == sunday }
            viewModel.edit()
            waitFor { !it.isMonth && it.selected == sunday }
        }

    @Test
    fun `a dot comes and goes together with the Workout`() = onScreen {
        waitFor { it.dots.isEmpty() }
        viewModel.startEmpty()
        // The dot can be there a moment before the Workout
        waitFor { it.dots == listOf(monday) && !it.isMonth }

        viewModel.delete(monday)
        waitFor { it.dots.isEmpty() }
        viewModel.undo(assertNotNull(viewModel.message.value))
        waitFor { it.dots == listOf(monday) }
    }

    @Test
    fun `a dot stays when the Workout is finished, and goes when it was forgotten without ticks`() =
        onScreen(filledIn(sunday), ticked(sunday.minusDays(1)).finish()) {
            waitFor { it.selected == sunday && it.dots == listOf(sunday.minusDays(1), sunday) }

            viewModel.leave()
            clock.time = clock.time.plusHours(5)
            viewModel.comeToFront().join()

            waitFor { it.selected == monday && it.dots == listOf(sunday.minusDays(1)) }
        }

    @Test
    fun `the calendar and the Workout below it change at once, with nothing in between`() =
        onScreen(ticked(sunday).finish(), ticked(sunday.minusWeeks(1))) {
            val shown = mutableListOf<String>()
            // Unconfined, so that it sees every state, also one that is only there for a moment
            val watching = launch(Dispatchers.Unconfined) {
                viewModel.state.filterIsInstance<CalendarState.OfDate>().collect {
                    assertEquals(it.date, it.calendar.selected ?: it.date)
                    val name = it::class.simpleName
                    val view = if (it.calendar.isMonth) "month" else "week"
                    val state = "$name of ${it.date} below the $view of ${it.calendar.month}"
                    if (state != shown.lastOrNull()) shown += state
                }
            }

            waitFor { it.selected == monday }
            goTo(sunday)
            waitFor { it.selected == sunday }
            viewModel.turnCalendar(-1)
            waitFor { it.month == december }
            goTo(sunday.minusWeeks(1))
            waitFor { !it.isMonth }
            viewModel.finish()
            waitFor { it.isMonth }
            viewModel.turnCalendar(5)
            waitFor { it.month == december.plusMonths(5) }
            viewModel.goToToday().join()
            waitFor { it.selected == monday }
            watching.cancel()

            assertEquals(
                listOf(
                    "NoWorkout of 2027-01-04 below the month of 2027-01",
                    "Reading of 2027-01-03 below the month of 2027-01",
                    "Reading of 2027-01-03 below the month of 2026-12",
                    "Logging of 2026-12-27 below the week of 2026-12",
                    "Reading of 2026-12-27 below the month of 2026-12",
                    "Reading of 2026-12-27 below the month of 2027-05",
                    "NoWorkout of 2027-01-04 below the month of 2027-01"
                ),
                shown
            )
        }

    @Test
    fun `today moves on when the user is back on another day`() = onScreen {
        assertEquals(listOf(monday), waitFor { it.selected == monday }.datesThat { it.isToday })
        viewModel.leave()
        clock.time = clock.time.plusDays(1)
        viewModel.comeToFront().join()

        val calendar = waitFor { it.selected == monday.plusDays(1) }
        assertEquals(listOf(monday.plusDays(1)), calendar.datesThat { it.isToday })
    }

    @Test
    fun `the view that the user has chosen stays from date to date, until Today`() =
        onScreen(ticked(monday), ticked(sunday).finish()) {
            waitFor { !it.isMonth }
            viewModel.switchCalendar()
            waitFor { it.isMonth }
            goTo(sunday)
            viewModel.switchCalendar()
            waitFor { !it.isMonth && it.selected == sunday }
            goTo(sunday.minusDays(1))
            waitFor { !it.isMonth && it.selected == sunday.minusDays(1) }
            goTo(monday)
            viewModel.switchCalendar()
            waitFor { it.isMonth && it.selected == monday }

            viewModel.goToToday().join()
            waitFor { !it.isMonth && it.selected == monday }
        }

    @Test
    fun `the view follows the Workout again when that starts, is finished or is edited`() =
        onScreen(ticked(sunday).finish()) {
            waitFor { it.isMonth }
            // Twice, so that the month is the choice of the user
            repeat(2) { viewModel.switchCalendar() }
            viewModel.startEmpty()
            waitFor { !it.isMonth }

            goTo(sunday)
            repeat(2) { viewModel.switchCalendar() }
            viewModel.edit()
            waitFor { !it.isMonth && it.selected == sunday }

            repeat(2) { viewModel.switchCalendar() }
            viewModel.finish()
            waitFor { it.isMonth }
        }

    @Test
    fun `looking at other months selects no date`() = onScreen {
        viewModel.turnCalendar(-1)
        waitFor { it.month == december && it.selected == null && it.offersToday }
        // Two quick taps
        repeat(2) { viewModel.turnCalendar(1) }
        waitFor { it.month == december.plusMonths(2) }

        assertEquals(monday, assertIs<CalendarState.NoWorkout>(viewModel.state.value).date)
        assertNull(workouts.observe(monday).first())
    }

    @Test
    fun `comes back from another month when a date is selected, or the view switched`() = onScreen {
        viewModel.turnCalendar(-3)
        goTo(LocalDate.of(2026, 10, 8))
        waitFor { it.month == december.minusMonths(2) }

        // The selected date itself, which another month can show at its edge
        viewModel.turnCalendar(1)
        goTo(LocalDate.of(2026, 10, 8))
        waitFor { it.month == december.minusMonths(2) && it.isMonth }

        viewModel.turnCalendar(1)
        viewModel.switchCalendar()
        waitFor { it.month == december.minusMonths(2) && !it.isMonth }
        viewModel.switchCalendar()
        waitFor { it.month == december.minusMonths(2) && it.isMonth }

        viewModel.turnCalendar(1)
        viewModel.goToToday().join()
        waitFor { it.month == january && it.selected == monday && !it.offersToday }
    }

    @Test
    fun `in the week view, a page leads to the same weekday, and the week stays`() =
        onScreen(ticked(monday), ticked(monday.minusWeeks(1)).finish()) {
            viewModel.turnCalendar(-1)
            waitFor { !it.isMonth && it.selected == monday.minusWeeks(1) && it.month == december }

            // Two quick taps
            repeat(2) { viewModel.turnCalendar(-1) }
            waitFor { !it.isMonth && it.selected == monday.minusWeeks(3) }
            viewModel.turnCalendar(3)
            waitFor { !it.isMonth && it.selected == monday }
        }

    @Test
    fun `goes from Workout to Workout, and stays at the first and the last one`() {
        val dates = listOf(8L, 5L, 1L).map(sunday::minusDays)
        onScreen(*dates.map { ticked(it).finish() }.toTypedArray()) {
            waitFor { it.selected == monday && it.nextWorkout == null }
            // Two quick taps, although the first date is not on screen yet
            repeat(2) { viewModel.goToPreviousWorkout() }
            waitFor { it.selected == dates[1] }
            repeat(3) { viewModel.goToPreviousWorkout() }
            waitFor { it.selected == dates[0] && it.previousWorkout == null }

            repeat(2) { viewModel.goToNextWorkout() }
            waitFor { it.selected == dates[2] }
            viewModel.goToNextWorkout()
            runCurrent()
            writes.run { }
            assertEquals(dates[2], waitFor { true }.selected)
        }
    }

    @Test
    fun `a slow move does not take back what the user does meanwhile`() =
        onScreen(ticked(sunday), ticked(sunday.minusDays(1)).finish()) {
            goTo(monday)
            assertShows(monday, "month of 2027-01")
            slowly {
                val move = viewModel.goTo(sunday)
                viewModel.turnCalendar(-1)
                move
            }
            // Although a Workout in progress shows the week by itself
            assertShows(sunday, "month of 2026-12")

            slowly {
                val move = viewModel.goToToday()
                // It counts from the month of today
                viewModel.turnCalendar(2)
                viewModel.turnCalendar(-1)
                move
            }
            assertShows(monday, "month of 2027-02")

            slowly {
                val move = viewModel.goTo(sunday.minusDays(1))
                viewModel.switchCalendar()
                move
            }
            assertShows(sunday.minusDays(1), "week of 2027-01")
        }

    @Test
    fun `a slow move changes what the calendar showed before`() = onScreen(ticked(sunday)) {
        goTo(monday)
        assertShows(monday, "month of 2027-01")
        viewModel.turnCalendar(-1)
        slowly { viewModel.goTo(monday) }
        assertShows(monday, "month of 2027-01")

        viewModel.switchCalendar()
        slowly { viewModel.goToToday() }
        assertShows(monday, "month of 2027-01")

        goTo(sunday)
        assertShows(sunday, "week of 2027-01")
        slowly {
            viewModel.turnCalendar(-1)
            // Before the other week was there. It stays the week, although there is no Workout.
            viewModel.goTo(monday.plusDays(2))
        }
        assertShows(monday.plusDays(2), "week of 2027-01")
    }

    @Test
    fun `whatever the user does with the calendar saves what could not be saved before`() =
        onScreen(ticked(monday)) {
            val actions = listOf<() -> Unit>(
                { viewModel.switchCalendar() },
                // Now it is the month view, which selects no date
                { viewModel.turnCalendar(-1) },
                // There is none
                { viewModel.goToNextWorkout() }
            )
            actions.forEachIndexed { index, action ->
                refuseWorkouts()
                viewModel.changeNote(monday, "$index")
                allowWorkouts()
                assertNotEquals("$index", workouts.observe(monday).first()?.note)

                action()
                writes.run { }
                assertEquals("$index", workouts.observe(monday).first()?.note)
            }
        }

    @Test
    fun `nothing in the calendar moves while the Workout on screen cannot be saved`() =
        onScreen(ticked(monday)) {
            refuseWorkouts()
            viewModel.changeNote(monday, "출장지 헬스장")
            viewModel.switchCalendar()
            viewModel.turnCalendar(-1)
            val before = waitFor { it.month == december }

            goTo(sunday)
            viewModel.goToToday().join()
            // Today is on screen already, but its Workout is still not saved
            assertEquals(before, waitFor { true })
            viewModel.switchCalendar()
            viewModel.turnCalendar(-1)
            runCurrent()
            writes.run { }
            assertEquals(monday, waitFor { !it.isMonth }.selected)

            allowWorkouts()
            goTo(sunday)
            waitFor { it.selected == sunday }
        }

    @Test
    fun `after a move that was not possible, the next one starts at the date on screen`() {
        val dates = listOf(sunday.minusDays(9), sunday.minusDays(2), monday)
        onScreen(*dates.map { ticked(it) }.toTypedArray()) {
            goTo(monday)
            waitFor { it.selected == monday }
            refuseWorkouts()
            viewModel.changeNote(monday, "x")
            goTo(dates[1])
            allowWorkouts()
            assertEquals(monday, waitFor { true }.selected)

            viewModel.goToPreviousWorkout()
            waitFor { it.selected != monday }
            assertEquals(dates[1], waitFor { true }.selected)
        }
    }

    @Test
    fun `a tap on the date that is selected already keeps Undo`() = onScreen(ticked(monday)) {
        viewModel.finish()
        val undo = assertNotNull(viewModel.message.value)

        goTo(monday)
        assertEquals(undo, viewModel.message.value)
        goTo(sunday)
        assertNull(viewModel.message.value)
    }

    @Test
    fun `the view and the month are there again after a restart, but only for a short time`() =
        onScreen(ticked(monday)) {
            viewModel.switchCalendar()
            viewModel.turnCalendar(-1)
            waitFor { it.isMonth && it.month == december }

            restart(minutesLater = 4) {
                val calendar = it.calendars.first()
                assertEquals(december to true, calendar.month to calendar.isMonth)
            }
            restart(minutesLater = 5) {
                val calendar = it.calendars.first()
                assertEquals(january to false, calendar.month to calendar.isMonth)
            }
        }

    @Test
    fun `the month of the date is back when the user comes back after 5 minutes`() = onScreen {
        listOf(4L to december, 5L to january).forEach { (minutes, month) ->
            viewModel.goToToday().join()
            viewModel.turnCalendar(-1)
            waitFor { it.month == december }
            viewModel.leave()
            clock.time = clock.time.plusMinutes(minutes)

            viewModel.comeToFront().join()
            runCurrent()
            assertEquals(month, waitFor { true }.month)
        }
    }

    private suspend fun restart(minutesLater: Long, test: suspend (CalendarViewModel) -> Unit) {
        viewModel.leave()
        clock.time = clock.time.plusMinutes(minutesLater)
        val restarted = newCalendarViewModel(database, writes, clock, saved)
        restarted.comeToFront().join()
        test(restarted)
        restarted.viewModelScope.coroutineContext.job.cancelAndJoin()
    }

    /** Reading a Backup holds up every change of the date, until the [actions] are done. */
    private suspend fun TestScope.slowly(actions: () -> Job) {
        val before = state().date
        val isRead = CompletableDeferred<Unit>()
        val backup = launch { writes.read { isRead.await() } }
        runCurrent()
        val move = actions()
        runCurrent()
        val meanwhile = state().date
        isRead.complete(Unit)
        backup.join()
        move.join()
        assertEquals(before, meanwhile)
    }

    @Test
    fun `a change during the last save does not keep the user from another date`() =
        onScreen(ticked(monday)) {
            var hold = holdWrites()
            val move = viewModel.goTo(sunday)
            // Each save ends only after a newer change, whenever the app begins with the last one
            repeat(20) {
                val next = holdWrites()
                viewModel.changeNote(monday, "$it")
                hold.mayEnd.complete(Unit)
                next.hasBegun.await()
                runCurrent()
                hold = next
            }
            hold.mayEnd.complete(Unit)
            move.join()

            assertShows(sunday, "month of $january")
            assertEquals("19", workouts.observe(monday).first()?.note)
        }

    private class Hold {
        val hasBegun = CompletableDeferred<Unit>()
        val mayEnd = CompletableDeferred<Unit>()
    }

    /** All later writes wait for the end of this one. */
    private fun TestScope.holdWrites() = Hold().also {
        launch(start = CoroutineStart.UNDISPATCHED) {
            writes.run {
                it.hasBegun.complete(Unit)
                it.mayEnd.await()
            }
        }
    }

    private suspend fun assertShows(date: LocalDate, calendar: String) {
        val state = viewModel.state.filterIsInstance<CalendarState.OfDate>().first {
            it.date == date
        }
        val view = if (state.calendar.isMonth) "month" else "week"
        assertEquals(calendar, "$view of ${state.calendar.month}")
    }

    private suspend fun state() = viewModel.state.filterIsInstance<CalendarState.OfDate>().first()

    private suspend fun refuseWorkouts() = execute(
        "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
            "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
    )

    private suspend fun allowWorkouts() = execute("DROP TRIGGER refuse")

    private suspend fun execute(sql: String) {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    private suspend fun goTo(date: LocalDate) = viewModel.goTo(date).join()

    private suspend fun waitFor(isTrue: (CalendarDays) -> Boolean): CalendarDays =
        viewModel.calendars.first(isTrue)

    private val CalendarViewModel.calendars: Flow<CalendarDays>
        get() = state.filterIsInstance<CalendarState.OfDate>().map { it.calendar }

    private val CalendarDays.selected get() = datesThat { it.isSelected }.singleOrNull()

    private val CalendarDays.dots get() = datesThat { it.hasWorkout }

    private fun CalendarDays.datesThat(match: (CalendarDay) -> Boolean) =
        weeks.flatten().filter(match).map { it.date }

    /** Runs [test] with these Workouts, on the date that the app opens on. */
    private fun onScreen(vararg existing: Workout, test: suspend TestScope.() -> Unit) = runTest {
        catalog.save(plank).getOrThrow()
        existing.forEach { workout -> workouts.edit(workout.date) { workout }.getOrThrow() }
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
