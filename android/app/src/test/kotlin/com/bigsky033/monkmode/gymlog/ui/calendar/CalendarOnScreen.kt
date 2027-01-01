package com.bigsky033.monkmode.gymlog.ui.calendar

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.InMemorySettings
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.SettingsStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

/** The Calendar tab with a database of its own, so that a test can start in the middle of a Workout. */
class CalendarOnScreen(
    private val app: AndroidComposeTestRule<*, out ComponentActivity>,
    private vararg val exercises: Exercise
) {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, clock)
    private val routines = RoutineStore(database, writes)
    private val settings = SettingsStore(InMemorySettings(), writes)
    val today: LocalDate = LocalDate.now(clock)

    /** What Android keeps when it ends the app: of the ViewModel, and of the screen. */
    private val savedState = SavedStateHandle()
    private var savedScreen = SaveableStateRegistry(restoredValues = null) { true }

    lateinit var viewModel: CalendarViewModel
        private set

    /** Shows [entries] in the Workout of today. The [others] are on other dates. */
    fun show(vararg entries: WorkoutEntry, others: List<Workout> = emptyList()) {
        runBlocking {
            exercises.forEach { catalog.save(it).getOrThrow() }
            // Yesterday. Otherwise one of them could be the Workout that is still going on.
            val now = clock.time
            clock.time = now.minusDays(1)
            others.forEach { workout -> workouts.edit(workout.date) { workout }.getOrThrow() }
            clock.time = now
            workouts.edit(today) { Workout(today, entries.toList()) }.getOrThrow()
        }
        start()
    }

    private fun start() {
        viewModel = newCalendarViewModel(database, writes, clock, savedState, settings)
        showAgain()
        app.waitUntil(WAIT_LIMIT) {
            // Only this lets the screen go on
            app.waitForIdle()
            viewModel.state.value !is CalendarState.Loading
        }
    }

    /** The user leaves the app and Android ends it. They come back after this many [minutes]. */
    fun endAndRestart(minutes: Long) {
        app.runOnIdle {
            viewModel.leave()
            savedScreen = SaveableStateRegistry(savedScreen.performSave()) { true }
            app.activity.setContent { }
        }
        app.waitForIdle()
        viewModel.viewModelScope.cancel()
        clock.time = clock.time.plusMinutes(minutes)
        start()
    }

    /** Lets the clock and everything that waits on the main thread go on together, one second after the other. */
    fun pass(seconds: Int) = repeat(seconds) {
        app.waitForIdle()
        clock.time = clock.time.plusSeconds(1)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }

    /** Builds the screen anew, as Android does when the phone is turned. */
    fun showAgain(theme: @Composable (@Composable () -> Unit) -> Unit = { it() }) =
        app.runOnUiThread {
            app.activity.setContent {
                CompositionLocalProvider(LocalSaveableStateRegistry provides savedScreen) {
                    theme { CalendarScreen(onHistory = {}, viewModel) }
                }
            }
        }

    /** Shows another [date], also when a menu is open. */
    fun goTo(date: LocalDate) {
        app.runOnIdle { viewModel.goTo(date) }
        app.waitUntil(WAIT_LIMIT) {
            app.waitForIdle()
            (viewModel.state.value as CalendarState.OfDate).date == date
        }
    }

    /** As if the user had created the [routine] in the other tab. */
    fun add(routine: Routine) = runBlocking { routines.add(routine).getOrThrow() }

    /** The Workout of a [date], as soon as everything is saved. */
    fun saved(date: LocalDate = today): Workout {
        app.waitForIdle()
        return runBlocking {
            writes.run { }
            checkNotNull(workouts.observe(date).first())
        }
    }

    val savedSets: List<WorkoutSet> get() = saved().entries.flatMap { it.sets }
}
