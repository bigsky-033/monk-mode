package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.isNumberField
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** From Workout to Workout, with the calendar above them. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class CalendarAndWorkoutTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val calendar by lazy { CalendarOnScreen(app, legPress, legCurl) }

    // The month of the first one has six weeks, the one of the second five
    private val november = LocalDate.of(2026, 11, 12)
    private val december = LocalDate.of(2026, 12, 10)
    private val sunday = LocalDate.of(2027, 1, 3)

    private fun finished(date: LocalDate, entries: Int = 1) =
        (1 until entries).fold(Workout(date).add(legPress)) { workout, _ -> workout.add(legCurl) }
            .copy(finished = true)

    private fun showFinished() = calendar.show(
        Workout(calendar.today).add(legPress).entries.single(),
        others = listOf(november, december, sunday).map { finished(it) }
    )

    @Test
    @Config(qualifiers = "+en")
    fun `the arrows lead from Workout to Workout, in English`() =
        assertArrows("Previous workout", "Next workout")

    @Test
    @Config(qualifiers = "+ko")
    fun `the arrows lead from Workout to Workout, in Korean`() =
        assertArrows("이전 운동 기록", "다음 운동 기록")

    private fun assertArrows(previousName: String, nextName: String) {
        val previous = hasContentDescription(previousName)
        val next = hasContentDescription(nextName)
        showFinished()
        app.onNode(previous).assertDoesNotExist()
        app.onNode(next).assertDoesNotExist()

        goTo(sunday)
        app.onNode(next).assertIsEnabled()
        // Two quick taps at the same place, although the months in between are not equally long
        val place = app.onNode(previous).fetchSemanticsNode().boundsInRoot.center
        repeat(2) { app.onRoot().performTouchInput { click(place) } }
        waitFor(november)
        app.onNode(previous).assertIsNotEnabled()
        assertEquals(place, app.onNode(previous).fetchSemanticsNode().boundsInRoot.center)

        val nextPlace = app.onNode(next).fetchSemanticsNode().boundsInRoot.center
        app.onRoot().performTouchInput { click(nextPlace) }
        waitFor(december)
        assertEquals(nextPlace, app.onNode(next).fetchSemanticsNode().boundsInRoot.center)
    }

    @Test
    fun `the second tap of a double tap on Finish does not lead to another date`() {
        val entry = Workout(calendar.today).add(legPress).let {
            val set = it.entries.single().sets.single().id
            legPress.columns.fold(it) { workout, column -> workout.changeValue(set, column, 100) }
                .tick(set, legPress)
        }.entries.single()
        calendar.show(entry, others = listOf(finished(sunday)))
        // With the month on screen already, the title stays in its place, and an arrow comes where Finish was
        app.runOnIdle { calendar.viewModel.switchCalendar() }
        app.waitUntilExactlyOneExists(app.activity.isDay(sunday), WAIT_LIMIT)
        app.mainClock.advanceTimeBy(1_000)
        val finish = app.onNodeWithText(text(R.string.finish)).fetchSemanticsNode().boundsInRoot
        val place = finish.centerRight - Offset(12f, 0f)
        app.onRoot().performTouchInput { click(place) }
        val arrow = hasContentDescription(text(R.string.calendar_previous_workout))
        app.waitUntilExactlyOneExists(arrow, WAIT_LIMIT)
        app.onRoot().performTouchInput { click(place) }

        waitFor(calendar.today)
        assertTrue(place in app.onNode(arrow).fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun `a swipe on a finished Workout leads to the one before or after`() {
        showFinished()
        goTo(sunday)

        app.onNodeWithText("Leg Press", substring = true).performTouchInput {
            swipeRight(startX = 0f, endX = 200f)
        }
        waitFor(december)
        app.onNode(isHeading() and hasText("December", substring = true))
            .performTouchInput { swipeLeft(startX = 200f, endX = 0f) }
        waitFor(sunday)
        // Not on the calendar
        app.onNode(app.activity.isDay(sunday)).performTouchInput {
            swipeRight(startX = center.x, endX = center.x + 200)
        }
        app.waitForIdle()
        waitFor(sunday)
    }

    @Test
    fun `a swipe also counts on the empty space below a short Workout, or below Start empty`() {
        showFinished()
        goTo(sunday)
        swipeRightAtTheBottom()
        waitFor(december)

        goTo(sunday.minusDays(1))
        swipeRightAtTheBottom()
        waitFor(december)
    }

    @Test
    fun `swipes count as quickly as the user makes them, also from a date without a Workout`() {
        showFinished()
        goTo(sunday.minusDays(1))
        swipeRightAtTheBottom()
        waitFor(december)
        // Only a tap could be the second one of a double tap
        app.onNodeWithText("Leg Press", substring = true)
            .performTouchInput { swipeRight(startX = 0f, endX = 200f) }

        waitFor(november)
    }

    @Test
    fun `no swipe leads away from a Workout in progress`() {
        showFinished()
        listOf(isHeading() and hasText("Leg Press"), isNumberField()).forEach {
            app.onAllNodes(it)[0].performTouchInput {
                swipeRight(startX = 0f, endX = 300f)
                swipeLeft(startX = 300f, endX = 0f)
            }
        }
        app.waitForIdle()

        waitFor(calendar.today)
    }

    @Test
    fun `a swipe on Start empty starts nothing`() {
        showFinished()
        goTo(sunday.minusDays(1))
        app.onNodeWithText(text(R.string.calendar_start_empty))
            .performTouchInput { swipeLeft(startX = 200f, endX = 50f) }

        waitFor(sunday)
    }

    @Test
    fun `the calendar stays while a Workout scrolls that has enough room`() {
        calendar.show(others = listOf(finished(sunday, entries = 20)))
        goTo(sunday)
        dragUp(by = 600f)

        app.onNodeWithContentDescription(text(R.string.calendar_previous_month)).assertIsDisplayed()
        app.onNodeWithText("Leg Press", substring = true).assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "+w780dp-h360dp-land")
    fun `on a phone on its side, the calendar goes first, and then the Workout has all the room`() {
        calendar.show(others = listOf(finished(sunday, entries = 20)))
        goTo(sunday)
        val month = app.onNodeWithContentDescription(text(R.string.calendar_previous_month))
        val date = app.onNode(isHeading() and hasText("January", substring = true))
        month.assertIsDisplayed()

        repeat(3) { dragUp(by = 200f) }
        month.assertIsNotDisplayed()
        date.assertIsDisplayed()
        assertEquals(0f, date.fetchSemanticsNode().positionInRoot.y, absoluteTolerance = 20f)
        repeat(12) { dragUp(by = 200f) }
        app.onNodeWithText(text(R.string.workout_delete)).assertIsDisplayed()

        repeat(15) { dragUp(by = -200f) }
        month.assertIsDisplayed()
    }

    /** Until a tap is not the second one of a double tap any more. */
    private fun goTo(date: LocalDate) {
        calendar.goTo(date)
        app.waitForIdle()
        app.mainClock.advanceTimeBy(1_000)
    }

    /** On the lower half of the screen, where the Workout is. */
    private fun dragUp(by: Float) = app.onRoot().performTouchInput {
        val start = if (by > 0) height * 0.95f else height * 0.3f
        down(Offset(center.x, start))
        repeat(20) { moveBy(Offset(0f, -by / 20)) }
        // Without a throw at the end
        advanceEventTime(200)
        up()
    }

    private fun swipeRightAtTheBottom() = app.onRoot().performTouchInput {
        swipe(Offset(50f, height - 20f), Offset(250f, height - 20f))
    }

    private fun waitFor(date: LocalDate) {
        app.waitUntilExactlyOneExists(app.activity.isDay(date) and isSelected(), WAIT_LIMIT)
        app.waitUntil(WAIT_LIMIT) {
            // Only this lets the screen go on
            app.waitForIdle()
            (calendar.viewModel.state.value as CalendarState.OfDate).date == date
        }
    }

    private fun text(@StringRes id: Int) = app.activity.getString(id)
}
