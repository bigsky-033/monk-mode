package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Shows only the page, with a database that already has a Workout. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class ExercisePageTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())

    @Test
    fun `asks before it changes a used Exercise from reps only to weight and reps`() {
        val pullUp = newExercise("Pull-up", ExerciseType.Reps, WeightUnit.Kg)
        showUsed(pullUp)

        tap(text(R.string.exercise_type_weight_and_reps))
        tap(text(R.string.cancel))
        app.waitUntilDoesNotExist(hasText(text(R.string.cancel)), WAIT_LIMIT)
        assertEquals(pullUp, saved())
        app.onNodeWithText(text(R.string.exercise_type_reps)).assertIsSelected()

        tap(text(R.string.exercise_type_weight_and_reps))
        tap("lb")
        tap(text(R.string.exercise_change))

        app.waitUntilDoesNotExist(hasText(text(R.string.exercise_type_reps)), WAIT_LIMIT)
        app.waitUntilExactlyOneExists(hasText("lb") and isSelected(), WAIT_LIMIT)
        assertEquals(listOf(Part(ExerciseType.WeightAndReps, WeightUnit.Lb)), saved().parts)
    }

    private fun showUsed(exercise: Exercise) {
        val monday = LocalDate.of(2027, 1, 4)
        runBlocking {
            catalog.save(exercise).getOrThrow()
            workouts.edit(monday) { Workout(monday).add(exercise) }.getOrThrow()
        }
        val viewModel = ExerciseViewModel(exercise.id, SavedStateHandle(), catalog)
        app.runOnUiThread {
            app.activity.setContent { ExerciseScreen(exercise.id, onBack = {}, viewModel) }
        }
    }

    private fun saved() = runBlocking {
        writes.run { }
        catalog.observeAll().first().single()
    }

    private fun tap(text: String) {
        app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)
        app.onNodeWithText(text).performClick()
    }

    private fun text(@StringRes id: Int) = app.activity.getString(id)
}
