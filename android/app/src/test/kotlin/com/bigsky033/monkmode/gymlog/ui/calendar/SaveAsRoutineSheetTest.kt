package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.ComponentDialog
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "en-w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class SaveAsRoutineSheetTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val stretching = newExercise("Stretching", ExerciseType.Done, WeightUnit.Kg)
    private val calendar by lazy { CalendarOnScreen(app, stretching) }
    private val sunday by lazy { calendar.today.minusDays(1) }
    private val name = hasSetTextAction() and hasText("Name")

    @Test
    fun `a name is there again after Android has ended the app, but not for another date`() {
        openSheet()
        app.onNode(name).assertTextContains("Jan 3")
        app.onNode(name).performTextInput("Squat day")

        calendar.endAndRestart(minutes = 1)
        waitFor(name)
        app.onNode(name).assertTextContains("Squat day")

        // After this time, today is shown first
        calendar.endAndRestart(minutes = 6)
        app.onNode(name).assertDoesNotExist()
        calendar.goTo(sunday)
        waitFor(hasText("Save as new routine"))
        app.onNode(name).assertDoesNotExist()
    }

    /** Only another date makes it go away. */
    @Test
    fun `a name for the Workout of today is there again also after hours`() {
        val done = listOf(WorkoutSet("1", listOf(PartValues()), performed = true))
        calendar.show(WorkoutEntry("1", stretching.id, done))
        app.runOnIdle { calendar.viewModel.finish() }
        openSheetOfWorkout()
        app.onNode(name).performTextInput("Squat day")

        calendar.endAndRestart(minutes = 300)

        waitFor(name)
        app.onNode(name).assertTextContains("Squat day")
    }

    @Test
    fun `Back closes the sheet, and there is no new Routine`() {
        openSheet()

        app.runOnUiThread {
            val sheet = ShadowDialog.getLatestDialog() as ComponentDialog
            sheet.onBackPressedDispatcher.onBackPressed()
        }

        app.waitUntilDoesNotExist(name, WAIT_LIMIT)
        calendar.goTo(sunday.minusDays(1))
        val state = assertIs<CalendarState.NoWorkout>(calendar.viewModel.state.value)
        assertEquals(emptyList(), state.routines)
    }

    /** For the finished Workout of yesterday. */
    private fun openSheet() {
        val finished = Workout(sunday).add(stretching).copy(finished = true)
        calendar.show(others = listOf(finished))
        calendar.goTo(sunday)
        openSheetOfWorkout()
    }

    private fun openSheetOfWorkout() {
        // Longer than a double tap
        app.mainClock.advanceTimeBy(1_000)
        val button = hasText("Save as new routine")
        waitFor(button)
        app.onNode(button).performClick()
        waitFor(name)
        app.waitForIdle()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)
}
