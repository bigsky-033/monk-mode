package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.addSet
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.exercises.ExerciseScreen
import com.bigsky033.monkmode.gymlog.ui.exercises.ExerciseViewModel
import java.time.LocalDate
import kotlin.test.Test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * On a slow start, the user goes to the page of an Exercise before the Calendar can say that it has finished a Forgotten
 * Workout. It says so when they come back, and the Exercise can have changed until then.
 */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "en-w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class LeaveBeforeMessageTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val monday = LocalDate.of(2027, 1, 4)
    private val clock = TestClock(monday.atTime(18, 0))
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)
    private val airSquat = newExercise("Air squat", ExerciseType.Reps, WeightUnit.Kg)

    /** Two Sets, and only the first one has a tick. */
    private val forgotten = Workout(monday).add(airSquat).let {
        val entry = it.entries.single()
        val set = entry.sets.single().id
        it.changeValue(set, airSquat.columns.single(), 25).addSet(entry.id).tick(set, airSquat)
    }

    private var isOnCalendar by mutableStateOf(true)

    @Test
    fun `Undo brings all Sets back, also when their Exercise got a weight in between`() {
        val database = CompletableDeferred<Unit>()
        openCalendar(slowDatabase = database)

        app.runOnIdle { isOnCalendar = false }
        app.waitForIdle()
        database.complete(Unit)
        waitUntilSaved(forgotten.finish())
        tap(hasText(text(R.string.exercise_type_weight_and_reps)))
        tap(hasText("lb"))
        tap(hasText(text(R.string.exercise_change)))
        waitUntilSaved(forgotten.finish().inLb())

        app.runOnIdle { isOnCalendar = true }
        waitFor(hasText(text(R.string.forgotten_finished)))
        tap(hasText(text(R.string.undo)))

        waitUntilSaved(forgotten.inLb())
        tap(app.activity.isDay(monday))
        waitFor(hasSetTextAction() and hasText(text(R.string.logging_reps_of_set, 2)))
    }

    /** On Tuesday, with a [slowDatabase] that does nothing before the test completes it. */
    private fun openCalendar(slowDatabase: CompletableDeferred<Unit>) {
        runBlocking {
            catalog.save(airSquat).getOrThrow()
            workouts.edit(monday) { forgotten }.getOrThrow()
        }
        clock.time = monday.plusDays(1).atTime(10, 0)
        CoroutineScope(Dispatchers.Default).launch(start = CoroutineStart.UNDISPATCHED) {
            writes.run { slowDatabase.await() }
        }
        val calendar = newCalendarViewModel(database, writes, clock)
        val page = ExerciseViewModel(airSquat.id, SavedStateHandle(), catalog)
        app.runOnUiThread {
            app.activity.setContent {
                if (isOnCalendar) {
                    CalendarScreen(onHistory = {}, calendar)
                } else {
                    ExerciseScreen(airSquat.id, onHistory = {}, onMerged = {}, onBack = {}, page)
                }
            }
        }
        app.waitForIdle()
    }

    private fun Workout.inLb() = copy(
        entries = entries.map { entry ->
            val sets = entry.sets.map { set ->
                set.copy(values = set.values.map { it.copy(unit = WeightUnit.Lb) })
            }
            entry.copy(sets = sets)
        }
    )

    private fun waitUntilSaved(workout: Workout) = app.waitUntil(WAIT_LIMIT) {
        // Otherwise the ViewModel would not go on
        app.waitForIdle()
        runBlocking { workouts.observe(monday).first() } == workout
    }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
