package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.Lifecycle
import androidx.sqlite.execSQL
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.openDatabaseOfApp
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with a database that refuses to save for a while. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class FailedWriteTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun `the same number and the same Done again are saved after failed writes`() {
        startWith("Leg Press")
        refuseToSave()
        reps.performTextInput("8")
        closeMessage()

        saveAgain()
        reps.performTextReplacement("8")
        waitForSaved(reps = 8, performed = false)

        refuseToSave()
        reps.performImeAction()
        closeMessage()

        saveAgain()
        reps.performImeAction()
        waitForSaved(reps = 8, performed = true)
    }

    @Test
    fun `what could not be saved is saved when the user leaves the app`() {
        startWith("Leg Press")
        refuseToSave()
        reps.performTextInput("8")
        closeMessage()

        saveAgain()
        app.activityRule.scenario.moveToState(Lifecycle.State.CREATED)

        waitForSaved(reps = 8, performed = false)
    }

    @Test
    fun `a note stays in its menu after a failed write, and the next letters save it all`() {
        startWith("Leg Press")
        val menu = text(R.string.menu_of, text(R.string.logging_set_number, 1))
        app.onNodeWithContentDescription(menu).performClick()
        waitFor(text(R.string.logging_note))
        refuseToSave()
        note.performTextInput("벨트")
        closeMessage()
        note.assertTextContains("벨트")

        saveAgain()
        note.performTextInput(" 없이")

        note.assertTextContains("벨트 없이")
        waitForSaved("SELECT note = '벨트 없이' FROM workout_set")
    }

    @Test
    fun `an Exercise whose entry could not be saved cannot be deleted, and later Sets are saved`() {
        tap(text(R.string.calendar_start_empty))
        waitFor(text(R.string.exercises_search))
        refuseToSave()
        create("Leg Press")
        closeMessage()
        // Leaving the Calendar tries again
        tap(text(R.string.tab_exercises))
        closeMessage()
        saveAgain()

        tap("Leg Press")
        waitFor(text(R.string.exercise_hide))
        app.onNodeWithText(text(R.string.exercise_delete)).assertDoesNotExist()
        app.onNodeWithText(text(R.string.exercise_type_time)).assertDoesNotExist()

        tap(text(R.string.tab_calendar))
        waitFor("Leg Press")
        reps.performTextInput("8")
        reps.performImeAction()
        waitForSaved(reps = 8, performed = true)
    }

    private val reps
        get() = app.onNode(hasSetTextAction() and hasText(text(R.string.logging_reps_of_set, 1)))

    private val note
        get() = app.onNode(hasSetTextAction() and hasText(text(R.string.logging_note)))

    private fun startWith(exercise: String) {
        tap(text(R.string.calendar_start_empty))
        waitFor(text(R.string.exercises_search))
        create(exercise)
        waitFor(exercise)
    }

    private fun create(exercise: String) {
        app.onNode(hasSetTextAction() and hasText(text(R.string.exercises_search)))
            .performTextReplacement(exercise)
        tap(text(R.string.exercises_create, exercise))
        tap(text(R.string.create_exercise_create))
        app.waitUntilDoesNotExist(hasText(text(R.string.logging_add_exercise)), WAIT_LIMIT)
    }

    private fun refuseToSave() = changeDatabase(
        "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
            "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
    )

    private fun saveAgain() = changeDatabase("DROP TRIGGER refuse")

    private fun closeMessage() {
        waitFor(text(R.string.not_saved))
        tap(text(R.string.ok))
        app.waitUntilDoesNotExist(hasText(text(R.string.not_saved)), WAIT_LIMIT)
    }

    private fun waitForSaved(reps: Int, performed: Boolean) = waitForSaved(
        "SELECT reps IS $reps AND performed IS $performed FROM set_value " +
            "JOIN workout_set ON id = set_id"
    )

    /** Waits until the [question] finds something, and that is true. */
    private fun waitForSaved(question: String) = app.waitUntil(WAIT_LIMIT) {
        app.activity.openDatabaseOfApp().use { database ->
            database.prepare(question).use { it.step() && it.getBoolean(0) }
        }
    }

    private fun changeDatabase(sql: String) =
        app.activity.openDatabaseOfApp().use { it.execSQL(sql) }

    private fun tap(text: String) {
        waitFor(text)
        app.onNodeWithText(text).performClick()
    }

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
