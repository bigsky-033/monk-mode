package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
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
    fun `asks before it changes a used Exercise from reps only to weight and reps`() =
        assertAsks("Pull-up", ExerciseType.Reps, ExerciseType.WeightAndReps)

    @Test
    fun `asks before it changes a used Exercise from time to weight and time`() =
        assertAsks("Plank", ExerciseType.Time, ExerciseType.WeightAndTime)

    private fun assertAsks(name: String, type: ExerciseType, withWeight: ExerciseType) {
        val exercise = newExercise(name, type, WeightUnit.Kg)
        showUsed(exercise)

        tap(text(withWeight.label))
        tap(text(R.string.cancel))
        app.waitUntilDoesNotExist(hasText(text(R.string.cancel)), WAIT_LIMIT)
        assertEquals(exercise, saved())
        app.onNodeWithText(text(type.label)).assertIsSelected()

        tap(text(withWeight.label))
        tap("lb")
        tap(text(R.string.exercise_change))

        app.waitUntilDoesNotExist(hasText(text(type.label)), WAIT_LIMIT)
        app.waitUntilExactlyOneExists(hasText("lb") and isSelected(), WAIT_LIMIT)
        assertEquals(listOf(Part(withWeight, WeightUnit.Lb)), saved().parts)
    }

    @Test
    @Config(qualifiers = "en")
    fun `says why a used Exercise cannot have every type, in English`() = assertSaysWhy(
        fixed = "A workout already uses this exercise, so its type can’t be changed.",
        onlyWeight = "A workout already uses this exercise, so you can only add a weight."
    )

    @Test
    @Config(qualifiers = "ko")
    fun `says why a used Exercise cannot have every type, in Korean`() = assertSaysWhy(
        fixed = "이미 기록에 쓴 운동이라 기록 방식을 바꿀 수 없습니다.",
        onlyWeight = "이미 기록에 쓴 운동이라 무게만 추가할 수 있습니다."
    )

    private fun assertSaysWhy(fixed: String, onlyWeight: String) {
        val shown = ExerciseType.entries.associateWith { type ->
            val exercise = newExercise("Exercise ${type.name}", type, WeightUnit.Kg)
            showUsed(exercise)
            waitFor(exercise.name)
            waitFor(text(R.string.exercise_hide))
            listOf(fixed, onlyWeight).filter {
                app.onAllNodes(hasText(it)).fetchSemanticsNodes().isNotEmpty()
            }
        }

        val canGetWeight = setOf(ExerciseType.Reps, ExerciseType.Time)
        assertEquals(
            ExerciseType.entries.associateWith {
                listOf(if (it in canGetWeight) onlyWeight else fixed)
            },
            shown
        )
    }

    @Test
    @Config(qualifiers = "en")
    fun `an unused Exercise has every type instead, and a Superset says that it is fixed`() {
        val parts = listOf("Box jump", "Burpee")
            .map { partOf(ExerciseType.Reps, WeightUnit.Kg, it) }
        val why = hasText("A workout already uses this exercise", substring = true)
        show(newExercise("Plank", ExerciseType.Time, WeightUnit.Kg))
        waitFor("Weight + time")
        ExerciseType.entries.forEach {
            app.onNode(isSelectable() and hasText(text(it.label))).assertExists()
        }
        app.onNode(why).assertDoesNotExist()

        show(newSuperset("Box jump + Burpee", parts))
        waitFor("The parts of a superset and their types can only be chosen when you create it.")
        app.onNode(why).assertDoesNotExist()
    }

    @Test
    fun `hides a used Exercise with one tap, also with two quick ones, and shows it again`() {
        showUsed(newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg))
        app.onNodeWithText(text(R.string.exercise_delete)).assertDoesNotExist()
        val hide = hasText(text(R.string.exercise_hide))
        val showAgain = hasText(text(R.string.exercise_show_again))
        app.waitUntilExactlyOneExists(hide, WAIT_LIMIT)

        app.onNode(hide).performScrollTo()
        app.mainClock.autoAdvance = false
        app.onNode(hide).performClick()
        // Saving takes real time. The clock of the screen is much slower here, so this is still a quick tap.
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeBy(1, ignoreFrameDuration = true)
            app.onAllNodes(showAgain).fetchSemanticsNodes().isNotEmpty()
        }
        app.onNode(showAgain).performClick()
        app.mainClock.advanceTimeBy(1_000)
        app.mainClock.autoAdvance = true
        assertTrue(saved().hidden)

        app.onNode(showAgain).performScrollTo().performClick()
        app.waitUntilExactlyOneExists(hide, WAIT_LIMIT)
        assertFalse(saved().hidden)
    }

    @Test
    @Config(qualifiers = "en")
    fun `each weight of a used Superset has its own Default Unit`() {
        val names = listOf("Pullover", "Shrug")
        val parts = names.map { partOf(ExerciseType.WeightAndReps, WeightUnit.Kg, it) }
        showUsed(newSuperset("Pullover + Shrug", parts))
        waitFor("Default unit of Pullover")
        app.onNodeWithText("Same weight for all parts").assertDoesNotExist()
        app.onAllNodes(hasText("lb"))[1].performScrollTo().performClick()

        app.waitUntilExactlyOneExists(hasText("lb") and isSelected(), WAIT_LIMIT)
        assertEquals(listOf(WeightUnit.Kg, WeightUnit.Lb), saved().parts.map { it.defaultUnit })
    }

    @Test
    @Config(qualifiers = "en")
    fun `a Shared Weight has one Default Unit for all Parts`() {
        val names = listOf("Preacher", "Hammer")
        val parts = names.map { partOf(ExerciseType.WeightAndReps, WeightUnit.Kg, it) }
        showUsed(newSuperset("Curls", parts, sharedWeight = true))
        waitFor("Default unit")
        listOf(
            "Superset",
            "Preacher · Weight + reps",
            "Hammer · Weight + reps",
            "Same weight for all parts"
        ).forEach { app.onNodeWithText(it).performScrollTo().assertIsDisplayed() }

        app.onNodeWithText("lb").performScrollTo().performClick()

        app.waitUntilExactlyOneExists(hasText("lb") and isSelected(), WAIT_LIMIT)
        assertEquals(listOf(WeightUnit.Lb, WeightUnit.Lb), saved().parts.map { it.defaultUnit })
    }

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)

    private fun showUsed(exercise: Exercise) = show(exercise, isUsed = true)

    private fun show(exercise: Exercise, isUsed: Boolean = false) {
        val monday = LocalDate.of(2027, 1, 4)
        runBlocking {
            catalog.save(exercise).getOrThrow()
            if (isUsed) workouts.edit(monday) { Workout(monday).add(exercise) }.getOrThrow()
        }
        val viewModel = ExerciseViewModel(exercise.id, SavedStateHandle(), catalog)
        app.runOnUiThread {
            app.activity.setContent {
                ExerciseScreen(exercise.id, onHistory = {}, onMerged = {}, onBack = {}, viewModel)
            }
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
