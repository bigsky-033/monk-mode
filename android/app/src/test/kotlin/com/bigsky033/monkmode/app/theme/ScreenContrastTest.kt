package com.bigsky033.monkmode.app.theme

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isNotSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilNodeCount
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.AutomaticBackupDialog
import com.bigsky033.monkmode.app.ExportFailedDialog
import com.bigsky033.monkmode.app.ExportFailedViewModel
import com.bigsky033.monkmode.app.ImportDialog
import com.bigsky033.monkmode.app.ImportViewModel
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.app.MonkModeApp
import com.bigsky033.monkmode.app.NotSavedDialog
import com.bigsky033.monkmode.app.NotSavedViewModel
import com.bigsky033.monkmode.app.PhoneClock
import com.bigsky033.monkmode.app.Tab
import com.bigsky033.monkmode.gymlog.data.BackupStatus
import com.bigsky033.monkmode.gymlog.data.BackupTestPhone
import com.bigsky033.monkmode.gymlog.data.BackupTrouble
import com.bigsky033.monkmode.gymlog.data.ChosenFolder
import com.bigsky033.monkmode.gymlog.data.ExportFailure
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import com.bigsky033.monkmode.gymlog.data.ImportProblem
import com.bigsky033.monkmode.gymlog.data.ImportTestPhone
import com.bigsky033.monkmode.gymlog.data.MergeResult
import com.bigsky033.monkmode.gymlog.data.Replacement
import com.bigsky033.monkmode.gymlog.data.TableMaker
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.calendar.isDay
import com.bigsky033.monkmode.gymlog.ui.exercises.DeleteExerciseDialog
import com.bigsky033.monkmode.gymlog.ui.exercises.MergeRefusedDialog
import com.bigsky033.monkmode.gymlog.ui.isNumberField
import com.bigsky033.monkmode.gymlog.ui.licenses.withLineBreaks
import com.bigsky033.monkmode.gymlog.ui.settings.AllowedDates
import com.bigsky033.monkmode.gymlog.ui.settings.AutomaticBackupRow
import com.bigsky033.monkmode.gymlog.ui.settings.AutomaticBackupViewModel
import com.bigsky033.monkmode.gymlog.ui.settings.ChooseDateDialog
import com.bigsky033.monkmode.gymlog.ui.settings.TableExport
import com.bigsky033.monkmode.gymlog.ui.settings.TableExportViewModel
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Measures the text in pictures of the real screens. So it also finds a color that a component makes partly
 * transparent, such as the text of a disabled button. [ContrastTest] knows only the colors of the theme.
 *
 * A new screen adds itself here, with every state of its buttons.
 */
