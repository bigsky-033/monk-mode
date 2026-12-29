package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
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

/** Runs the whole app, with its real database. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class ExerciseScreenTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun `opens from the list, also after the screen was created again, and Back leads there`() {
        openPageOf("Leg Press")

        app.activityRule.scenario.recreate()
        waitFor(titleOf("Leg Press"))
        tap(hasContentDescription(text(R.string.back)))

        waitFor(isHeading() and hasText(text(R.string.tab_exercises)))
        waitFor(rowOf("Leg Press"))
    }

    @Test
    fun `renames the Exercise, and a half typed name survives a new screen`() {
        openPageOf("Leg Press")
        tap(renameButton)
        waitFor(field(R.string.create_exercise_name) and hasText("Leg Press"))
        type(R.string.create_exercise_name, "Leg Press 45")

        app.activityRule.scenario.recreate()
        waitFor(field(R.string.create_exercise_name) and hasText("Leg Press 45"))
        type(R.string.create_exercise_name, "Leg Press 45°")
        app.onNode(field(R.string.create_exercise_name)).performImeAction()

        waitFor(titleOf("Leg Press 45°"))
        app.waitUntilDoesNotExist(field(R.string.create_exercise_name), WAIT_LIMIT)
    }

    @Test
    fun `only the button for it closes the sheet without the new name`() {
        openPageOf("Leg Press")
        tap(renameButton)
        type(R.string.create_exercise_name, "Leg")

        // Above the sheet, where the page is still visible
        app.onNode(isDialogRoot).performTouchInput { click(Offset(width / 2f, 10f)) }
        app.onNode(isDialogRoot).performTouchInput { swipeDown() }
        waitFor(field(R.string.create_exercise_name) and hasText("Leg"))

        tap(hasContentDescription(text(R.string.close)))
        app.waitUntilDoesNotExist(field(R.string.create_exercise_name), WAIT_LIMIT)
        app.onNode(titleOf("Leg Press")).assertExists()
    }

    private val renameButton get() = hasContentDescription(text(R.string.exercise_rename))

    private val isDialogRoot =
        SemanticsMatcher("is the root of the sheet") { it.isRoot } and
            hasAnyDescendant(hasSetTextAction())

    private fun field(@StringRes label: Int) = hasSetTextAction() and hasText(text(label))

    private fun type(@StringRes label: Int, text: String) {
        waitFor(field(label))
        app.onNode(field(label)).performTextReplacement(text)
    }

    /** Creates an Exercise with this [name] first. */
    private fun openPageOf(name: String) {
        tap(hasText(text(R.string.tab_exercises)) and isSelectable())
        create(name)
        tap(rowOf(name))
        waitFor(titleOf(name))
    }

    private fun create(name: String) {
        type(R.string.exercises_search, name)
        tap(hasText(text(R.string.exercises_create, name)))
        tap(hasText(text(R.string.create_exercise_create)))
    }

    private fun titleOf(name: String) = isHeading() and hasText(name)

    private fun rowOf(name: String) =
        hasText(name) and hasText(text(R.string.exercise_type_weight_and_reps))

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
