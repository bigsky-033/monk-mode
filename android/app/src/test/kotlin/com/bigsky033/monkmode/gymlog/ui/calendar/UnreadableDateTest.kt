package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.RefusingDriver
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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

/** The Workout of a date cannot be read. That must never look as if there was none. */
@OptIn(ExperimentalCoroutinesApi::class)
class UnreadableDateTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val driver = RefusingDriver()
    private val database = inMemoryDatabase(driver = driver)
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val saved = SavedStateHandle()
    private val viewModel by lazy { newCalendarViewModel(database, writes, clock, saved) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.minusDays(1)
    private val airSquat = newExercise("Air squat", ExerciseType.WeightAndReps, WeightUnit.Lb)
    private val workout = airSquatsOn(sunday)

    private fun airSquatsOn(date: LocalDate) = Workout(date).add(airSquat).let {
        val set = it.entries.single().sets.single().id
        it.changeValue(set, airSquat.columns.last(), 8).tick(set, airSquat)
    }

    private val isCurrentDate = { sql: String, _: Collection<String> -> "MAX(date)" in sql }
    private val nothing = { _: String, _: Collection<String> -> false }

    private fun workoutOf(date: LocalDate) = { sql: String, asksFor: Collection<String> ->
        sql == "SELECT * FROM workout WHERE date = ?" && "$date" in asksFor
    }

    @AfterTest
    fun close() = database.close()

    @Test
    fun `the date on screen stays, with a message, until the other one can be read`() = onSunday {
        viewModel.comeToFront().join()
        viewModel.state.first { it is CalendarState.NoWorkout }
        // It was forgotten
        viewModel.closeMessage(assertNotNull(viewModel.message.value))

        driver.refuses = workoutOf(sunday)
        viewModel.goTo(sunday).join()
        driver.refuses = nothing
        runCurrent()
        assertEquals(monday, assertNotNull(viewModel.state.value as? CalendarState.OfDate).date)
        val message = assertNotNull(viewModel.message.value)
        assertEquals(R.string.log_not_read, message.text)
        viewModel.closeMessage(message)
        assertNull(viewModel.message.value)

        viewModel.goTo(sunday).join()
        val state = viewModel.state.first { it is CalendarState.Reading }
        assertEquals(workout.entries, (state as CalendarState.Reading).entries.map { it.entry })
    }

    @Test
    fun `at the start, the message stays until the user is back and a date can be read`() =
        onSunday {
            listOf(isCurrentDate, workoutOf(monday)).forEach { refused ->
                driver.refuses = refused
                viewModel.comeToFront().join()
                runCurrent()

                assertEquals(CalendarState.Loading, viewModel.state.value)
                val message = assertNotNull(viewModel.message.value)
                assertEquals(R.string.log_not_read, message.text)
                viewModel.closeMessage(message)
                assertEquals(message, viewModel.message.value)
                viewModel.leave()
            }

            driver.refuses = nothing
            viewModel.comeToFront().join()
            viewModel.state.first { it is CalendarState.NoWorkout }
            assertEquals(R.string.forgotten_finished, viewModel.message.value?.text)
        }

    /** Android has ended the app while the user was looking at that date. */
    @Test
    fun `a Workout that is not on screen for this reason is not finished as a forgotten one`() =
        onSunday {
            saved["chosenDate"] = sunday
            saved["leftAt"] = clock.millis()
            driver.refuses = workoutOf(sunday)
            viewModel.comeToFront().join()
            assertEquals(workout, saved())

            viewModel.leave()
            driver.refuses = nothing
            viewModel.comeToFront().join()
            viewModel.state.first { it is CalendarState.Logging && it.date == sunday }
            assertEquals(workout, saved())
            assertNull(viewModel.message.value)
        }

    /** A back gesture on another screen shows this one below, and then the user stays there. */
    @Test
    fun `the message goes as soon as there is a date on screen`() = onSunday {
        saved["chosenDate"] = sunday
        saved["leftAt"] = clock.millis()
        driver.refuses = workoutOf(sunday)
        viewModel.comeInSight()
        viewModel.message.first { it?.text == R.string.log_not_read }

        viewModel.goOutOfSight()
        driver.refuses = nothing
        viewModel.comeInSight()
        viewModel.state.first { it is CalendarState.Logging }
        assertNull(viewModel.message.value)
    }

    /** The date on screen has to stay, for one reason after the other. */
    private val reasons = listOf(
        isCurrentDate,
        workoutOf(monday),
        { sql: String, _: Collection<String> -> "INTO `workout` " in sql }
    )

    @Test
    fun `a date that had to stay does not count as just chosen`() = onSunday {
        val lastMonday = monday.minusWeeks(1)
        workouts.edit(lastMonday) { airSquatsOn(lastMonday) }.getOrThrow()
        reasons.forEachIndexed { number, refused ->
            viewModel.comeToFront().join()
            viewModel.goTo(lastMonday).join()
            viewModel.state.first { it is CalendarState.OfDate && it.date == lastMonday }
            viewModel.edit()
            driver.refuses = refused
            viewModel.changeNote(lastMonday, "$number")
            viewModel.leave()
            clock.time = clock.time.plusHours(1)
            viewModel.comeToFront().join()
            runCurrent()
            assertEquals(lastMonday, (viewModel.state.value as CalendarState.OfDate).date)

            viewModel.leave()
            driver.refuses = nothing
            clock.time = clock.time.plusMinutes(1)
            viewModel.comeToFront().join()
            viewModel.state.first { it is CalendarState.NoWorkout && it.date == monday }
            viewModel.leave()
        }
    }

    /** Otherwise nothing says that the user would log on the day before. */
    @Test
    fun `a date that had to stay is not today after midnight`() = onSunday {
        reasons.forEachIndexed { number, refused ->
            clock.time = sunday.atTime(19, 0)
            viewModel.comeToFront().join()
            viewModel.state.first { it is CalendarState.Logging && it.calendar.today == sunday }
            driver.refuses = refused
            viewModel.changeNote(sunday, "$number")
            viewModel.leave()
            clock.time = monday.atTime(18, 0)
            viewModel.comeToFront().join()

            viewModel.state.first { it is CalendarState.Logging && it.calendar.today == monday }
            assertEquals(sunday, (viewModel.state.value as CalendarState.OfDate).date)
            driver.refuses = nothing
            viewModel.leave()
        }
    }

    @Test
    fun `when midnight passes and today cannot be read, the screen knows it`() = onSunday {
        clock.time = sunday.atTime(23, 59)
        viewModel.comeToFront().join()
        viewModel.state.first { it is CalendarState.Logging && it.calendar.today == sunday }
        clock.time = monday.atTime(0, 1)
        driver.refuses = workoutOf(monday)
        viewModel.goToToday().join()
        viewModel.state.first { it is CalendarState.Logging && it.calendar.today == monday }
    }

    private suspend fun saved(): Workout? {
        writes.run { }
        driver.refuses = nothing
        return workouts.observe(sunday).first()
    }

    /** Runs [test] on the day after the [workout], which is still in progress. */
    private fun onSunday(test: suspend TestScope.() -> Unit) = runTest {
        CatalogStore(database, writes).save(airSquat).getOrThrow()
        clock.time = sunday.atTime(18, 0)
        workouts.edit(sunday) { workout }.getOrThrow()
        clock.time = monday.atTime(18, 0)
        val screen = launch { viewModel.state.collect { } }
        try {
            test()
        } finally {
            driver.refuses = nothing
            screen.cancel()
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
