package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.endAndRestart
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with its real database. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class SwapExerciseTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    @Test
    @Config(qualifiers = "+en")
    fun `a swap keeps two ticked Sets, and a restart keeps the order, in English`() = swapAndMove()

    @Test
    @Config(qualifiers = "+ko")
    fun `a swap keeps two ticked Sets, and a restart keeps the order, in Korean`() = swapAndMove()

    @Test
    @Config(qualifiers = "+en")
    fun `a double tap in the search swaps only once, and Undo takes it back`() {
        activity.setup()
        tap(hasText(text(R.string.calendar_start_empty)))
        create("Hip thrust")
        app.waitUntilDoesNotExist(search, WAIT_LIMIT)
        tap(hasText(text(R.string.logging_add_exercise_button)))
        create("Back squat")
        app.waitUntilDoesNotExist(search, WAIT_LIMIT)
        tickFirstSet()
        openMenu("Back squat")
        tap(hasText(text(R.string.logging_swap)))

        val found = hasText("Hip thrust") and hasAnyAncestor(isDialog())
        waitFor(found)
        val tap = app.onNode(found).fetchSemanticsNode().config[SemanticsActions.OnClick]
        activity.get().runOnUiThread { repeat(2) { tap.action?.invoke() } }

        app.waitUntilDoesNotExist(search, WAIT_LIMIT)
        waitFor(hasText(text(R.string.logging_entry_swapped)))
        // The first one, and the new one
        app.onAllNodes(hasText("Hip thrust")).assertCountEquals(2)
        tap(hasText(text(R.string.undo)))
        waitFor(hasText("Back squat") and isHeading())
        waitFor(hasText("Hip thrust"))
    }

    private fun swapAndMove() {
        activity.setup()
        tap(hasText(text(R.string.calendar_start_empty)))
        create("Back squat")
        app.waitUntilDoesNotExist(search, WAIT_LIMIT)
        tickFirstSet()
        repeat(2) { tap(hasText(text(R.string.logging_add_set))) }
        tap(hasContentDescription(text(R.string.logging_tick_of_set, 2)))

        openMenu("Back squat")
        tap(hasText(text(R.string.logging_swap)))
        // Android can end the app at any moment. The search is still there then, and knows what it is for.
        waitFor(search)
        restart()
        create("Hip thrust")
        app.waitUntilDoesNotExist(search, WAIT_LIMIT)
        waitFor(hasText(text(R.string.logging_entry_swapped)))
        assertOrder("Back squat" to false, "Hip thrust" to true)

        restart()
        assertOrder("Back squat" to false, "Hip thrust" to true)

        openMenu("Hip thrust")
        app.onNode(hasText(text(R.string.logging_move_up))).assertIsEnabled().performClick()
        waitFor(hasContentDescription("Hip thrust, " + text(R.string.logging_place, 1, 2)))
        restart()
        tap(hasContentDescription(text(R.string.close)))
        app.waitUntilDoesNotExist(hasText(text(R.string.logging_move_up)), WAIT_LIMIT)
        assertOrder("Hip thrust" to true, "Back squat" to false)
    }

    /** The open entry has a heading, and the closed one says that both of its Sets are done. */
    private fun assertOrder(vararg entries: Pair<String, Boolean>) {
        val tops = entries.map { (name, isOpen) ->
            val done = hasContentDescription(text(R.string.logging_progress, 2, 2))
            val entry = hasText(name) and if (isOpen) isHeading() else done
            waitFor(entry)
            app.onNode(entry).fetchSemanticsNode().positionInRoot.y
        }
        assertTrue(tops.first() < tops.last())
    }

    private val search
        get() = hasSetTextAction() and hasText(text(R.string.exercises_search))

    /** From the search that is open. */
    private fun create(exercise: String) {
        waitFor(search)
        app.onNode(search).performTextReplacement(exercise)
        tap(hasText(text(R.string.exercises_create, exercise)))
        tap(hasText(text(R.string.create_exercise_create)))
    }

    private fun openMenu(exercise: String) {
        val menu = hasContentDescription(text(R.string.menu_of, exercise))
        waitFor(menu)
        app.onNode(menu).performScrollTo().performClick()
    }

    private fun tickFirstSet() {
        write(R.string.logging_weight_of_set, "62.5")
        write(R.string.logging_reps_of_set, "5")
        tap(hasContentDescription(text(R.string.logging_tick_of_set, 1)))
    }

    /** Into the first Set. */
    private fun write(@StringRes label: Int, number: String) {
        val field = hasSetTextAction() and hasText(text(label, 1))
        waitFor(field)
        app.onNode(field).performTextInput(number)
    }

    private fun restart() {
        app.waitForIdle()
        activity = activity.endAndRestart()
        app.waitForIdle()
    }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        activity.get().getString(id, *arguments)
}
