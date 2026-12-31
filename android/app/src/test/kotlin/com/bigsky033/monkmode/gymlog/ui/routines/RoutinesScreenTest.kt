package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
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
    fun `a half typed name survives a new screen, and only the button throws it away`() =
        with(robot) {
            openTab()
            tap(R.string.routines_new_button)
            type(R.string.routine_name, "Bench")
            app.activityRule.scenario.recreate()
            waitFor(hasText("Bench"))

            // Next to the sheet
            app.onNode(isRoot() and hasAnyDescendant(hasContentDescription(text(R.string.close))))
                .performTouchInput { click(Offset(width / 2f, 5f)) }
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

    private fun RoutineRobot.createAll(vararg names: String) = names.forEach {
        createRoutine(it)
        goBack()
    }

    private fun RoutineRobot.waitUntilOrderIs(vararg names: String) =
        waitUntil { orderOf(*names) == names.toList() }
}
