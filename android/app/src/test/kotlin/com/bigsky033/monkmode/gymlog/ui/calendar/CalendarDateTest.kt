package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class CalendarDateTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val clock = TestClock(LocalDate.of(2027, 1, 4).atTime(23, 59))

    @Test
    @Config(qualifiers = "en")
    fun `shows the date in English`() = assertShows("Monday, January 4")

    @Test
    @Config(qualifiers = "ko")
    fun `shows the date in Korean`() = assertShows("1월 4일 월요일")

    @Test
    @Config(qualifiers = "fr")
    fun `the date is in English on a phone in any other language, like the rest of the app`() =
        assertShows("Monday, January 4")

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "+en")
    fun `the date is short where the long one does not fit, such as next to Finish`() {
        assertShows("Monday, January 4")
        app.runOnIdle { viewModel.goTo(LocalDate.of(2026, 12, 29)) }
        waitFor("Tuesday, December 29")
        viewModel.startEmpty()
        waitFor("Tue, Dec 29")
    }

    @Test
    @Config(qualifiers = "en")
    fun `a Workout in progress on another date says in English how far away that is`() =
        assertDistances("Yesterday", "7 days ago", "Today")

    @Test
    @Config(qualifiers = "ko")
    fun `a Workout in progress on another date says in Korean how far away that is`() =
        assertDistances("어제", "7일 전", "오늘")

    private fun assertDistances(yesterday: String, lastWeek: String, noneToday: String) {
        show()
        val today = LocalDate.of(2027, 1, 4)
        listOf(today.minusDays(1) to yesterday, today.minusDays(7) to lastWeek).forEach {
            val (date, distance) = it
            goTo(date)
            // The calendar above says enough about a date without a Workout, or with a finished one
            app.onNodeWithText(distance).assertDoesNotExist()
            viewModel.startEmpty()
            waitFor(distance)
        }

        goTo(today)
        viewModel.startEmpty()
        waitFor(app.activity.getString(R.string.finish))
        listOf(yesterday, lastWeek, noneToday).forEach {
            app.onNodeWithText(it).assertDoesNotExist()
        }
    }

    private fun goTo(date: LocalDate) {
        app.runOnIdle { viewModel.goTo(date) }
        app.waitUntilExactlyOneExists(app.activity.isDay(date) and isSelected(), WAIT_LIMIT)
    }

    @Test
    @Config(qualifiers = "en")
    fun `the distance is there when the user comes back to a Workout after midnight`() {
        assertShows("Monday, January 4")
        viewModel.startEmpty()
        waitFor("Finish")
        app.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        clock.time = clock.time.plusMinutes(2)
        app.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        waitFor("Yesterday")
        waitFor("Monday, January 4")
    }

    @Test
    @Config(qualifiers = "en")
    fun `shows the new day when the app comes to the front again`() {
        assertShows("Monday, January 4")
        app.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        clock.time = clock.time.plusHours(8)

        app.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        waitFor("Tuesday, January 5")
    }

    @Test
    @Config(qualifiers = "en")
    fun `turning the phone after midnight keeps the date`() {
        assertShows("Monday, January 4")
        clock.time = clock.time.plusHours(8)

        app.activityRule.scenario.recreate()
        show()
        // A new date would come from the database, a moment later
        repeat(20) {
            Thread.sleep(10)
            app.waitForIdle()
        }
        waitFor("Monday, January 4")

        app.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        app.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitFor("Tuesday, January 5")
    }

    @Test
    @Config(qualifiers = "en")
    fun `shows the new day also when the user comes back before the screen has stopped`() {
        val screen = showWithLifecycle()
        waitFor("Monday, January 4")
        clock.time = clock.time.plusHours(8)

        app.runOnUiThread {
            screen.currentState = Lifecycle.State.STARTED
            screen.currentState = Lifecycle.State.RESUMED
        }

        waitFor("Tuesday, January 5")
    }

    @Test
    @Config(qualifiers = "en")
    fun `shows the new day also after back gestures that the user has let go`() {
        val screen = showWithLifecycle()
        waitFor("Monday, January 4")
        viewModel.startEmpty()
        waitFor("Finish")
        // Another screen is above this one, and each gesture shows this one below for a moment
        repeat(2) {
            app.runOnUiThread {
                screen.currentState = Lifecycle.State.CREATED
                screen.currentState = Lifecycle.State.STARTED
                screen.currentState = Lifecycle.State.CREATED
            }
            app.waitForIdle()
        }
        clock.time = clock.time.plusHours(8)

        // The next gesture leads back. The date is there before it ends, so no Set can land in the old Workout.
        app.runOnUiThread { screen.currentState = Lifecycle.State.STARTED }
        waitFor("Tuesday, January 5")
        app.runOnUiThread { screen.currentState = Lifecycle.State.RESUMED }
        app.waitForIdle()
        app.onNodeWithText("Finish").assertDoesNotExist()
    }

    /** Shows the Calendar with a lifecycle that only the test changes. */
    private fun showWithLifecycle(): LifecycleRegistry {
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        app.runOnUiThread {
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
            app.activity.setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    CalendarScreen(onHistory = {}, viewModel)
                }
            }
        }
        return owner.lifecycle
    }

    @Test
    @Config(qualifiers = "en")
    fun `the question to delete a Workout ends when another date is shown`() {
        assertShows("Monday, January 4")
        viewModel.startEmpty()
        waitFor("Finish")
        viewModel.stopAdding()
        val question = "Delete the workout of Monday, January 4?"
        app.onNodeWithContentDescription("Menu").performClick()
        waitFor("Delete workout")
        app.onNodeWithText("Delete workout").performClick()
        waitFor(question)

        app.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        clock.time = clock.time.plusHours(8)
        app.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        waitFor("Tuesday, January 5")
        app.onNodeWithText("Cancel").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en")
    fun `the menu at the top ends when another date is shown`() {
        assertShows("Monday, January 4")
        viewModel.startEmpty()
        waitFor("Finish")
        viewModel.stopAdding()
        app.runOnIdle { viewModel.goTo(LocalDate.of(2027, 1, 3)) }
        waitFor("Sunday, January 3")
        viewModel.startEmpty()
        waitFor("Finish")
        viewModel.stopAdding()
        app.onNodeWithContentDescription("Menu").performClick()
        waitFor("Delete workout")

        app.runOnIdle { viewModel.goTo(LocalDate.of(2027, 1, 4)) }

        waitFor("Monday, January 4")
        app.onNodeWithText("Delete workout").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en")
    fun `a future date only says in English that nothing can be logged`() =
        assertNothingToStart("Tuesday, January 5", "You can’t log a future date.")

    @Test
    @Config(qualifiers = "ko")
    fun `a future date only says in Korean that nothing can be logged`() =
        assertNothingToStart("1월 5일 화요일", "미래 날짜에는 기록할 수 없습니다.")

    private fun assertNothingToStart(date: String, text: String) {
        show()
        val start = hasText(app.activity.getString(R.string.calendar_start_empty))
        app.waitUntilExactlyOneExists(start, WAIT_LIMIT)

        app.runOnUiThread { viewModel.goTo(LocalDate.of(2027, 1, 5)) }

        waitFor(date)
        waitFor(text)
        app.onNode(start).assertDoesNotExist()
    }

    private val viewModel by lazy {
        val database = inMemoryDatabase()
        val writes = WriteQueue()
        val workouts = WorkoutStore(database, writes, clock)
        CalendarViewModel(SavedStateHandle(), workouts, CatalogStore(database, writes), clock)
    }

    private fun assertShows(date: String) {
        show()
        waitFor(date)
    }

    private fun show() = app.runOnUiThread {
        app.activity.setContent { CalendarScreen(onHistory = {}, viewModel) }
    }

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)
}
