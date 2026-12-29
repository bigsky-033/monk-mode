package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with its real database. An Exercise is used in a Workout, and then hidden. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class HiddenExerciseTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun `is gone from the list, stays in its Workout, and comes back with its name`() {
        useAndHide("Leg Press")
        app.onNodeWithText("Leg Press").assertDoesNotExist()
        open(R.string.tab_calendar)
        waitFor(hasText("Leg Press"))

        open(R.string.tab_exercises)
        startCreating("legpress")
        waitFor(hasText(text(R.string.exercise_name_taken_by_hidden, "Leg Press")))
        tap(hasText(text(R.string.exercise_show_named_again, "Leg Press")))

        app.waitUntilDoesNotExist(hasText(text(R.string.create_exercise)), WAIT_LIMIT)
        waitFor(hasText("Leg Press"))
    }

    @Test
    fun `is added to the Workout when its name is typed there`() {
        useAndHide("Leg Press")
        open(R.string.tab_calendar)
        tap(hasText(text(R.string.logging_add_exercise_button)))

        startCreating("Leg Press")
        tap(hasText(text(R.string.exercise_show_named_again, "Leg Press")))

        app.waitUntilDoesNotExist(hasText(text(R.string.logging_add_exercise)), WAIT_LIMIT)
        app.waitUntil(WAIT_LIMIT) {
            app.onAllNodes(hasText("Leg Press")).fetchSemanticsNodes().size == 2
        }
    }

    private fun useAndHide(name: String) {
        tap(hasText(text(R.string.calendar_start_empty)))
        startCreating(name)
        app.waitUntilDoesNotExist(hasText(text(R.string.logging_add_exercise)), WAIT_LIMIT)

        open(R.string.tab_exercises)
        tap(hasText(name))
        val hide = hasText(text(R.string.exercise_hide))
        waitFor(hide)
        app.onNode(hide).performScrollTo().performClick()
        waitFor(hasText(text(R.string.exercise_show_again)))
        tap(hasContentDescription(text(R.string.back)))
        waitFor(hasText(text(R.string.exercises_empty)))
    }

    private fun startCreating(name: String) {
        val search = hasSetTextAction() and hasText(text(R.string.exercises_search))
        waitFor(search)
        app.onNode(search).performTextReplacement(name)
        tap(hasText(text(R.string.exercises_create, name)))
        tap(hasText(text(R.string.create_exercise_create)))
    }

    private fun open(@StringRes tab: Int) = tap(hasText(text(tab)) and isSelectable())

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
