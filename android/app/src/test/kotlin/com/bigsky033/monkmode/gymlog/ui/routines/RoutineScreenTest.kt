package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.sqlite.execSQL
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.openDatabaseOfApp
import com.bigsky033.monkmode.gymlog.ui.setKeyboard
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Runs the whole app, with its real database. */
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class RoutineScreenTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val robot by lazy { RoutineRobot(app) }

    @Test
    fun `builds a Routine with three Exercises, and reorders it`() = with(robot) {
        openTab()
        createRoutine("Bodyweight day")
        // All of them are created right here
        listOf("Elliptical", "Air squat", "Wall sit").forEach {
            addExercise(it)
            // The new one comes into view, with the button below it
            waitUntil { isAddButtonInView() }
        }
        waitUntil { order() == listOf("Elliptical", "Air squat", "Wall sit") }

        openMenuOf("Wall sit")
        waitFor(hasText(text(R.string.logging_place, 3, 3)))
        tap(R.string.logging_move_up)
        waitFor(hasText(text(R.string.logging_place, 2, 3)))
        closeSheet()
        openMenuOf("Elliptical")
        tap(R.string.logging_move_down)
        waitFor(hasText(text(R.string.logging_place, 2, 3)))
        closeSheet()
        waitUntil { order() == listOf("Wall sit", "Elliptical", "Air squat") }

        // The same Exercise a second time, from the catalog
        addExercise("Elliptical", isNew = false)
        waitUntil { app.onAllNodes(hasText("Elliptical")).fetchSemanticsNodes().size == 2 }
        goBack()
        tap(hasText("Bodyweight day") and hasText("4 exercises"))
        waitUntil { order() == listOf("Wall sit", "Elliptical", "Air squat") }
    }

    @Test
    fun `a Target and a note are saved with every letter, each in its own entry`() = with(robot) {
        openTab()
        createRoutine("Bodyweight day")
        listOf("Elliptical", "Air squat").forEach { addExercise(it) }

        replace(R.string.routine_target_sets, 0, "3")
        replace(R.string.routine_target_sets, 1, "4")
        // Next leads to the other half
        field(R.string.routine_target_sets, 1).performImeAction()
        field(R.string.routine_target_reps, 1).assertIsFocused()
        replace(R.string.routine_target_reps, 1, "20–25")
        // No such number of Sets
        listOf("0", "100").forEach { replace(R.string.routine_target_sets, 1, it) }
        replace(R.string.logging_note, 1, "천천히 내려가기")

        app.activityRule.scenario.recreate()
        waitFor(titleOf("Bodyweight day"))
        waitFor(hasText("20–25"))
        field(R.string.routine_target_sets, 0).assertTextContains("3")
        field(R.string.routine_target_reps, 0).assert(hasText("20–25").not())
        field(R.string.routine_target_sets, 1).assertTextContains("4")
        field(R.string.logging_note, 1).assertTextContains("천천히 내려가기")

        // Emptied, the Target says nothing about it
        replace(R.string.routine_target_sets, 0, "")
        waitUntil { find("SELECT count(*) FROM routine_entry WHERE target_sets IS NULL") == 1 }
        assertEquals(1, find("SELECT count(*) FROM routine_entry WHERE target_sets = 4"))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the button for the next Exercise is above the keyboard`() = with(robot) {
        openTab()
        createRoutine("Bodyweight day")
        listOf("Elliptical", "Air squat").forEach { addExercise(it) }

        listOf(R.string.routine_target_sets, R.string.routine_target_reps).forEach {
            field(it, 1).performScrollTo().performClick()
            app.setKeyboard(isOpen = true)
            waitUntil { isAddButtonInView() }
            field(it, 1).performTextInput("3")
            waitUntil { isAddButtonInView() }
            app.setKeyboard(isOpen = false)
            // Until the page reacts to a tap again
            app.mainClock.advanceTimeBy(1_000)
        }
    }

    @Test
    @Config(qualifiers = "+w640dp-h400dp-land")
    fun `the whole field is in view above the keyboard of a phone on its side`() = with(robot) {
        openTab()
        createRoutine("Bodyweight day")
        listOf("Elliptical", "Air squat").forEach { addExercise(it) }

        val sets = field(R.string.routine_target_sets, 1)
        sets.performScrollTo().performClick()
        app.setKeyboard(isOpen = true)
        sets.performTextInput("3")

        val field = sets.assertIsDisplayed().fetchSemanticsNode()
        assertEquals(field.size.height.toFloat(), field.boundsInRoot.height)
        app.onNode(titleOf("Bodyweight day")).assertDoesNotExist()

        app.setKeyboard(isOpen = false)
        sets.assertIsDisplayed()
        waitFor(titleOf("Bodyweight day"))
    }

    @Test
    fun `a removed Exercise comes back with Undo`() = with(robot) {
        openTab()
        createRoutine("Bodyweight day")
        listOf("Elliptical", "Air squat", "Wall sit").forEach { addExercise(it) }

        openMenuOf("Air squat")
        tap(R.string.routine_remove_entry)
        waitFor(hasText(text(R.string.routine_entry_removed)))
        waitUntil { order() == listOf("Elliptical", "Wall sit") }
        app.activityRule.scenario.recreate()
        tap(R.string.undo)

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
    fun `what could not be saved is still there after another tab, and is saved then`() =
        with(robot) {
            openTab()
            createRoutine("Bodyweight day")
            addExercise("Air squat")
            changeDatabase(
                "CREATE TRIGGER refuse BEFORE INSERT ON routine_entry " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
            replace(R.string.logging_note, 0, "천천히 내려가기")
            closeFailure()

            // Leaving tries again
            openTab(R.string.tab_exercises)
            closeFailure()
            changeDatabase("DROP TRIGGER refuse")
            openTab()
            tap(hasText("Bodyweight day"))

            waitFor(hasText("천천히 내려가기"))
            waitUntil {
                find("SELECT count(*) FROM routine_entry WHERE note = '천천히 내려가기'") == 1
            }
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

    private fun RoutineRobot.closeFailure() {
        waitFor(hasText(text(R.string.not_saved)))
        tap(R.string.ok)
        waitUntilGone(hasText(text(R.string.not_saved)))
    }

    private fun RoutineRobot.order() = orderOf("Elliptical", "Air squat", "Wall sit")

    private fun RoutineRobot.replace(label: Int, place: Int, text: String) {
        field(label, place).performScrollTo().performTextReplacement(text)
    }

    private fun changeDatabase(sql: String) =
        app.activity.openDatabaseOfApp().use { it.execSQL(sql) }

    private fun find(sql: String): Int = app.activity.openDatabaseOfApp().use { database ->
        database.prepare(sql).use { if (it.step()) it.getInt(0) else -1 }
    }
}
