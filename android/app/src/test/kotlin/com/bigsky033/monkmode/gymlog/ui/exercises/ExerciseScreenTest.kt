package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isNotSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.sqlite.execSQL
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.openDatabaseOfApp
import com.bigsky033.monkmode.gymlog.ui.setKeyboard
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

    @Test
    fun `adds Aliases, and removes only the one that was tapped`() {
        openPageOf("Leg Press")
        listOf("aaa", "bbb", "ccc").forEach {
            tap(hasText("+ " + text(R.string.exercise_add_alias)))
            type(R.string.exercise_alias, it)
            tap(hasText(text(R.string.exercise_add)))
            app.waitUntilDoesNotExist(field(R.string.exercise_alias), WAIT_LIMIT)
            waitFor(hasText(it))
            // Longer than a double tap
            app.mainClock.advanceTimeBy(1_000)
        }
        // Not by mistake: only the button removes it, and it is large enough
        app.onNode(hasText("aaa")).performTouchInput { click(centerRight) }
        app.waitForIdle()
        app.onNode(removeButtonOf("aaa")).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        val place = app.onNode(removeButtonOf("aaa")).fetchSemanticsNode().boundsInRoot.center

        app.mainClock.autoAdvance = false
        app.onNode(removeButtonOf("aaa")).performClick()
        // Saving takes real time. The clock of the screen is much slower here, so this is still a quick tap.
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeBy(1, ignoreFrameDuration = true)
            app.onAllNodes(hasText("aaa")).fetchSemanticsNodes().isEmpty()
        }
        app.onRoot().performTouchInput { click(place) }
        app.mainClock.autoAdvance = true
        app.mainClock.advanceTimeBy(1_000)
        // Saved after everything that the second tap has started
        app.onNode(removeButtonOf("ccc")).performClick()
        app.waitUntilDoesNotExist(hasText("ccc"), WAIT_LIMIT)
        app.onNode(hasText("bbb")).assertExists()
    }

    @Test
    fun `a new Tag is on, and another tap takes it away`() {
        openPageOf("Leg Press")

        tap(hasText("+ " + text(R.string.exercise_new_tag)))
        type(R.string.exercise_tag, "Machine")
        tap(hasText(text(R.string.exercise_add)))

        tap(hasText("Machine") and isSelected())
        waitFor(hasText("Machine") and isNotSelected())
        tap(hasText("Machine"))
        waitFor(hasText("Machine") and isSelected())
    }

    @Test
    fun `a Fixed Note that could not be saved is saved when the user leaves the app`() {
        openPageOf("Leg Press")
        changeDatabase(
            "CREATE TRIGGER refuse BEFORE UPDATE ON exercise " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )
        app.onNode(field(R.string.exercise_fixed_note)).performScrollTo()
        type(R.string.exercise_fixed_note, "seat 4")
        tap(hasText(text(R.string.ok)))
        app.waitUntilDoesNotExist(hasText(text(R.string.not_saved)), WAIT_LIMIT)
        app.onNode(field(R.string.exercise_fixed_note)).assert(hasText("seat 4"))

        changeDatabase("DROP TRIGGER refuse")
        app.activityRule.scenario.moveToState(Lifecycle.State.CREATED)

        app.waitUntil(WAIT_LIMIT) {
            app.activity.openDatabaseOfApp().use { database ->
                database.prepare("SELECT fixed_note FROM exercise").use {
                    it.step() && it.getText(0) == "seat 4"
                }
            }
        }
    }

    private fun changeDatabase(sql: String) =
        app.activity.openDatabaseOfApp().use { it.execSQL(sql) }

    @Test
    fun `a tap right after the keyboard has closed changes nothing`() {
        openPageOf("Leg Press")
        val add = hasText("+ " + text(R.string.exercise_add_alias))
        app.setKeyboard(isOpen = true)
        app.waitForIdle()
        app.mainClock.autoAdvance = false
        app.setKeyboard(isOpen = false)
        // As fast as the second tap of a double tap on the Done key
        app.mainClock.advanceTimeBy(200)
        app.onNode(add).performClick()
        app.mainClock.autoAdvance = true

        app.mainClock.advanceTimeBy(1_000)
        app.onNode(field(R.string.exercise_alias)).assertDoesNotExist()
        tap(add)
        waitFor(field(R.string.exercise_alias))
    }

    @Test
    fun `asks before it deletes, and then closes the page`() {
        openPageOf("Leg Press")
        val delete = hasText(text(R.string.exercise_delete))
        val question = hasText(text(R.string.exercise_delete_question, "Leg Press"))
        app.onNode(hasText(text(R.string.exercise_hide))).assertDoesNotExist()

        app.onNode(delete).performScrollTo().performClick()
        tap(hasText(text(R.string.cancel)))
        app.waitUntilDoesNotExist(question, WAIT_LIMIT)
        app.onNode(titleOf("Leg Press")).assertExists()

        app.onNode(delete).performClick()
        waitFor(question)
        tap(delete and hasAnyAncestor(isDialog()))

        waitFor(hasText(text(R.string.exercises_empty)))
        app.onNode(titleOf("Leg Press")).assertDoesNotExist()
    }

    @Test
    fun `changes nothing when it is opened with two quick taps`() {
        openPageOf("Leg Press")
        val add = hasText("+ " + text(R.string.exercise_add_alias))
        val place = app.onNode(add).fetchSemanticsNode().boundsInRoot.center
        tap(hasContentDescription(text(R.string.back)))
        waitFor(rowOf("Leg Press"))

        app.mainClock.autoAdvance = false
        app.onNode(rowOf("Leg Press")).performClick()
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeBy(1, ignoreFrameDuration = true)
            app.onAllNodes(add).fetchSemanticsNodes().isNotEmpty()
        }
        app.onRoot().performTouchInput { click(place) }
        app.mainClock.autoAdvance = true

        app.waitForIdle()
        app.onNode(field(R.string.exercise_alias)).assertDoesNotExist()
    }

    private fun removeButtonOf(alias: String) =
        hasContentDescription(text(R.string.exercise_remove_alias, alias))

    private val renameButton get() = hasContentDescription(text(R.string.exercise_rename))

    private val isDialogRoot
        get() = SemanticsMatcher("is the root of the sheet") { it.isRoot } and
            hasAnyDescendant(hasContentDescription(text(R.string.close)))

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
