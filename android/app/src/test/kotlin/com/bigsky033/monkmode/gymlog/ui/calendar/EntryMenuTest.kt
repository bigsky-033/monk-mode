package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Moving, removing and swapping an entry on screen. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class EntryMenuTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val airSquat = newExercise("Air squat", ExerciseType.Reps, WeightUnit.Kg)
    private val hipThrust = newExercise("Hip thrust", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val wallSit = newExercise("Wall sit", ExerciseType.Time, WeightUnit.Kg)
    private val calendar by lazy { CalendarOnScreen(app, airSquat, hipThrust, wallSit) }

    /** With as many Sets as there are [reps]. */
    private fun entry(exercise: Exercise, vararg reps: Int) = WorkoutEntry(
        "Entry of ${exercise.name}",
        exercise.id,
        reps.mapIndexed { index, it ->
            WorkoutSet("${exercise.name} $index", listOf(PartValues(reps = it)))
        }
    )

    private val entries = arrayOf(entry(airSquat, 25), entry(hipThrust, 11), entry(wallSit, 60))

    @Test
    fun `the menu stays open while an entry moves, up to the ends of the list`() {
        calendar.show(*entries)
        openMenu(airSquat)
        assertPlace(airSquat, 1)
        action(R.string.logging_move_up).assertIsNotEnabled().assertHeightIsAtLeast(48.dp)

        action(R.string.logging_move_down).performClick()
        assertPlace(airSquat, 2)
        action(R.string.logging_move_up).assertIsEnabled()
        action(R.string.logging_move_down).performClick()
        assertPlace(airSquat, 3)
        action(R.string.logging_move_down).assertIsNotEnabled()
        assertOrder(hipThrust, wallSit, airSquat)

        action(R.string.logging_move_up).performClick()
        assertPlace(airSquat, 2)
        assertOrder(hipThrust, airSquat, wallSit)
        close()
        app.onNode(menuOf(airSquat)).assertIsDisplayed()
    }

    @Test
    fun `an entry that moves far is still on screen`() {
        val twelve = IntArray(12) { 20 }
        calendar.show(entry(airSquat, 25), entry(wallSit, 60), entry(hipThrust, *twelve))
        app.onNode(hasText("Hip thrust")).performScrollTo().performClick()
        openMenu(hipThrust)

        repeat(2) { action(R.string.logging_move_up).performClick() }
        close()
        app.onNode(menuOf(hipThrust)).assertIsDisplayed()

        app.onNode(hasText("Air squat")).performScrollTo().performClick()
        openMenu(airSquat)
        action(R.string.logging_move_down).performClick()
        close()
        app.onNode(menuOf(airSquat)).assertIsDisplayed()
    }

    @Test
    fun `a note that is being typed goes on in its entry when that one moves`() {
        calendar.show(*entries)
        openMenu(airSquat)

        note.performTextInput("천천히")
        action(R.string.logging_move_down).performClick()
        assertPlace(airSquat, 2)
        note.assertIsFocused().performTextInput(" 내려가기")

        note.assertTextContains("천천히 내려가기")
        assertOrder(hipThrust, airSquat, wallSit)
        assertEquals(listOf("", "천천히 내려가기", ""), calendar.saved().entries.map { it.note })
    }

    @Test
    fun `a removed entry comes back at its place with Undo`() {
        calendar.show(*entries)
        val before = calendar.saved()
        app.onNode(hasText("Hip thrust")).performClick()
        openMenu(hipThrust)

        action(R.string.logging_remove_entry).performClick()
        waitFor(hasText(text(R.string.logging_entry_removed)))
        note.assertDoesNotExist()
        assertOrder(airSquat, wallSit)
        // The next one is open now
        app.onNode(menuOf(wallSit)).assertExists()

        app.onNode(hasText(text(R.string.undo))).performClick()
        waitFor(menuOf(hipThrust))
        assertEquals(before, calendar.saved())
    }

    @Test
    fun `the search for a swap ends when another date is shown, and does not come back`() {
        val tomorrow = calendar.today.plusDays(1)
        calendar.show(*entries, others = listOf(Workout(tomorrow)))
        openSearch(airSquat)

        calendar.goTo(tomorrow)
        app.onNode(search).assertDoesNotExist()

        calendar.goTo(calendar.today)
        app.onNode(menuOf(airSquat)).assertExists()
        app.onNode(search).assertDoesNotExist()
        assertOrder(airSquat, hipThrust, wallSit)
    }

    @Test
    fun `after a restart, the search for a swap is only there on the same date`() {
        val tomorrow = calendar.today.plusDays(1)
        calendar.show(others = listOf(Workout(tomorrow, entries.toList())))
        // So the logging view is not there when the app starts on this date
        app.runOnIdle { calendar.viewModel.delete(calendar.today) }
        calendar.goTo(tomorrow)
        openSearch(airSquat)
        app.onNode(search).performTextInput("스쿼트")

        // The date that the user has chosen stays for 5 minutes
        calendar.endAndRestart(minutes = 4)
        app.onNode(search and hasText("스쿼트")).assertExists()

        calendar.endAndRestart(minutes = 6)
        waitFor(hasText(text(R.string.calendar_start_empty)))
        app.onNode(search).assertDoesNotExist()
        calendar.goTo(tomorrow)
        app.onNode(menuOf(airSquat)).assertExists()
        app.onNode(search).assertDoesNotExist()

        // The search for another entry starts anew
        app.runOnIdle { calendar.viewModel.open("Entry of Hip thrust") }
        waitFor(menuOf(hipThrust))
        // Right after the view has changed, it ignores taps
        app.mainClock.advanceTimeBy(1_000)
        openSearch(hipThrust)
        app.onNode(search and hasText("스쿼트")).assertDoesNotExist()
    }

    /** Also what a screen reader says after each move. */
    private fun assertPlace(exercise: Exercise, place: Int) {
        val said = exercise.name + ", " + text(R.string.logging_place, place, 3)
        waitFor(hasContentDescription(said))
        app.onNode(hasContentDescription(said))
            .assertTextContains(text(R.string.logging_place, place, 3))
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.LiveRegion,
                    LiveRegionMode.Polite
                )
            )
    }

    /** On screen as well as in the database. */
    private fun assertOrder(vararg exercises: Exercise) {
        assertEquals(exercises.map { it.id }, calendar.saved().entries.map { it.exerciseId })
        val tops = exercises.map {
            app.onNode(hasText(it.name) and hasAnyAncestor(isDialog()).not())
                .fetchSemanticsNode().positionInRoot.y
        }
        assertEquals(tops.sorted(), tops)
    }

    private val note
        get() = app.onNode(
            hasSetTextAction() and hasText(text(R.string.logging_note)) and
                hasAnyAncestor(isDialog())
        )

    private val search
        get() = hasSetTextAction() and hasText(text(R.string.exercises_search))

    /** For a swap of the entry with this [exercise], which is open. */
    private fun openSearch(exercise: Exercise) {
        openMenu(exercise)
        action(R.string.logging_swap).performClick()
        waitFor(search)
    }

    private fun action(@StringRes text: Int) = app.onNode(hasText(text(text)))

    private fun menuOf(exercise: Exercise) =
        hasContentDescription(text(R.string.menu_of, exercise.name))

    private fun openMenu(exercise: Exercise) {
        app.onNode(menuOf(exercise)).performScrollTo().performClick()
        waitFor(hasText(text(R.string.logging_note)))
    }

    private fun close() {
        val close = hasContentDescription(text(R.string.close))
        app.onNode(close).performClick()
        app.waitUntilDoesNotExist(close, WAIT_LIMIT)
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
