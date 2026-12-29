package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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

/** Runs the whole app, with its real database and clock. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class LoggingTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "en")
    fun `starts a Workout, and adds a new and a known Exercise, in English`() = start("Start empty")

    @Test
    @Config(qualifiers = "ko")
    fun `starts a Workout, and adds a new and a known Exercise, in Korean`() = start("빈 기록으로 시작")

    private fun start(startEmpty: String) {
        waitFor(startEmpty)
        app.onNodeWithText(startEmpty).performClick()
        create("Leg Press")
        app.onNodeWithText("0/1").assertExists()

        tapAdd()
        rowOf("Leg Press").performClick()

        waitForSheetToClose()
        app.onAllNodesWithText("Leg Press").assertCountEquals(2)
    }

    @Test
    fun `a double tap adds an Exercise only once`() {
        waitFor(text(R.string.calendar_start_empty))
        app.onNodeWithText(text(R.string.calendar_start_empty)).performClick()
        create("Leg Press")
        tapAdd()

        val tap = rowOf("Leg Press").fetchSemanticsNode().config[SemanticsActions.OnClick]
        app.runOnUiThread { repeat(2) { tap.action?.invoke() } }

        waitForSheetToClose()
        app.onAllNodesWithText("Leg Press").assertCountEquals(2)
    }

    private fun tapAdd() {
        app.onNodeWithText(text(R.string.logging_add_exercise_button)).performClick()
        waitFor(text(R.string.logging_add_exercise))
    }

    /** The row of an Exercise in the search, as soon as the list is there. */
    private fun rowOf(name: String): SemanticsNodeInteraction {
        val row = hasText(name) and hasText(text(R.string.exercise_type_weight_and_reps))
        app.waitUntilExactlyOneExists(row, WAIT_LIMIT)
        return app.onNode(row)
    }

    /** Creates an Exercise from the search that is open. */
    private fun create(name: String) {
        waitFor(text(R.string.exercises_search))
        app.onNode(hasSetTextAction()).performTextReplacement(name)
        waitFor(text(R.string.exercises_create, name))
        app.onNodeWithText(text(R.string.exercises_create, name)).performClick()
        waitFor(text(R.string.create_exercise_create))
        app.onNodeWithText(text(R.string.create_exercise_create)).performClick()
        waitForSheetToClose()
        waitFor(name)
    }

    private fun waitForSheetToClose() =
        app.waitUntilDoesNotExist(hasText(text(R.string.logging_add_exercise)), WAIT_LIMIT)

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
