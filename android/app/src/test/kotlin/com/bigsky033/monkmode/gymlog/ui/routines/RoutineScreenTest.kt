package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.activity.compose.setContent
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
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
class RoutineScreenTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val robot by lazy { RoutineRobot(app) }

    @Test
    fun `builds a Routine with three Exercises`() = with(robot) {
        openTab()
        createRoutine("Bodyweight day")
        // All of them are created right here
        listOf("Elliptical", "Air squat", "Wall sit").forEach {
            addExercise(it)
            // The new one comes into view, with the button below it
            waitUntil { isAddButtonInView() }
        }
        waitUntil { order() == listOf("Elliptical", "Air squat", "Wall sit") }

        // The same Exercise a second time, from the catalog
        addExercise("Elliptical", isNew = false)
        waitUntil { app.onAllNodes(hasText("Elliptical")).fetchSemanticsNodes().size == 2 }
        goBack()
        tap(hasText("Bodyweight day") and hasText("4 exercises"))
        waitUntil { order() == listOf("Elliptical", "Air squat", "Wall sit") }
    }

    @Test
    fun `the pencil changes the name`() = with(robot) {
        openTab()
        createRoutine("Bodyweight day")

        tap(hasContentDescription(text(R.string.exercise_rename)))
        waitFor(hasText("Bodyweight day") and hasText(text(R.string.routine_name)))
        type(R.string.routine_name, "Deadlift day")
        tap(R.string.exercise_save)

        waitFor(titleOf("Deadlift day"))
        waitUntilGone(hasText(text(R.string.exercise_save)))
        goBack()
        waitFor(hasText("Deadlift day") and hasText("0 exercises"))
    }

    @Test
    fun `the page closes when there is no such Routine`() {
        var isClosed = false
        app.runOnUiThread {
            app.activity.setContent { RoutineScreen("1", onBack = { isClosed = true }) }
        }

        robot.waitUntil {
            app.waitForIdle()
            isClosed
        }
    }

    private fun isAddButtonInView(): Boolean {
        val button = hasText(robot.text(R.string.logging_add_exercise_button))
        return app.onAllNodes(button).fetchSemanticsNodes().singleOrNull()
            ?.let { it.boundsInRoot.height == it.size.height.toFloat() } == true
    }

    private fun RoutineRobot.order() = orderOf("Elliptical", "Air squat", "Wall sit")
}