@OptIn(ExperimentalTestApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// With fewer pixels, no part of a thin letter has its full color
@Config(qualifiers = "+xxhdpi")
@RunWith(RobolectricTestRunner::class)
class ScreenContrastTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `every tab is easy to read in the light theme`() = assertTabs(darkTheme = false)

    @Test
    fun `every tab is easy to read in the dark theme`() = assertTabs(darkTheme = true)

    @Test
    fun `the licenses are easy to read in the light theme`() = assertLicenses(darkTheme = false)

    @Test
    fun `the licenses are easy to read in the dark theme`() = assertLicenses(darkTheme = true)

    @Test
    fun `creating an Exercise is easy to read in the light theme`() =
        assertCreating(darkTheme = false)

    @Test
    fun `creating an Exercise is easy to read in the dark theme`() =
        assertCreating(darkTheme = true)

    @Test
    fun `the page of an Exercise is easy to read in the light theme`() =
        assertExercise(darkTheme = false)

    @Test
    fun `the page of an Exercise is easy to read in the dark theme`() =
        assertExercise(darkTheme = true)

    @Test
    fun `merging two Exercises is easy to read in the light theme`() =
        assertMerging(darkTheme = false)

    @Test
    fun `merging two Exercises is easy to read in the dark theme`() =
        assertMerging(darkTheme = true)

    @Test
    fun `logging a Workout is easy to read in the light theme`() = assertLogging(darkTheme = false)

    @Test
    fun `logging a Workout is easy to read in the dark theme`() = assertLogging(darkTheme = true)

    @Test
    fun `labels and notes are easy to read in the light theme`() = assertNotes(darkTheme = false)

    @Test
    fun `labels and notes are easy to read in the dark theme`() = assertNotes(darkTheme = true)

    @Test
    fun `a Superset is easy to read in the light theme`() = assertSuperset(darkTheme = false)

    @Test
    fun `a Superset is easy to read in the dark theme`() = assertSuperset(darkTheme = true)

    @Test
    fun `the Routines are easy to read in the light theme`() = assertRoutines(darkTheme = false)

    @Test
    fun `the Routines are easy to read in the dark theme`() = assertRoutines(darkTheme = true)

    @Test
    fun `the message about a failed write is easy to read in the light theme`() =
        assertNotSaved(darkTheme = false)

    @Test
    fun `the message about a failed write is easy to read in the dark theme`() =
        assertNotSaved(darkTheme = true)

    @Test
    fun `the message about a failed export is easy to read in the light theme`() =
        assertExportFailed(darkTheme = false)

    @Test
    fun `the message about a failed export is easy to read in the dark theme`() =
        assertExportFailed(darkTheme = true)

    @Test
    fun `importing a Backup is easy to read in the light theme`() =
        assertImporting(darkTheme = false)

    @Test
    fun `importing a Backup is easy to read in the dark theme`() = assertImporting(darkTheme = true)

    @Test
    fun `exporting a table is easy to read in the light theme`() =
        assertExportingTable(darkTheme = false)

    @Test
    fun `exporting a table is easy to read in the dark theme`() =
        assertExportingTable(darkTheme = true)

    @Test
    fun `a lost backup folder is easy to read in the light theme`() =
        assertLostFolder(darkTheme = false)

    @Test
    fun `a lost backup folder is easy to read in the dark theme`() =
        assertLostFolder(darkTheme = true)

    private fun assertTabs(darkTheme: Boolean) {
        show(darkTheme) { MonkModeApp() }
        waitFor(hasText(text(R.string.calendar_start_empty)))
        assertEasyToRead()
        // Also with the button that leads back to today
        click(hasContentDescription(text(R.string.calendar_next_month)))
        click(app.activity.isDay(LocalDate.now(PhoneClock).plusMonths(1).withDayOfMonth(15)))
        waitFor(hasText(text(R.string.calendar_future)))
        assertEasyToRead()

        open(Tab.Routines)
        waitFor(hasText(text(R.string.routines_empty)))
        assertEasyToRead()

        open(Tab.Exercises)
        waitFor(hasText(text(R.string.exercises_empty)))
        assertEasyToRead()

        open(Tab.Settings)
        waitFor(hasText(text(R.string.theme_light)) and isSelected())
        assertEasyToRead()
    }

    private fun assertLicenses(darkTheme: Boolean) {
        show(darkTheme) { MonkModeApp() }
        open(Tab.Settings)
        app.onNodeWithText(text(R.string.licenses)).performScrollTo().performClick()
        val library = hasText("androidx.activity:activity".withLineBreaks())
        waitFor(library)
        assertEasyToRead()

        app.onNode(library).performClick()
        waitFor(hasText("Apache License\n", substring = true))
        assertEasyToRead()
    }

    private fun assertCreating(darkTheme: Boolean) {
        show(darkTheme) { MonkModeApp() }
        open(Tab.Exercises)
        app.onNode(hasSetTextAction()).performTextReplacement("Plank")
        val row = hasText(text(R.string.exercises_create, "Plank"))
        waitFor(row)
        assertEasyToRead()

        app.onNode(row).performClick()
        val create = app.onNodeWithText(text(R.string.create_exercise_create))
        create.assertIsEnabled()
        assertEasyToRead()

        app.onNode(hasSetTextAction() and hasText(text(R.string.create_exercise_name)))
            .performTextReplacement("")
        create.assertIsNotEnabled()
        assertEasyToRead()
    }

    private fun assertExercise(darkTheme: Boolean) {
        show(darkTheme) { MonkModeApp() }
        open(Tab.Exercises)
        app.onNode(hasSetTextAction()).performTextReplacement("Plank")
        tap(hasText(text(R.string.exercises_create, "Plank")))
        tap(hasText(text(R.string.create_exercise_create)))
        tap(hasText("Plank") and hasText(text(R.string.exercise_type_weight_and_reps)))
        click(hasText(text(R.string.history_see)))
        waitFor(hasText(text(R.string.history_empty)))
        assertEasyToRead()
        goBack()
        openSheet(R.string.exercise_add_alias)
        assertEasyToRead()
        addText(R.string.exercise_alias, "플랭크")
        openSheet(R.string.exercise_new_tag)
        addText(R.string.exercise_tag, "맨몸")
        // A Tag that is on, and one that is off
        waitFor(hasText("맨몸") and isSelected())
        assertEasyToRead()
        app.onNodeWithText("맨몸").performScrollTo().performClick()
        waitFor(hasText("맨몸") and isNotSelected())
        assertEasyToRead()

        app.onNodeWithText(text(R.string.exercise_delete)).performScrollTo().performClick()
        waitFor(hasText(text(R.string.exercise_delete_question, "Plank")))
        assertEasyToRead()
        val use = ExerciseUse(workouts = 5, sets = 24, lostWorkouts = 2, routines = 3)
        show(darkTheme) { DeleteExerciseDialog("백 스쿼트", use, onConfirm = {}, onClose = {}) }
        waitFor(hasText(text(R.string.exercise_delete_question, "백 스쿼트")))
        assertEasyToRead()
    }

    private fun openSheet(@StringRes button: Int) {
        click(hasText("+ " + text(button)))
        waitFor(hasText(text(R.string.exercise_add)))
    }

    private fun addText(@StringRes label: Int, text: String) {
        val field = hasSetTextAction() and hasText(text(label))
        app.onNode(field).performTextReplacement(text)
        tap(hasText(text(R.string.exercise_add)))
        app.waitUntilDoesNotExist(field, WAIT_LIMIT)
    }

    private fun assertMerging(darkTheme: Boolean) {
        show(darkTheme) { MonkModeApp() }
        open(Tab.Exercises)
        val names = listOf("Leg extension", "Back squat", "Wall sit")
        names.zip(listOf(null, null, R.string.exercise_type_time)).forEach { (name, type) ->
            app.onNode(hasSetTextAction()).performTextReplacement(name)
            tap(hasText(text(R.string.exercises_create, name)))
            if (type != null) tap(hasText(text(type)) and isSelectable())
            tap(hasText(text(R.string.create_exercise_create)))
            app.waitUntilDoesNotExist(hasText(text(R.string.create_exercise)), WAIT_LIMIT)
        }
        tap(hasText("Leg extension"))
        click(hasText(text(R.string.exercise_merge)))
        // One that fits, and one that does not
        waitFor(hasText(text(R.string.merge_other_type)))
        waitFor(hasText("Back squat"))
        assertEasyToRead()

        click(hasText("Back squat"))
        waitFor(hasText(text(R.string.merge_question, "Leg extension", "Back squat")))
        assertEasyToRead()
        click(hasText(text(R.string.cancel)))

        app.onNode(hasSetTextAction() and hasText(text(R.string.exercises_search)))
            .performTextReplacement("Deadlift")
        waitFor(hasText(text(R.string.merge_nothing_found)))
        assertEasyToRead()

        val exercise = newExercise("Leg extension", ExerciseType.Reps, WeightUnit.Kg)
        show(darkTheme) {
            MergeRefusedDialog(MergeResult.WorkoutNotSaved, exercise, onClose = {})
        }
        waitFor(hasText(text(R.string.merge_refused)))
        assertEasyToRead()
    }

    private fun assertLogging(darkTheme: Boolean) {
        val addExercise = hasText(text(R.string.logging_add_exercise))
        val create = hasText(text(R.string.exercises_create, "Plank"))
        val search = hasSetTextAction() and hasText(text(R.string.exercises_search))
        show(darkTheme) { MonkModeApp() }
        // On another date, which says how far away it is
        val date = LocalDate.now(PhoneClock).minusMonths(1).withDayOfMonth(15)
        click(hasContentDescription(text(R.string.calendar_previous_month)))
        click(app.activity.isDay(date))
        waitFor(app.activity.isDay(date) and isSelected())
        tap(hasText(text(R.string.calendar_start_empty)))
        waitFor(hasText(" days ago", substring = true))
        waitFor(addExercise)
        assertEasyToRead()

        app.onNode(search).performTextReplacement("Plank")
        tap(create)
        tap(isSelectable() and hasText(text(R.string.exercise_type_weight_and_time)))
        tap(hasText(text(R.string.create_exercise_create)))
        app.waitUntilDoesNotExist(addExercise, WAIT_LIMIT)

        // A Set with its tick, and one without
        typeInFirstSet(R.string.logging_weight_of_set, R.string.logging_seconds_of_set)
        tap(hasContentDescription(text(R.string.logging_tick_of_set, 1)))
        // With all Sets ticked, the unit is not a button
        assertEasyToRead()

        // So far, the Rest Timer was stopped
        click(hasContentDescription(text(R.string.rest_timer_start_spoken)))
        waitFor(hasContentDescription(text(R.string.rest_timer_stop_spoken)))
        assertEasyToRead()

        tap(hasText(text(R.string.logging_add_set)))
        waitFor(hasContentDescription(text(R.string.logging_tick_of_set, 2)))
        // So that the first Set shows its unit
        tap(hasContentDescription(text(R.string.logging_weight_unit)))
        assertEasyToRead()

        tap(hasText(text(R.string.logging_add_exercise_button)))
        waitFor(search)
        app.onNode(search).performTextReplacement("Elliptical")
        tap(hasText(text(R.string.exercises_create, "Elliptical")))
        tap(isSelectable() and hasText(text(R.string.exercise_type_cardio)))
        tap(hasText(text(R.string.create_exercise_create)))
        app.waitUntilDoesNotExist(addExercise, WAIT_LIMIT)
        typeInFirstSet(
            R.string.logging_speed_of_set,
            R.string.logging_minutes_of_set,
            R.string.logging_incline_of_set
        )
        assertEasyToRead()
        assertFinishing()

        // Used now, so its page says why there is no other type
        open(Tab.Exercises)
        tap(hasText("Plank") and hasText(text(R.string.exercise_type_weight_and_time)))
        waitFor(hasText(text(R.string.exercise_type_fixed)))
        assertEasyToRead()
    }

    private fun assertNotes(darkTheme: Boolean) {
        show(darkTheme) { MonkModeApp() }
        tap(hasText(text(R.string.calendar_start_empty)))
        val search = hasSetTextAction() and hasText(text(R.string.exercises_search))
        waitFor(search)
        app.onNode(search).performTextReplacement("Back squat")
        tap(hasText(text(R.string.exercises_create, "Back squat")))
        tap(hasText(text(R.string.create_exercise_create)))
        app.waitUntilDoesNotExist(hasText(text(R.string.logging_add_exercise)), WAIT_LIMIT)
        typeInFirstSet(R.string.logging_weight_of_set, R.string.logging_reps_of_set)
        click(hasText(text(R.string.logging_add_set)))

        // The label of the second Set comes from the first one, and is offered there
        click(hasContentDescription(text(R.string.menu_of, text(R.string.logging_set_number, 1))))
        write(R.string.logging_label, "와이드")
        closeMenu()
        click(hasContentDescription(text(R.string.menu_of, text(R.string.logging_set_number, 2))))
        waitFor(hasText("와이드") and isNotSelected())
        assertEasyToRead()
        click(hasText("와이드") and isSelectable())
        click(hasText(text(R.string.logging_warm_up_set)))
        write(R.string.logging_note, "벨트 없이")
        waitFor(hasText("와이드") and isSelected())
        assertEasyToRead()
        closeMenu()

        click(hasContentDescription(text(R.string.menu_of, "Back squat")))
        write(R.string.logging_note, "천천히 내려가기")
        assertEasyToRead()
        closeMenu()
        write(R.string.logging_note_of_day, "출장지 헬스장")
        assertEasyToRead()

        click(hasContentDescription(text(R.string.logging_tick_of_set, 1)))
        val warmUp = text(R.string.logging_of_warm_up, 1, text(R.string.logging_tick))
        click(hasContentDescription(warmUp))
        click(hasText(text(R.string.finish)))
        assertBackupOffer()
        waitFor(hasText(text(R.string.workout_edit)))
        assertEasyToRead()
        assertHistory()
    }

    /** With the Workout from [assertNotes]. */
    private fun assertHistory() {
        open(Tab.Exercises)
        tap(hasText("Back squat") and hasText(text(R.string.exercise_type_weight_and_reps)))
        click(hasText(text(R.string.history_see)))
        waitFor(hasText("W · 와이드 · 벨트 없이"))
        assertEasyToRead()
        // Then the row of the Warm-up Set has a date, which is quiet, too
        click(hasContentDescription(text(R.string.logging_weight)) and hasClickAction())
        waitFor(hasText("W · 와이드 · 벨트 없이 · 천천히 내려가기"))
        assertEasyToRead()
    }

    private fun goBack() {
        app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }
        app.waitForIdle()
    }

    private fun write(@StringRes label: Int, text: String) {
        val field = hasSetTextAction() and hasText(text(label))
        waitFor(field)
        app.onNode(field).performTextInput(text)
    }

    private fun closeMenu() {
        val close = hasContentDescription(text(R.string.close))
        click(close)
        app.waitUntilDoesNotExist(close, WAIT_LIMIT)
    }

    /** With the Workout from [assertLogging]. */
    private fun assertFinishing() {
        click(hasContentDescription(text(R.string.menu)))
        waitFor(hasText(text(R.string.workout_menu_delete)))
        assertEasyToRead()
        click(hasText(text(R.string.workout_menu_delete)))
        waitFor(hasText(text(R.string.workout_delete)))
        assertEasyToRead()
        click(hasText(text(R.string.cancel)))

        click(hasText(text(R.string.finish)))
        assertBackupOffer()
        waitFor(hasText(text(R.string.undo)))
        waitFor(hasText(text(R.string.workout_edit)))
        assertEasyToRead()

        val save = hasText(text(R.string.exercise_save))
        click(hasText(text(R.string.workout_save_as_routine)))
        waitFor(save)
        assertEasyToRead()
        click(save)
        app.waitUntilDoesNotExist(save, WAIT_LIMIT)
    }

    /** After the first Finish. */
    private fun assertBackupOffer() {
        waitFor(hasText(text(R.string.backup_offer)))
        assertEasyToRead()
        app.mainClock.advanceTimeBy(1_000)
        click(hasText(text(R.string.backup_not_now)))
        app.waitUntilDoesNotExist(hasText(text(R.string.backup_offer)), WAIT_LIMIT)
    }

    /** Not with a touch. Its ripple never ends here, and it would be measured as the background. */
    private fun click(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun assertSuperset(darkTheme: Boolean) {
        show(darkTheme) { MonkModeApp() }
        tap(hasText(text(R.string.calendar_start_empty)))
        createSuperset("Curls") {
            // The second name is refused first
            nameParts("Preacher", "Preacher")
            click(hasText(text(R.string.create_exercise_create)))
            waitFor(hasText(text(R.string.create_exercise_part_name_taken)))
            assertEasyToRead()
            nameParts("Preacher", "Hammer")
        }
        fillFields(count = 3)
        assertEasyToRead()

        tap(hasText(text(R.string.logging_add_exercise_button)))
        createSuperset("Squats") {
            nameParts("Leg extension", "Back squat")
            click(hasText(text(R.string.create_exercise_same_weight)))
            assertEasyToRead()
        }
        waitFor(hasText("Back squat"), count = 2)
        fillFields(count = 4)
        assertEasyToRead()

        open(Tab.Exercises)
        tap(hasText("Curls") and hasText(text(R.string.exercise_type_superset)))
        waitFor(hasText("Hammer · ", substring = true))
        assertEasyToRead()
    }

    private fun createSuperset(name: String, fillIn: () -> Unit) {
        val search = hasSetTextAction() and hasText(text(R.string.exercises_search))
        waitFor(search)
        app.onNode(search).performTextReplacement(name)
        tap(hasText(text(R.string.exercises_create, name)))
        click(hasText(text(R.string.exercise_type_superset)))
        fillIn()
        click(hasText(text(R.string.create_exercise_create)))
        val addExercise = hasText(text(R.string.logging_add_exercise))
        app.waitUntilDoesNotExist(addExercise, WAIT_LIMIT)
    }

    /** An empty field has only a name for screen readers, which nobody sees. */
    private fun fillFields(count: Int) {
        waitFor(isNumberField(), count)
        repeat(count) { app.onAllNodes(isNumberField())[it].performTextInput("12") }
    }

    private fun nameParts(vararg names: String) = names.forEachIndexed { index, name ->
        val label = text(R.string.create_exercise_part_name, index + 1)
        app.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(name)
    }

    private fun typeInFirstSet(@StringRes vararg labels: Int) = labels.forEach {
        val field = hasSetTextAction() and hasText(text(it, 1))
        waitFor(field)
        app.onNode(field).performTextInput("12")
    }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performClick()
    }

    private fun assertRoutines(darkTheme: Boolean) {
        show(darkTheme) { MonkModeApp() }
        open(Tab.Routines)
        click(hasText(text(R.string.routines_new_button)))
        val create = hasText(text(R.string.routines_create))
        waitFor(create)
        // The button does nothing yet
        assertEasyToRead()
        write(R.string.routine_name, "Bodyweight day")
        assertEasyToRead()
        click(create)
        app.waitUntilDoesNotExist(create, WAIT_LIMIT)

        val search = hasSetTextAction() and hasText(text(R.string.exercises_search))
        listOf("Air squat", "Wall sit").forEach {
            click(hasText(text(R.string.logging_add_exercise_button)))
            waitFor(search)
            app.onNode(search).performTextReplacement(it)
            tap(hasText(text(R.string.exercises_create, it)))
            tap(hasText(text(R.string.create_exercise_create)))
            app.waitUntilDoesNotExist(hasText(text(R.string.logging_add_exercise)), WAIT_LIMIT)
        }
        // One entry with everything, and one with only a number. Without it, nobody would see the name of its field.
        val labels = listOf(
            R.string.routine_target_sets to "4",
            R.string.routine_target_reps to "20–25",
            R.string.logging_note to "천천히 내려가기"
        )
        labels.forEach { (label, text) ->
            val fields = app.onAllNodes(hasSetTextAction() and hasText(text(label)))
            fields[0].performTextReplacement(text)
        }
        // Only one Set in the Workout later, because an empty field shows nothing
        app.onAllNodes(isNumberField() and hasText(text(R.string.routine_target_sets)))[1]
            .performTextReplacement("1")
        assertEasyToRead()

        click(hasContentDescription(text(R.string.menu_of, "Air squat")))
        waitFor(hasText(text(R.string.logging_place, 1, 2)))
        assertEasyToRead()
        click(hasText(text(R.string.routine_remove_entry)))
        waitFor(hasText(text(R.string.undo)))
        assertEasyToRead()

        goBack()
        waitFor(hasText("Bodyweight day") and hasClickAction())
        assertEasyToRead()
        click(hasContentDescription(text(R.string.menu_of, "Bodyweight day")))
        waitFor(hasText(text(R.string.routine_copy)))
        assertEasyToRead()
        click(hasText(text(R.string.routine_delete)))
        waitFor(hasText(text(R.string.routine_delete_question, "Bodyweight day")))
        assertEasyToRead()
        click(hasText(text(R.string.cancel)))
        app.waitUntilDoesNotExist(hasText(text(R.string.cancel)), WAIT_LIMIT)

        open(Tab.Calendar)
        waitFor(hasText(text(R.string.calendar_pick_routine)))
        assertEasyToRead()
        click(hasText("Bodyweight day"))
        typeInFirstSet(R.string.logging_weight_of_set, R.string.logging_reps_of_set)
        // The message is gone, but not for the test: it stays for the length of a double tap
        app.mainClock.advanceTimeBy(1_000)
        assertEasyToRead()
        click(hasText(text(R.string.logging_add_routine_button)))
        waitFor(hasText(text(R.string.logging_add_routine)))
        assertEasyToRead()
    }

    private fun assertNotSaved(darkTheme: Boolean) {
        val writes = WriteQueue()
        runBlocking { writes.run { error("Refused by the test") } }
        val viewModel = NotSavedViewModel(writes)
        show(darkTheme) { NotSavedDialog(viewModel) }
        waitFor(hasText(text(R.string.not_saved)))
        assertEasyToRead()
    }

    private fun assertExportFailed(darkTheme: Boolean) {
        val files = ExportFiles(app.activity).apply { report(ExportFailure.NotSaved) }
        val viewModel = ExportFailedViewModel(files)
        show(darkTheme) { ExportFailedDialog(viewModel) }
        waitFor(hasText(text(R.string.export_failed)))
        assertEasyToRead()
    }

    private fun assertImporting(darkTheme: Boolean) {
        val phone = ImportTestPhone(folder.root)
        val imports = phone.start()
        val viewModel = ImportViewModel(imports)
        show(darkTheme) { ImportDialog(viewModel) }
        imports.read(phone.file(phone.log("Back squat")))
        waitFor(hasText(text(R.string.import_question)))
        assertEasyToRead()

        imports.cancel(imports.step.value!!)
        imports.report(Replacement.Import, ImportProblem.NotKept)
        waitFor(hasText(text(R.string.import_failed)))
        assertEasyToRead()
    }

    private fun assertExportingTable(darkTheme: Boolean) {
        val phone = ImportTestPhone(folder.root)
        val imports = phone.start()
        val viewModel = TableExportViewModel(
            saved = SavedStateHandle(),
            tables = TableMaker(phone.data, imports, phone.clock),
            files = ExportFiles(phone.context),
            imports = imports
        )
        // The color of a sheet
        show(darkTheme) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                TableExport(viewModel, onPlaceChosen = {})
            }
        }
        waitFor(hasText(text(R.string.finish_nothing_ticked)))
        click(hasText(text(R.string.table_dates)))
        waitFor(hasText(text(R.string.table_nothing_in_period)))
        assertEasyToRead()

        // Without a limit, because a date that cannot be chosen is pale
        val title = text(R.string.table_first_date)
        val date = phone.clock.time.toLocalDate()
        show(darkTheme) { ChooseDateDialog(title, date, AllowedDates(), {}, {}) }
        waitFor(hasText(title))
        assertEasyToRead()
    }

    private fun assertLostFolder(darkTheme: Boolean) {
        val phone = BackupTestPhone(folder.root)
        phone.folder.giveAccessBack()
        val lost = BackupStatus(
            folder = ChosenFolder("${phone.address}", "Backups"),
            trouble = BackupTrouble.FolderLost
        )
        runBlocking { phone.settings.changeBackup { lost }.getOrThrow() }
        val backups = phone.start()
        val viewModel = AutomaticBackupViewModel(backups)
        show(darkTheme) { Surface { AutomaticBackupRow(lost, viewModel) } }
        waitFor(hasText(text(R.string.backup_folder_lost)))
        assertEasyToRead()

        backups.report(BackupTrouble.FolderLost)
        show(darkTheme) { AutomaticBackupDialog(viewModel) }
        waitFor(hasText(text(R.string.backup_failed)))
        assertEasyToRead()
    }

    private fun assertEasyToRead() {
        val texts = app.onAllNodes(hasAnyText, useUnmergedTree = true).fetchSemanticsNodes()
        val contrasts = texts.map { it.shownText() to scrollTo(it).contrast() }

        assertTrue(contrasts.isNotEmpty(), "Found no text")
        assertEquals(emptyList(), contrasts.filter { (_, contrast) -> contrast < 4.5f })
    }

    /** A list also has rows at the edge of the screen and below it, with little or nothing to measure. */
    private fun scrollTo(node: SemanticsNode): SemanticsNodeInteraction {
        val sameNode = SemanticsMatcher("is “${node.shownText()}”") { it.id == node.id }
        val text = app.onNode(sameNode, useUnmergedTree = true)
        val now = text.fetchSemanticsNode()
        if (now.boundsInRoot.size != now.size.toSize()) {
            text.performScrollTo()
            // A field with several lines has scrolled only its own text, and not the screen
            if (text.fetchSemanticsNode().boundsInRoot.isEmpty) text.onParent().performScrollTo()
        }
        return text
    }

    /** Most of the picture is background. The color that differs most from it is the one of the text. */
    private fun SemanticsNodeInteraction.contrast(): Float {
        val pixels = captureToImage().toPixelMap().buffer.toList().groupingBy { it }.eachCount()
        val background = Color(pixels.maxBy { it.value }.key)
        return pixels.keys.maxOf { contrast(Color(it), background) }
    }

    private val hasAnyText = SemanticsMatcher("has any text") { it.shownText().isNotEmpty() }

    private fun SemanticsNode.shownText(): String {
        val typed = config.getOrNull(SemanticsProperties.EditableText)
        return config.getOrNull(SemanticsProperties.Text).orEmpty().plus(listOfNotNull(typed))
            .joinToString("")
    }

    private fun show(darkTheme: Boolean, content: @Composable () -> Unit) = app.runOnUiThread {
        app.activity.setContent { MonkModeTheme(darkTheme, content) }
    }

    private fun open(tab: Tab) {
        app.onNode(hasText(text(tab.label)) and isSelectable()).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher, count: Int = 1) =
        app.waitUntilNodeCount(matcher, count, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
