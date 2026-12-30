package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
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
import kotlin.test.assertNotNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
    private val viewModel by lazy { CalendarViewModel(saved, workouts, catalog, clock) }

    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.minusDays(1)
    private val plank = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)

    private fun ticked(date: LocalDate) = Workout(date).add(plank).let {
        val set = it.entries.single().sets.single().id
        it.changeValue(set, plank.columns.single(), 60).tick(set, plank)
    }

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
        onScreen(Workout(sunday).add(plank), ticked(sunday.minusDays(1)).finish()) {
            waitFor { it.selected == sunday && it.dots == listOf(sunday.minusDays(1), sunday) }

            viewModel.leave()
            clock.time = clock.time.plusHours(5)
            viewModel.comeToFront().join()

            waitFor { it.selected == monday && it.dots == listOf(sunday.minusDays(1)) }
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

    private suspend fun goTo(date: LocalDate) = viewModel.goTo(date).join()

    private suspend fun waitFor(isTrue: (CalendarDays) -> Boolean): CalendarDays =
        viewModel.calendar.filterNotNull().first(isTrue)

    private val CalendarDays.selected get() = datesThat { it.isSelected }.singleOrNull()

    private val CalendarDays.dots get() = datesThat { it.hasWorkout }

    private fun CalendarDays.datesThat(match: (CalendarDay) -> Boolean) =
        weeks.flatten().filter(match).map { it.date }

    /** Runs [test] with these Workouts, on the date that the app opens on. */
    private fun onScreen(vararg existing: Workout, test: suspend TestScope.() -> Unit) = runTest {
        catalog.save(plank).getOrThrow()
        existing.forEach { workout -> workouts.edit(workout.date) { workout }.getOrThrow() }
        val screen = launch { viewModel.calendar.collect { } }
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
