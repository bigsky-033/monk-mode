package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.AnnotatedString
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
import org.robolectric.annotation.GraphicsMode

/** Runs the whole app, with its real database. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class FinishTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    @Test
    @Config(qualifiers = "+en")
    fun `finish, undo, finish, edit, delete and undo, in English`() = finishAndDelete(
        finish = "Finish",
        finished = "Workout finished",
        edit = "Edit",
        delete = listOf("Delete workout", "Delete"),
        deleted = "Workout deleted",
        undo = "Undo"
    )

    @Test
    @Config(qualifiers = "+ko")
    fun `finish, undo, finish, edit, delete and undo, in Korean`() = finishAndDelete(
        finish = "완료",
        finished = "운동을 완료했습니다",
        edit = "수정",
        delete = listOf("기록 삭제", "삭제"),
        deleted = "기록을 삭제했습니다",
        undo = "되돌리기"
    )

    private fun finishAndDelete(
        finish: String,
        finished: String,
        edit: String,
        delete: List<String>,
        deleted: String,
        undo: String
    ) {
        startWith("Leg Press")
        node(weight(1)).performTextInput("100")
        node(reps(1)).performTextInput("8")
        node(tick(1)).performClick()
        tap(R.string.logging_add_set)

        tap(finish)
        waitFor(hasText(finished))
        waitFor(hasText("100 × 8"))
        tap(undo)
        node(tick(2)).assertIsOff()

        // Without a second tap that comes too quickly
        settle()
        tap(finish)
        waitFor(hasText("100 × 8"))
        settle()
        tap(edit)
        node(tick(1)).assertIsOn()
        app.onNode(tick(2)).assertDoesNotExist()

        settle()
        node(hasContentDescription(text(R.string.menu))).performClick()
        delete.forEach { tap(it) }
        waitFor(hasText(deleted))
        waitFor(hasText(text(R.string.calendar_start_empty)))
        tap(undo)
        node(tick(1)).assertIsOn()
        node(weight(1)).assert(hasText("100"))
    }

    @Test
    fun `deleting asks first, and names the date`() {
        startWith("Leg Press")
        node(reps(1)).performTextInput("8")
        node(tick(1)).performClick()
        tap(R.string.finish)
        waitFor(hasText(text(R.string.workout_edit)))
        val isDate = isHeading() and hasText("Leg Press").not()
        val date = app.onNode(isDate).fetchSemanticsNode().config[SemanticsProperties.Text]
        settle()
        val question = hasText(text(R.string.workout_delete_question, date.single().text))

        tap(R.string.workout_delete)
        waitFor(question)
        tap(R.string.cancel)

        waitUntilGone(question)
        node(hasText(text(R.string.workout_edit))).assertIsDisplayed()
    }

    /** Longer than a double tap. */
    private fun settle() {
        app.waitForIdle()
        app.mainClock.advanceTimeBy(1_000)
    }

    @Test
    fun `a number that is still being typed counts, and Undo brings everything back`() {
        startWith("Leg Press")
        node(weight(1)).performTextInput("100")
        node(reps(1)).performTextInput("8")
        node(tick(1)).performClick()
        tap(R.string.logging_add_set)
        node(reps(1)).performClick()
        node(reps(1)).performTextInput("12")
        node(reps(1)).assertIsFocused()

        tap(R.string.finish)

        waitFor(hasText("100 × 12"))
        waitUntilGone(tick(2))
        tap(R.string.undo)
        node(tick(1)).assertIsOn()
        node(tick(2)).assertIsOff()
        node(reps(1)).assert(hasText("12"))
        node(reps(2)).assert(hasText("8"))
    }

    @Test
    fun `without a tick, Finish says so and leaves everything as it is`() {
        startWith("Leg Press")
        node(reps(1)).performTextInput("12")

        tap(R.string.finish)

        waitFor(hasText(text(R.string.finish_nothing_ticked)))
        node(reps(1)).assertIsNotFocused().assert(hasText("12"))
        node(tick(1)).assertIsOff()
    }

    @Test
    fun `Finish waits for the number that the user has deleted in a ticked Set`() {
        startWith("Leg Press")
        node(reps(1)).performTextInput("8")
        node(tick(1)).performClick()

        val finish = node(hasText(text(R.string.finish))).fetchSemanticsNode()
        val reps = node(reps(1)).fetchSemanticsNode()
        node(reps(1)).performClick()
        // In the same moment, before the screen shows the empty field
        app.runOnUiThread {
            reps.config[SemanticsActions.SetText].action?.invoke(AnnotatedString(""))
            finish.config[SemanticsActions.OnClick].action?.invoke()
        }

        waitFor(hasText(text(R.string.finish_number_missing)))
        node(reps(1)).assertIsFocused().assert(hasText("8").not())

        node(reps(1)).performTextInput("10")
        tap(R.string.finish)
        waitFor(hasText(repsText(10)))
    }

    @Test
    fun `Finish scrolls to the number that is missing, and the message does not hide it`() {
        startWithLongWorkout()
        node(tick(13)).performScrollTo().performClick()

        // Above what is on screen, and below it
        assertScrollsToMissing(1) { swipeUp() }
        node(reps(1)).performTextInput("8")
        assertScrollsToMissing(13) { swipeDown() }
    }

    @Test
    fun `Finish scrolls to a missing number that only the message would hide`() =
        assertScrollsAboveMessage(7)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "+ko", fontScale = 2f)
    fun `Finish scrolls far enough also for a message with two lines of a large text`() =
        assertScrollsAboveMessage(5)

    private fun assertScrollsAboveMessage(set: Int) {
        startWithLongWorkout()
        node(tick(set)).performScrollTo().performClick()
        node(reps(set)).performTextReplacement("")
        repeat(3) { scrollable().performTouchInput { swipeDown() } }
        val before = node(reps(set)).fetchSemanticsNode().positionInRoot.y

        tap(R.string.finish)

        assertTrue(before > assertAboveMessage(reps(set)))
    }

    private fun assertScrollsToMissing(set: Int, away: TouchInjectionScope.() -> Unit) {
        node(reps(set)).performScrollTo().performTextReplacement("")
        repeat(3) { scrollable().performTouchInput(away) }
        node(reps(set)).assertIsNotDisplayed()

        tap(R.string.finish)

        waitFor(hasText(text(R.string.finish_number_missing)))
        node(reps(set)).assertIsFocused().assertIsDisplayed()
        assertAboveMessage(reps(set))
        app.mainClock.advanceTimeBy(3_000)
    }

    @Test
    fun `a message does not hide the last button of the logging view`() {
        startWithLongWorkout(isTicked = false)
        tap(R.string.finish)
        repeat(3) { scrollable().performTouchInput { swipeUp() } }

        assertAboveMessage(hasText("+ " + text(R.string.logging_add_exercise)))
    }

    /** Each field can scroll, too. */
    private fun scrollable() = app.onAllNodes(hasScrollAction()).onFirst()

    /** Returns where the message starts. */
    private fun assertAboveMessage(matcher: SemanticsMatcher): Float {
        val message = node(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
        val top = message.fetchSemanticsNode().boundsInRoot.top
        val bottom = node(matcher).fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(bottom <= top, "It ends at $bottom, and the message starts at $top")
        return top
    }

    /** 13 Sets with 8 reps. Only the first one has a tick. */
    private fun startWithLongWorkout(isTicked: Boolean = true) {
        startWith("Leg Press")
        node(reps(1)).performTextInput("8")
        if (isTicked) node(tick(1)).performClick()
        repeat(12) {
            app.onNode(hasText(text(R.string.logging_add_set))).performScrollTo().performClick()
        }
    }

    @Test
    fun `turning the phone while another tab opens does not save Undo`() {
        startWith("Leg Press")
        node(reps(1)).performTextInput("8")
        node(tick(1)).performClick()
        tap(R.string.finish)
        waitFor(hasText(text(R.string.undo)))

        app.mainClock.autoAdvance = false
        app.onNode(isSelectable() and hasText(text(R.string.tab_exercises))).performClick()
        // The Calendar is still there, and goes away slowly
        app.mainClock.advanceTimeBy(100)
        app.onNode(hasText(text(R.string.workout_edit))).assertExists()
        activity.recreate()
        app.mainClock.autoAdvance = true

        tap(R.string.tab_calendar)
        waitFor(hasText(text(R.string.workout_edit)))
        app.onNode(hasText(text(R.string.undo))).assertDoesNotExist()
    }

    @Test
    fun `a weight that the user has deleted in a ticked Set is gone after Finish`() {
        startWith("Leg Press")
        node(weight(1)).performTextInput("100")
        node(reps(1)).performTextInput("8")
        node(tick(1)).performClick()

        node(weight(1)).performTextReplacement("")
        tap(R.string.finish)

        waitFor(hasText(repsText(8)))
    }

    private fun repsText(reps: Int) =
        activity.get().resources.getQuantityString(R.plurals.reading_reps, reps, reps)

    @Test
    fun `the date and Finish stay on screen while a long Workout scrolls`() {
        startWith("Leg Press")
        repeat(12) {
            app.onNode(hasText(text(R.string.logging_add_set))).performScrollTo().performClick()
        }
        listOf(1, 13).forEach {
            app.onNode(tick(it)).performScrollTo().assertIsDisplayed()
            app.onNode(isHeading() and hasText("Leg Press").not()).assertIsDisplayed()
            app.onNode(hasText(text(R.string.finish))).assertIsDisplayed()
        }
    }

    @Test
    fun `the second of two quick taps on Undo ticks nothing behind it`() {
        startWith("Leg Press")
        node(reps(1)).performTextInput("8")
        repeat(9) {
            app.onNode(hasText(text(R.string.logging_add_set))).performScrollTo().performClick()
        }
        node(tick(1)).performScrollTo().performClick()
        tap(R.string.finish)
        waitFor(hasText(text(R.string.undo)))
        settle()
        val place = node(hasText(text(R.string.undo))).fetchSemanticsNode().boundsInRoot.center

        app.mainClock.autoAdvance = false
        repeat(2) {
            app.onRoot().performTouchInput { click(place) }
            repeat(3) { app.mainClock.advanceTimeByFrame() }
        }
        app.mainClock.autoAdvance = true

        node(tick(1)).assertIsOn()
        (2..10).forEach { app.onNode(tick(it)).assertIsOff() }
    }

    @Test
    fun `the second of two quick taps on Edit changes nothing in the logging view`() {
        startWith("Leg Press")
        node(reps(1)).performTextInput("8")
        node(tick(1)).performClick()
        // So many that there are also fields where the button is, below the whole month
        (2..6).forEach {
            tap(R.string.logging_add_set)
            node(tick(it)).performClick()
        }
        tap(R.string.finish)
        waitFor(hasText(text(R.string.workout_edit)))
        settle()
        val edit = node(hasText(text(R.string.workout_edit))).fetchSemanticsNode().boundsInRoot
        val place = edit.centerRight - Offset(5f, 0f)

        app.mainClock.autoAdvance = false
        repeat(2) {
            app.onRoot().performTouchInput { click(place) }
            repeat(3) { app.mainClock.advanceTimeByFrame() }
        }
        app.mainClock.autoAdvance = true

        // One of these fields is where the button was
        val fields = (1..6).map { node(weight(it)).assertIsNotFocused() }
        val places = fields.map { it.fetchSemanticsNode().boundsInRoot }
        assertTrue(places.any { place in it }, "$place is not in one of $places")
    }

    @Test
    fun `after a restart, a finished Workout is there for reading, without Undo`() {
        startWith("Leg Press")
        node(reps(1)).performTextInput("8")
        node(tick(1)).performClick()
        tap(R.string.finish)
        waitFor(hasText(text(R.string.undo)))

        activity.recreate()
        waitFor(hasText(text(R.string.undo)))

        activity = activity.endAndRestart()
        waitFor(hasText("Leg Press"))
        app.onNode(hasText(text(R.string.undo))).assertDoesNotExist()
        app.onNode(hasText(text(R.string.finish))).assertDoesNotExist()
    }

    private fun startWith(exercise: String) {
        activity.setup()
        tap(R.string.calendar_start_empty)
        waitFor(hasText(text(R.string.exercises_search)))
        app.onNode(hasSetTextAction() and hasText(text(R.string.exercises_search)))
            .performTextReplacement(exercise)
        node(hasText(text(R.string.exercises_create, exercise))).performClick()
        tap(R.string.create_exercise_create)
        waitUntilGone(hasText(text(R.string.logging_add_exercise)))
        waitFor(hasText(exercise))
    }

    private fun weight(set: Int) = field(R.string.logging_weight_of_set, set)

    private fun reps(set: Int) = field(R.string.logging_reps_of_set, set)

    private fun field(@StringRes label: Int, set: Int) =
        hasSetTextAction() and hasText(text(label, set))

    private fun tick(set: Int) = hasContentDescription(text(R.string.logging_tick_of_set, set))

    private fun tap(@StringRes text: Int) = tap(text(text))

    private fun tap(text: String) {
        node(hasText(text)).performClick()
    }

    private fun node(matcher: SemanticsMatcher) = waitFor(matcher).let { app.onNode(matcher) }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun waitUntilGone(matcher: SemanticsMatcher) =
        app.waitUntilDoesNotExist(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        activity.get().getString(id, *arguments)
}
