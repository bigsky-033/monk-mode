package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.routines.RoutineRobot
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with its real database. */
@Config(qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class StartFromRoutineScreenTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val robot by lazy { RoutineRobot(app) }

    @Test
    @Config(qualifiers = "+en")
    fun `opening the app, one tap, and the first Set can be ticked, in English`() =
        trainWith("Bodyweight day", "Air squat", "Wall sit")

    @Test
    @Config(qualifiers = "+ko")
    fun `opening the app, one tap, and the first Set can be ticked, in Korean`() =
        trainWith("맨몸 데이", "에어 스쿼트", "월 싯")

    private fun trainWith(routine: String, first: String, second: String) = with(robot) {
        createRoutineWith(routine, first, second) {
            field(R.string.routine_target_sets, 0).performTextReplacement("4")
            field(R.string.routine_target_reps, 0).performTextReplacement("20–25")
            field(R.string.logging_note, 0).performTextReplacement("천천히 내려가기")
        }

        app.activityRule.scenario.recreate()
        tap(startWith(routine, "$first, $second"))

        waitFor(hasText(text(R.string.calendar_started)))
        waitFor(titleOf(first))
        waitFor(hasText(text(R.string.logging_target, "4 × 20–25") + " · 천천히 내려가기"))
        // Closed, below the open one
        waitFor(hasText(second) and hasClickAction())
        // Longer than a double tap. The screen ignores the second one.
        app.mainClock.advanceTimeBy(1_000)
        val reps = hasSetTextAction() and hasText(text(R.string.logging_reps_of_set, 1))
        app.onNode(reps).performTextInput("20")
        val tick = isToggleable() and hasContentDescription(text(R.string.logging_tick_of_set, 1))
        app.onNode(tick).performClick()
        app.onNode(tick).assertIsOn()
        // Newer work is never undone
        waitUntilGone(hasText(text(R.string.undo)))
    }

    @Test
    fun `Undo leads back to the Routines`() = with(robot) {
        createRoutineWith("Bodyweight day", "Air squat")
        tap(startWith("Bodyweight day", "Air squat"))

        tap(R.string.undo)

        waitFor(startWith("Bodyweight day", "Air squat"))
        waitFor(hasText(text(R.string.calendar_start_empty)))
    }

    @Test
    fun `a Routine without Exercises says so`() = with(robot) {
        createRoutineWith("Squat day")

        tap(startWith("Squat day", "0 exercises"))

        waitFor(hasText(text(R.string.logging_add_exercise_button)))
    }

    @Test
    fun `another Routine is added once, also with a quick second tap`() = with(robot) {
        createRoutineWith("Bodyweight day", "Air squat")
        createRoutineWith("Squat day", "Back squat", "Leg extension")
        tap(startWith("Bodyweight day", "Air squat"))
        waitFor(titleOf("Air squat"))
        app.mainClock.advanceTimeBy(1_000)

        tap(R.string.logging_add_routine_button)
        // The sheet is still there after the phone was turned
        app.activityRule.scenario.recreate()
        val card = startWith("Squat day", "Back squat, Leg extension")
        waitFor(card)
        app.onNode(card).performTouchInput { doubleClick() }

        waitFor(hasText(text(R.string.logging_routine_added)))
        waitUntilGone(hasText(text(R.string.logging_add_routine)))
        waitFor(titleOf("Back squat"))
        val names = arrayOf("Leg extension", "Back squat", "Air squat")
        assertEquals(names.reversed(), orderOf(*names))
    }

    @Test
    fun `without any Routine, there is nothing to add`() = with(robot) {
        tap(R.string.calendar_start_empty)
        tap(hasContentDescription(text(R.string.close)))

        waitFor(hasText(text(R.string.logging_add_exercise_button)))
        waitUntilGone(hasText(text(R.string.logging_add_routine_button)))
    }

    /** The Calendar is open then. */
    private fun createRoutineWith(
        name: String,
        vararg exercises: String,
        fillIn: RoutineRobot.() -> Unit = {}
    ) = with(robot) {
        openTab()
        createRoutine(name)
        exercises.forEach { addExercise(it) }
        fillIn()
        openTab(R.string.tab_calendar)
    }

    private fun startWith(routine: String, detail: String): SemanticsMatcher =
        hasText(routine) and hasText(detail) and hasClickAction() and isButton

    /** What a screen reader says after the texts. */
    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    private fun text(@StringRes id: Int, vararg arguments: Any) = robot.text(id, *arguments)
}
