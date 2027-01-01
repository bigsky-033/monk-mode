package com.bigsky033.monkmode.gymlog.ui.history

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.app.PhoneClock
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.openDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Reps
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndReps
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.answerBackupOffer
import com.bigsky033.monkmode.gymlog.ui.endAndRestart
import com.bigsky033.monkmode.gymlog.ui.openDatabaseOfApp
import java.time.LocalDate
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Runs the whole app, with a database that already has Workouts. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "en-w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class SeeHistoryTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private var activity = Robolectric.buildActivity(MainActivity::class.java)
    private val today = LocalDate.now(PhoneClock)
    private val squat = newExercise("Back squat", WeightAndReps, Kg)
    private val airSquat = newExercise("Air squat", Reps, Kg)

    @BeforeTest
    fun train() = runBlocking {
        val file = RuntimeEnvironment.getApplication().getDatabasePath("gym-log.db")
        checkNotNull(file.parentFile).mkdirs()
        val database = openDatabase(file)
        val writes = WriteQueue()
        val catalog = CatalogStore(database, writes)
        val workouts = WorkoutStore(database, writes, TestClock())
        listOf(squat, airSquat).forEach { catalog.save(it).getOrThrow() }
        val before = listOf(
            WorkoutSet("1", listOf(PartValues(10_000, Lb, reps = 5)), performed = true),
            WorkoutSet("2", listOf(PartValues(4_500, Kg, reps = 5)), performed = true),
            WorkoutSet("3", listOf(PartValues(4_600, Kg, reps = 5)), performed = true)
        )
        val lastWeek = today.minusDays(7)
        val finished = Workout(
            date = lastWeek,
            entries = listOf(WorkoutEntry("before", squat.id, before)),
            // Long enough to scroll
            note = "출장지 헬스장\n".repeat(20)
        ).finish()
        workouts.edit(lastWeek) { finished }.getOrThrow()
        fun open(id: String) = listOf(WorkoutSet(id, listOf(PartValues(unit = Kg))))
        val entries = listOf(
            WorkoutEntry("squat", squat.id, open("Set of squat")),
            WorkoutEntry("air squat", airSquat.id, open("Set of air squat"))
        )
        workouts.edit(today) { Workout(today, entries) }.getOrThrow()
        database.close()
    }

    @Test
    fun `opens from the page of an Exercise, sorts, and leads back to the page`() {
        activity.setup()
        tap(hasText("Exercises") and isSelectable())
        tap(hasText("Back squat"))
        tap(hasText(text(R.string.history_see)))
        assertWeights("100 lb", "45 kg", "46 kg")

        tap(hasContentDescription("Weight"))
        assertWeights("46 kg", "100 lb", "45 kg")
        tap(hasContentDescription("Weight"))
        assertWeights("45 kg", "100 lb", "46 kg")

        pressBack()
        waitFor(hasText(text(R.string.history_see)))
        app.onNode(hasText(text(R.string.exercise_hide))).assertExists()
    }

    @Test
    fun `opens from the name of the open entry, and Back leads to the same place`() {
        activity.setup()
        tap(hasText("Air squat") and hasText("0/1"))
        val reps = hasSetTextAction() and hasText(text(R.string.logging_reps_of_set, 1))
        waitFor(reps)
        app.onNode(reps).performScrollTo().performTextInput("25")
        settle()
        val end = scrolled()
        // Now the end of the card is below the screen
        app.onNode(workout).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -20f) }
        settle()
        val place = scrolled()
        assertTrue(place in 1f..<end, "$place of $end")

        tap(nameOf("Air squat"))
        waitFor(hasText(text(R.string.history_empty)))
        pressBack()

        waitFor(nameOf("Air squat"))
        settle()
        app.onNode(reps).assertTextContains("25").assertIsNotFocused()
        assertEquals(place, scrolled())
        // The number is saved, not only on screen
        app.onNode(hasText("Back squat") and hasText("0/1")).assertExists()
        app.waitUntil(WAIT_LIMIT) {
            saved("SELECT reps FROM set_value WHERE set_id = 'Set of air squat'") == "25"
        }
    }

    @Test
    fun `the keyboard starts to close with the tap on the name`() {
        activity.setup()
        val reps = hasSetTextAction() and hasText(text(R.string.logging_reps_of_set, 1))
        tap(reps)
        app.onNode(reps).assertIsFocused()
        settle()

        // The history is only there with the next frame
        app.mainClock.autoAdvance = false
        app.onNode(nameOf("Back squat")).performClick()

        app.onNode(reps).assertIsNotFocused()
    }

    @Test
    fun `two quick taps on the name open one history`() {
        activity.setup()
        waitFor(nameOf("Back squat"))
        settle()
        val place = app.onNode(nameOf("Back squat")).fetchSemanticsNode().boundsInRoot.center
        app.mainClock.autoAdvance = false
        repeat(2) {
            app.onRoot().performTouchInput { click(place) }
            app.mainClock.advanceTimeBy(100)
        }
        app.mainClock.autoAdvance = true
        assertWeights("100 lb", "45 kg", "46 kg")
        pressBack()
    }

    @Test
    fun `two quick taps on an entry that was closed only open it`() {
        activity.setup()
        tap(hasText("Air squat") and hasText("0/1"))
        waitFor(nameOf("Air squat"))
        settle()
        // The first entry stays where it is, so the second tap lands on the name of the open one
        val closed = app.onNode(hasText("Back squat") and hasText("0/1")).performScrollTo()
        settle()
        val place = closed.fetchSemanticsNode().boundsInRoot.run { Offset(left + 40, center.y) }

        app.mainClock.autoAdvance = false
        app.onRoot().performTouchInput { click(place) }
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeByFrame()
            app.onAllNodes(nameOf("Back squat")).fetchSemanticsNodes().isNotEmpty()
        }
        val name = app.onNode(nameOf("Back squat")).fetchSemanticsNode()
        assertTrue(place in name.boundsInRoot, "$place, ${name.boundsInRoot}")
        app.onRoot().performTouchInput { click(place) }
        app.mainClock.autoAdvance = true
        settle()

        app.onNode(nameOf("Back squat")).assertExists()
        tap(nameOf("Back squat"))
        assertWeights("100 lb", "45 kg", "46 kg")
    }

    @Test
    fun `opens from the menu of an entry, and Back leads to the Workout without the menu`() {
        activity.setup()
        tap(hasContentDescription(text(R.string.menu_of, "Back squat")))
        tap(hasText(text(R.string.history_see)))
        assertWeights("100 lb", "45 kg", "46 kg")

        pressBack()
        waitFor(nameOf("Back squat"))
        app.onNode(hasText(text(R.string.history_see))).assertDoesNotExist()
    }

    @Test
    fun `opens from a finished Workout, and Back leads to the same place on the same date`() {
        answerBackupOffer()
        activity.setup()
        tap(hasText("Air squat") and hasText("0/1"))
        val reps = hasSetTextAction() and hasText(text(R.string.logging_reps_of_set, 1))
        waitFor(reps)
        app.onNode(reps).performScrollTo().performTextInput("25")
        tap(hasContentDescription(text(R.string.logging_tick_of_set, 1)))
        tap(hasText(text(R.string.finish)))
        // Only the Workout of last week has this Exercise
        tap(hasContentDescription(text(R.string.calendar_previous_workout)))
        val name = hasContentDescription("Back squat") and isHeading()
        waitFor(name)
        app.onNode(hasText(text(R.string.workout_delete))).performScrollTo()
        settle()
        val places = allScrolled()
        assertTrue(places.last() > 0, "$places")

        app.onNode(name).performSemanticsAction(SemanticsActions.OnClick)
        assertWeights("100 lb", "45 kg", "46 kg")
        pressBack()

        waitFor(name)
        settle()
        assertEquals(places, allScrolled())
    }

    @Test
    fun `leads back to the Workout also after Android has ended the app`() {
        activity.setup()
        tap(hasText("Air squat") and hasText("0/1"))
        tap(nameOf("Air squat"))
        waitFor(hasText(text(R.string.history_empty)))
        settle()

        activity = activity.endAndRestart()

        waitFor(hasText(text(R.string.history_empty)))
        pressBack()
        waitFor(nameOf("Air squat"))
        app.onNode(hasText(text(R.string.history_empty))).assertDoesNotExist()
    }

    /** Only the name of the open entry is a heading that can be tapped. */
    private fun nameOf(exercise: String) = hasText(exercise) and isHeading() and hasClickAction()

    private val workout = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy) and
        hasAnyDescendant(isHeading() and hasClickAction())

    private fun scrolled(): Float = allScrolled().single()

    /** The calendar can be scrolled away together with the Workout. Then the Workout scrolls alone. */
    private fun allScrolled(): List<Float> = app.onAllNodes(workout).fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.VerticalScrollAxisRange].value() }

    private fun saved(sql: String): String = activity.get().openDatabaseOfApp().use { database ->
        database.prepare(sql).use {
            it.step()
            it.getText(0)
        }
    }

    private fun assertWeights(vararg expected: String) {
        val row = hasAnyAncestor(hasScrollToIndexAction())
        fun weights() = app.onAllNodes(row).fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.y }
            // The date is drawn above the other cells, so it comes last
            .map { it.config[SemanticsProperties.Text].first().text }
        app.waitUntil(WAIT_LIMIT) { weights() == expected.toList() }
    }

    private fun pressBack() {
        // Otherwise it would be the second tap of a double tap
        settle()
        app.runOnUiThread { activity.get().onBackPressedDispatcher.onBackPressed() }
        app.waitForIdle()
    }

    private fun settle() {
        app.waitForIdle()
        app.mainClock.advanceTimeBy(1_000)
    }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        settle()
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        activity.get().getString(id, *arguments)
}
