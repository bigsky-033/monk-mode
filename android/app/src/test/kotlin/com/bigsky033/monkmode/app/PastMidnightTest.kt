package com.bigsky033.monkmode.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.gymlog.data.GymLogData
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.openDatabase
import com.bigsky033.monkmode.gymlog.data.trainOn
import com.bigsky033.monkmode.gymlog.data.use
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.calendar.isDay
import java.time.Duration
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** Runs the whole app, from the evening of May 14, 2030, until after midnight. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "en-w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class PastMidnightTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private val activity = Robolectric.buildActivity(MainActivity::class.java)
    private val evening = LocalDate.now(PhoneClock)

    @Test
    fun `the first screen has the new day when midnight passes before it is there`() {
        val file = RuntimeEnvironment.getApplication().getDatabasePath("gym-log.db")
        checkNotNull(file.parentFile).mkdirs()
        openDatabase(file).use { GymLogData(it, WriteQueue(), PhoneClock).trainOn(listOf(evening)) }
        activity.create()

        passMidnight()
        activity.start().postCreate(null).resume().visible()

        waitFor(newTitle)
        waitFor(activity.get().isDay(evening.plusDays(1)) and isSelected())
        // The Workout of the evening is the one before, and nobody has to look for it
        tap(hasContentDescription("Previous workout"))
        waitFor(oldTitle)
        tap(hasText("Today"))
        waitFor(newTitle)
    }

    @Test
    fun `an open screen keeps the day, and a Workout starts on the new one`() {
        activity.setup()
        waitFor(oldTitle)

        passMidnight()
        app.waitForIdle()
        waitFor(oldTitle)
        app.onNode(newTitle).assertDoesNotExist()

        tap(hasText("Start empty"))
        waitFor(newTitle)
        waitFor(hasText("Finish"))
        app.waitUntilDoesNotExist(oldTitle, WAIT_LIMIT)
        // Nothing is left behind on the day before
        tap(hasContentDescription("Close"))
        tap(activity.get().isDay(evening))
        waitFor(oldTitle)
        waitFor(hasText("Start empty"))
    }

    private val oldTitle = isHeading() and hasText("Tuesday, May 14")
    private val newTitle = isHeading() and hasText("Wednesday, May 15")

    /** While the phone sleeps. */
    private fun passMidnight() {
        ShadowSystemClock.simulateDeepSleep(Duration.ofHours(6))
        assertEquals(evening.plusDays(1), LocalDate.now(PhoneClock))
    }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        // A screen that has just changed ignores taps
        app.mainClock.advanceTimeBy(1_000)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)
}
