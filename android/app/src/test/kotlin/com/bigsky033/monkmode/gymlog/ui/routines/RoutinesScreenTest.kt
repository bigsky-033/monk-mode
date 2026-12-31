package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with its real database. */
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class RoutinesScreenTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val robot by lazy { RoutineRobot(app) }

    @Test
    fun `a new Routine opens, and Back leads to the list with it`() = with(robot) {
        openTab()
        waitFor(hasText(text(R.string.routines_empty)))

        createRoutine("Bench day")
        app.activityRule.scenario.recreate()
        waitFor(titleOf("Bench day"))
        goBack()

        waitFor(hasText("Bench day") and hasText("0 exercises"))
        waitUntilGone(hasText(text(R.string.routines_empty)))
    }

    @Test
    @Config(qualifiers = "+w800dp-h400dp-land")
    fun `a half typed name survives a new screen, and only the button throws it away`() =
        with(robot) {
            openTab()
            tap(R.string.routines_new_button)
            type(R.string.routine_name, "Bench")
            app.activityRule.scenario.recreate()
            waitFor(hasText("Bench"))

            // Next to the sheet, which is not as wide as this screen
            app.onNode(isRoot() and hasAnyDescendant(hasContentDescription(text(R.string.close))))
                .performTouchInput { click(Offset(5f, height / 2f)) }
            waitFor(hasText("Bench"))
            app.mainClock.advanceTimeBy(1_000)
            waitFor(hasText("Bench"))

            closeSheet()

            tap(R.string.routines_new_button)
            waitFor(hasText(text(R.string.routines_create)))
            app.onNode(hasText("Bench")).assertDoesNotExist()
        }

    @Test
    fun `the menu moves a Routine, and stays meanwhile`() = with(robot) {
        openTab()
        createAll("Squat day", "Bench day", "Bodyweight day")

        openMenuOf("Bodyweight day")
        waitFor(hasText(text(R.string.logging_place, 3, 3)))
        tap(R.string.logging_move_up)
        waitFor(hasText(text(R.string.logging_place, 2, 3)))
        tap(R.string.logging_move_up)
        waitFor(hasText(text(R.string.logging_place, 1, 3)))
        tap(R.string.logging_move_down)
        waitFor(hasText(text(R.string.logging_place, 2, 3)))
        closeSheet()

        waitUntilOrderIs("Squat day", "Bodyweight day", "Bench day")
    }

    @Test
    fun `a copy goes right below, with the same Exercises`() = with(robot) {
        openTab()
        createRoutine("Squat day")
        addExercise("Back squat")
        goBack()
        createAll("Bench day")

        openMenuOf("Squat day")
        val copy = hasText(text(R.string.routine_copy))
        waitFor(copy)
        // A double tap, before the menu has moved out
        val tap = app.onNode(copy).fetchSemanticsNode().config[SemanticsActions.OnClick]
        app.runOnUiThread { repeat(2) { tap.action?.invoke() } }

        waitFor(hasText("Squat day copy") and hasText("1 exercise"))
        app.mainClock.advanceTimeBy(1_000)
        // Saved after everything that the second tap has started
        createAll("Bodyweight day")
        app.onAllNodes(hasText("Squat day copy")).assertCountEquals(1)
        waitUntilOrderIs("Squat day", "Squat day copy", "Bench day", "Bodyweight day")
    }

    @Test
    fun `a Routine is deleted only after a question`() = with(robot) {
        openTab()
        createAll("Squat day", "Bench day")
        val question = hasText(text(R.string.routine_delete_question, "Squat day"))

        openMenuOf("Squat day")
        tap(R.string.routine_delete)
        waitFor(question)
        tap(R.string.cancel)
        waitUntilGone(question)
        waitUntilOrderIs("Squat day", "Bench day")

        openMenuOf("Squat day")
        tap(R.string.routine_delete)
        waitFor(question)
        // Longer than a double tap
        app.mainClock.advanceTimeBy(1_000)
        app.mainClock.autoAdvance = false
        app.onNode(hasText(text(R.string.routine_delete)) and hasAnyAncestor(isDialog()))
            .performClick()
        // Saving takes real time. The clock of the screen is much slower here, so the next tap is still a quick one.
        waitUntil {
            app.mainClock.advanceTimeBy(1, ignoreFrameDuration = true)
            app.onAllNodes(hasText("Squat day")).fetchSemanticsNodes().isEmpty()
        }
        app.onNode(hasText("Bench day")).performClick()
        app.mainClock.autoAdvance = true
        app.mainClock.advanceTimeBy(1_000)

        // Not its page
        waitFor(hasText("Bench day") and hasText("0 exercises"))
    }

    private fun RoutineRobot.createAll(vararg names: String) = names.forEach {
        createRoutine(it)
        goBack()
        // It can come a moment later. Then the list has just changed, and ignores the next tap.
        waitFor(hasText(it) and hasText("0 exercises"))
    }

    private fun RoutineRobot.waitUntilOrderIs(vararg names: String) =
        waitUntil { orderOf(*names) == names.toList() }
}
