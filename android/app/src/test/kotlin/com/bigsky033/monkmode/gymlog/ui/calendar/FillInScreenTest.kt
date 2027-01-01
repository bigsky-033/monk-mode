package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.app.PhoneClock
import com.bigsky033.monkmode.gymlog.ui.answerBackupOffer
import com.bigsky033.monkmode.gymlog.ui.routines.RoutineRobot
import java.time.LocalDate
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with its real database. */
@Config(qualifiers = "en-w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class FillInScreenTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val robot by lazy { RoutineRobot(app) }

    /** Two dates before today. */
    private val first = LocalDate.now(PhoneClock).minusMonths(1).withDayOfMonth(14)
    private val next = first.plusDays(1)

    private val startDeadliftDay = hasText("Deadlift day") and hasClickAction()

    @Test
    fun `on the next date, a Set from the same Routine only needs one tap`() = with(robot) {
        answerBackupOffer()
        openTab()
        createRoutine("Deadlift day")
        addExercise("Dumbbell shrug")
        field(R.string.routine_target_sets, 0).performTextReplacement("3")
        openTab(R.string.tab_calendar)
        tap(hasContentDescription(text(R.string.calendar_previous_month)))
        settle()

        goTo(first)
        tap(startDeadliftDay)
        // Without a last time, the Target says how many
        waitFor(tick(3))
        number(R.string.logging_weight_of_set, 1).performTextInput("22")
        number(R.string.logging_reps_of_set, 1).performTextInput("15")
        tapTick(1)
        settle()
        tap(R.string.finish)
        waitFor(hasText("22 × 15"))
        settle()

        goTo(next)
        tap(startDeadliftDay)
        waitFor(tick(1))
        waitUntilGone(tick(2))
        number(R.string.logging_weight_of_set, 1).assert(hasText("22"))
        number(R.string.logging_reps_of_set, 1).assert(hasText("15"))
        app.onNode(tick(1)).assertIsOff()
        tapTick(1)
        settle()
        tap(R.string.finish)
        waitFor(hasText("22 × 15"))
    }

    private fun goTo(date: LocalDate) = with(robot) {
        tap(app.activity.isDay(date))
        waitFor(app.activity.isDay(date) and isSelected())
        waitFor(startDeadliftDay)
        settle()
    }

    /** Longer than a double tap. The screen ignores the second one. */
    private fun settle() {
        app.waitForIdle()
        app.mainClock.advanceTimeBy(1_000)
    }

    private fun tapTick(set: Int) {
        settle()
        app.onNode(tick(set)).performClick()
        app.onNode(tick(set)).assertIsOn()
    }

    private fun tick(set: Int): SemanticsMatcher = isToggleable() and
        hasContentDescription(robot.text(R.string.logging_tick_of_set, set))

    private fun number(label: Int, set: Int) =
        app.onNode(hasSetTextAction() and hasText(robot.text(label, set)))
}
