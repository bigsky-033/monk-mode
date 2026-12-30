package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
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

/** Runs the whole app, with its real database. "Barbell squat" is there twice, and is in today's Workout. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class MergeExerciseTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "en-w360dp-h640dp")
    fun `merges two Exercises and finds the old name, in English`() = mergeAndGoOn()

    @Test
    @Config(qualifiers = "ko-w360dp-h640dp")
    fun `merges two Exercises and finds the old name, in Korean`() = mergeAndGoOn()

    private fun mergeAndGoOn() {
        logOneSet()
        open(R.string.tab_exercises)
        create("Back squat")
        create("Wall sit", R.string.exercise_type_time)

        startMerging()
        // It does not fit
        waitFor(hasText(text(R.string.merge_other_type)))
        app.onNode(hasText("Wall sit")).assertIsNotEnabled()
        mergeInto("Back squat")

        // The page of the other one, with the old name as an Alias
        val alias = hasContentDescription(text(R.string.exercise_remove_alias, "Barbell squat"))
        waitFor(alias)
        waitFor(hasText("Back squat"))
        tap(hasContentDescription(text(R.string.back)))
        app.waitUntilDoesNotExist(alias, WAIT_LIMIT)

        // Back has led to the list, and the search finds the old name there
        val search = hasSetTextAction() and hasText(text(R.string.exercises_search))
        waitFor(search)
        app.onNode(search).performTextReplacement("Barbell squat")
        waitFor(hasText("Back squat"))
        app.onNodeWithText("Wall sit").assertDoesNotExist()
        app.onNodeWithText(text(R.string.exercises_create, "Barbell squat")).assertDoesNotExist()

        // The Workout in progress goes on, in the same entry
        open(R.string.tab_calendar)
        waitFor(hasText("Back squat"))
        tap(hasText(text(R.string.logging_add_set)))
        typeReps(set = 2, "4")
        app.waitUntil(WAIT_LIMIT) { savedSets() == listOf("Back squat: 5", "Back squat: 4") }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp")
    fun `says why when the Workout is not saved yet, and merges after the Calendar has saved it`() {
        logOneSet()
        open(R.string.tab_exercises)
        create("Back squat")
        open(R.string.tab_calendar)
        changeDatabase(
            "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )
        tap(hasText(text(R.string.logging_add_set)))
        closeNotSaved()
        // Leaving the Calendar tries again
        open(R.string.tab_exercises)
        closeNotSaved()
        changeDatabase("DROP TRIGGER refuse")

        startMerging()
        mergeInto("Back squat")
        waitFor(hasText(text(R.string.merge_not_saved)))
        waitUntilItReacts()
        tap(hasText(text(R.string.ok)))
        app.waitUntilDoesNotExist(hasText(text(R.string.merge_refused)), WAIT_LIMIT)
        // The page is there again, and not the list to choose from
        app.waitUntilDoesNotExist(hasText(text(R.string.merge_choose)), WAIT_LIMIT)
        waitFor(hasText("Barbell squat"))

        open(R.string.tab_calendar)
        app.waitUntil(WAIT_LIMIT) { savedSets().size == 2 }
        open(R.string.tab_exercises)
        startMerging()
        mergeInto("Back squat")
        app.waitUntil(WAIT_LIMIT) { savedSets() == listOf("Back squat: 5", "Back squat: 5") }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp")
    fun `says that there is no other Exercise, or that the search finds none`() {
        open(R.string.tab_exercises)
        create("Barbell squat")
        startMerging()
        waitFor(hasText("There is no other exercise."))

        app.onNode(hasSetTextAction() and hasText(text(R.string.exercises_search)))
            .performTextReplacement("Deadlift")

        waitFor(hasText("No exercise found."))
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp")
    fun `Back right after a merge leads to the list, and not to the other Exercise`() {
        open(R.string.tab_exercises)
        create("Barbell squat")
        create("Back squat")
        startMerging()
        ask("Back squat")

        // From here on, nothing is drawn until the page is merged and the user has left it
        app.mainClock.autoAdvance = false
        app.onNodeWithText(text(R.string.merge_confirm)).performClick()
        app.waitUntil(WAIT_LIMIT) { savedNames() == listOf("Back squat") }
        app.waitForIdle()
        app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }
        app.mainClock.autoAdvance = true

        waitFor(hasSetTextAction() and hasText(text(R.string.exercises_search)))
        waitFor(hasText("Back squat"))
        app.onNode(hasContentDescription(text(R.string.back))).assertDoesNotExist()
    }

    private fun logOneSet() {
        tap(hasText(text(R.string.calendar_start_empty)))
        create("Barbell squat")
        app.waitUntilDoesNotExist(hasText(text(R.string.logging_add_exercise)), WAIT_LIMIT)
        typeReps(set = 1, "5")
        app.waitUntil(WAIT_LIMIT) { savedSets() == listOf("Barbell squat: 5") }
    }

    private fun typeReps(set: Int, reps: String) {
        val field = hasSetTextAction() and hasText(text(R.string.logging_reps_of_set, set))
        waitFor(field)
        app.onNode(field).performTextInput(reps)
        app.onNode(field).performImeAction()
    }

    private fun create(
        name: String,
        @StringRes type: Int = R.string.exercise_type_weight_and_reps
    ) {
        val search = hasSetTextAction() and hasText(text(R.string.exercises_search))
        waitFor(search)
        app.onNode(search).performTextReplacement(name)
        tap(hasText(text(R.string.exercises_create, name)))
        tap(hasText(text(type)) and isSelectable())
        tap(hasText(text(R.string.create_exercise_create)))
        app.waitUntilDoesNotExist(hasText(text(R.string.create_exercise)), WAIT_LIMIT)
    }

    private fun startMerging() {
        tap(hasText("Barbell squat"))
        val merge = hasText(text(R.string.exercise_merge))
        waitFor(merge)
        app.onNode(merge).performScrollTo().performClick()
        waitFor(hasText(text(R.string.merge_choose)))
    }

    private fun mergeInto(name: String) {
        ask(name)
        tap(hasText(text(R.string.merge_confirm)))
    }

    private fun ask(name: String) {
        tap(hasText(name))
        waitFor(hasText(text(R.string.merge_question, "Barbell squat", name)))
        waitUntilItReacts()
    }

    /** Until then, a tap on a dialog could be the second one of a double tap on what was there before. */
    private fun waitUntilItReacts() = app.mainClock.advanceTimeBy(1_000)

    private fun closeNotSaved() {
        waitFor(hasText(text(R.string.not_saved)))
        tap(hasText(text(R.string.ok)))
        app.waitUntilDoesNotExist(hasText(text(R.string.not_saved)), WAIT_LIMIT)
    }

    /** Each one with the name of its Exercise, and its reps. */
    private fun savedSets() = saved(
        "SELECT name || ': ' || reps FROM exercise_name " +
            "JOIN workout_entry USING (exercise_id) " +
            "JOIN workout_set ON entry_id = workout_entry.id " +
            "JOIN set_value ON set_id = workout_set.id " +
            "WHERE is_main AND reps IS NOT NULL ORDER BY workout_set.position"
    )

    private fun savedNames() = saved("SELECT name FROM exercise_name WHERE is_main")

    private fun saved(sql: String): List<String> = app.activity.openDatabaseOfApp().use {
        it.prepare(sql).use { row -> buildList { while (row.step()) add(row.getText(0)) } }
    }

    private fun changeDatabase(sql: String) =
        app.activity.openDatabaseOfApp().use { it.execSQL(sql) }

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
