package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performScrollTo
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
@Config(qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class SaveAsRoutineTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val robot by lazy { RoutineRobot(app) }

    @Test
    @Config(qualifiers = "+en")
    fun `a Workout becomes a new Routine, which starts on another date, in English`() =
        repeatWorkout("Bodyweight day", "Air squat", "Wall sit", "Bench day", "Target 2 sets")

    @Test
    @Config(qualifiers = "+ko")
    fun `a Workout becomes a new Routine, which starts on another date, in Korean`() =
        repeatWorkout("맨몸 데이", "에어 스쿼트", "월 싯", "벤치 데이", "목표 2세트")

    private fun repeatWorkout(
        routine: String,
        first: String,
        second: String,
        newRoutine: String,
        target: String
    ) = with(robot) {
        answerBackupOffer()
        openTab()
        createRoutine(routine)
        listOf(first, second).forEach { addExercise(it) }
        field(R.string.routine_target_reps, 0).performTextReplacement("20–25")
        openTab(R.string.tab_calendar)
        tap(startWith(routine, first, second))

        typeReps()
        tick(set = 1)
        tapLater(hasText(text(R.string.logging_add_set)))
        tick(set = 2)
        tapLater(hasText(second) and hasClickAction())
        typeReps()
        tick(set = 1)
        tapLater(hasText(text(R.string.finish)))

        waitFor(hasText(text(R.string.finish_done)))
        // It can be in front of the button
        waitUntilGone(hasText(text(R.string.finish_done)))
        tapLater(hasText(text(R.string.workout_save_as_routine)))
        val name = hasSetTextAction() and hasText(text(R.string.routine_name))
        waitFor(name)
        // The sheet is still there after the phone was turned
        app.activityRule.scenario.recreate()
        waitFor(name)
        app.waitForIdle()
        app.onNode(name).performTextInput(newRoutine)
        tap(R.string.exercise_save)
        waitFor(hasText(text(R.string.workout_saved_as_routine)))
        waitUntilGone(hasText(text(R.string.exercise_save)))
        // The user is still at the Workout
        waitFor(hasText(text(R.string.workout_edit)))

        val date = app.activity.isDay(LocalDate.now(PhoneClock).minusMonths(1).withDayOfMonth(15))
        tapLater(hasContentDescription(text(R.string.calendar_previous_month)))
        tapLater(date)
        waitFor(date and isSelected())
        waitFor(startWith(routine, first, second))
        val card = startWith(newRoutine, first, second)
        waitFor(card)
        // Below the calendar, not both of them are in sight
        app.onNode(card).performScrollTo()
        tapLater(card)

        waitFor(titleOf(first))
        waitFor(hasText(target))
        // Closed, below the open one
        waitFor(hasText(second) and hasClickAction())
    }

    /** In the first Set of the open entry. */
    private fun RoutineRobot.typeReps() {
        val reps = hasSetTextAction() and hasText(text(R.string.logging_reps_of_set, 1))
        waitFor(reps)
        app.onNode(reps).performTextInput("25")
    }

    private fun RoutineRobot.tick(set: Int) {
        val tick = isToggleable() and hasContentDescription(text(R.string.logging_tick_of_set, set))
        tapLater(tick)
        app.onNode(tick).assertIsOn()
    }

    /** Longer after the last tap than a double tap. The app ignores the second one of those. */
    private fun RoutineRobot.tapLater(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.mainClock.advanceTimeBy(1_000)
        tap(matcher)
    }

    private fun startWith(routine: String, vararg exercises: String): SemanticsMatcher =
        hasText(routine) and hasText(exercises.joinToString()) and hasClickAction()
}
