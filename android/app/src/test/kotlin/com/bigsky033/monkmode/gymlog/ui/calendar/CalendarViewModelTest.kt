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
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.MainDispatcherRule
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule

class CalendarViewModelTest {
    // Only one thread, like the main thread of the app
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val database = inMemoryDatabase()
    private val clock = TestClock()
    private val writes = WriteQueue()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)

    // Lazy, because the main thread is only there when the test runs
    private val viewModel by lazy {
        CalendarViewModel(SavedStateHandle(), workouts, catalog, clock)
    }

    private val monday = LocalDate.of(2027, 1, 4)
    private val tuesday = monday.plusDays(1)

    @AfterTest
    fun close() = database.close()

    @Test
    fun `starts a Workout on today`() = onMain {
        clock.time = monday.atTime(18, 0)
        viewModel.comeToFront()
        viewModel.state.first { it == CalendarState.NoWorkout(monday) }

        viewModel.startEmpty()

        viewModel.state.first { it is CalendarState.Logging && it.date == monday }
        assertEquals(Workout(monday), workouts.observe(monday).first())
    }

    @Test
    fun `starts on the new date when midnight has passed on the open screen`() = onMain {
        clock.time = monday.atTime(23, 59)
        viewModel.comeToFront()
        viewModel.state.first { it == CalendarState.NoWorkout(monday) }

        clock.time = tuesday.atTime(0, 1)
        viewModel.startEmpty()

        viewModel.state.first { it is CalendarState.Logging && it.date == tuesday }
        assertNull(workouts.observe(monday).first())
    }

    @Test
    fun `starting never replaces a Workout that is there already`() = onMain {
        val plank = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)
        catalog.save(plank)
        clock.time = monday.atTime(18, 0)
        viewModel.comeToFront()
        viewModel.state.first { it == CalendarState.NoWorkout(monday) }

        val workout = Workout(monday).add(plank)
        workouts.edit(monday) { workout }
        // The screen does not know of it yet
        viewModel.startEmpty()

        viewModel.state.first { it is CalendarState.Logging && it.date == monday }
        writes.run { }
        assertEquals(workout, workouts.observe(monday).first())
    }

    @Test
    fun `a Workout stays on the date it started on, also when the app comes to the front`() =
        onMain {
            clock.time = monday.atTime(23, 30)
            viewModel.comeToFront()
            viewModel.state.first { it == CalendarState.NoWorkout(monday) }
            viewModel.startEmpty()
            viewModel.state.first { it is CalendarState.Logging && it.date == monday }

            clock.time = tuesday.atTime(0, 30)
            viewModel.comeToFront().join()
            assertEquals(monday, (viewModel.state.value as CalendarState.Logging).date)

            clock.time = tuesday.atTime(8, 0)
            viewModel.comeToFront()
            viewModel.state.first { it == CalendarState.NoWorkout(tuesday) }
        }

    /** Ends everything that still uses the database, because closing it meanwhile stops the whole test run. */
    private fun onMain(test: suspend TestScope.() -> Unit) = runTest {
        try {
            test()
        } finally {
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            writes.run { }
        }
    }
}
