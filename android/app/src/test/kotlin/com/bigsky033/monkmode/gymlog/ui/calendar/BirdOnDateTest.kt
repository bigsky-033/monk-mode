package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.ui.BirdPose
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.birds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
// Texts have their real size
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class BirdOnDateTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val calendar by lazy { CalendarOnScreen(app) }
    private val today get() = calendar.today
    private val lastWorkout get() = today.minusDays(2)

    @Test
    fun `is awake on today, sleeps on every other date, and is not there with a Workout`() {
        show()
        assertEquals(listOf(BirdPose.Awake), app.birds())

        listOf(today.minusDays(1), today.minusDays(40), today.plusDays(1)).forEach {
            calendar.goTo(it)
            assertEquals(listOf(BirdPose.Asleep), app.birds(), "$it")
        }

        calendar.goTo(lastWorkout)
        assertEquals(emptyList(), app.birds())
        calendar.goTo(today)
        app.runOnIdle { calendar.viewModel.startEmpty() }
        app.waitUntil(WAIT_LIMIT) { app.birds().isEmpty() }
    }

    @Test
    fun `with more and more Routines, it goes before anything has to scroll`() = assertGoesInTime()

    @Test
    @Config(fontScale = 2f)
    fun `with more and more Routines in the largest text, too`() = assertGoesInTime()

    /** What the list leaves empty at its end is then higher than the bird. */
    @Test
    @Config(qualifiers = "+h1200dp", fontScale = 3f)
    fun `with more and more Routines in a text above the usual maximum, too`() = assertGoesInTime()

    private fun assertGoesInTime() {
        show()
        val withBird = (0..6).filter { count ->
            if (count > 0) addRoutine(count)
            val hasBird = app.birds().isNotEmpty()
            if (hasBird) assertBelowButtons(hasRoutines = count > 0)
            hasBird
        }

        assertEquals(withBird.indices.toList(), withBird, "It came back")
        assertTrue(withBird.size in 1..6, "With $withBird Routines")
    }

    private fun assertBelowButtons(hasRoutines: Boolean) {
        val bird = app.onNodeWithTag(BirdPose.Awake.name).fetchSemanticsNode().boundsInRoot
        val lastButton = app.onNodeWithText(startEmpty).fetchSemanticsNode().boundsInRoot
        assertTrue(bird.top >= lastButton.bottom, "$bird and $lastButton")
        assertTrue(bird.bottom <= app.onRoot().fetchSemanticsNode().boundsInRoot.bottom, "$bird")
        if (!hasRoutines) return
        val list = app.onNode(hasScrollAction()).fetchSemanticsNode().config
        assertEquals(0f, list[SemanticsProperties.VerticalScrollAxisRange].maxValue())
    }

    private fun addRoutine(number: Int) {
        val name = "Squat day $number"
        calendar.add(Routine(name, name))
        app.waitUntilExactlyOneExists(hasText(name), WAIT_LIMIT)
    }

    @Test
    @Config(qualifiers = "+w780dp-h360dp-land")
    fun `is not there on a phone on its side`() {
        show()
        assertEquals(emptyList(), app.birds())
    }

    @Test
    fun `a swipe goes through it`() {
        show()
        app.onNodeWithTag(BirdPose.Awake.name).assertIsDisplayed()
            .performTouchInput { swipeRight() }

        app.waitUntil(WAIT_LIMIT) {
            app.waitForIdle()
            (calendar.viewModel.state.value as CalendarState.OfDate).date == lastWorkout
        }
    }

    /** Today without a Workout. There is one two days ago. */
    private fun show() {
        calendar.show(others = listOf(Workout(lastWorkout, finished = true)))
        app.runOnIdle { calendar.viewModel.delete(today) }
        app.waitUntilExactlyOneExists(hasText(startEmpty), WAIT_LIMIT)
        app.runOnIdle { calendar.viewModel.message.value?.let(calendar.viewModel::closeMessage) }
        // Longer than a double tap
        app.mainClock.advanceTimeBy(1_000)
    }

    private val startEmpty get() = app.activity.getString(R.string.calendar_start_empty)
}
