package com.bigsky033.monkmode.gymlog.ui.exercises

import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.MergeResult
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.MergeProblem
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "en")
@RunWith(RobolectricTestRunner::class)
class MergeExerciseDialogTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private var confirmed = 0

    @Test
    fun `names both, and says what happens and that it cannot be undone`() {
        show(exercise("Barbell squat"), exercise("Back squat"))

        app.onNodeWithText("Merge “Barbell squat” into “Back squat”?").assertIsDisplayed()
        app.onNodeWithText(
            "All sets, routine entries, names, tags and the fixed note of “Barbell squat” " +
                "move to “Back squat”, " +
                "and you cannot undo this."
        ).assertIsDisplayed()
        app.onNodeWithText("The parts stay in their order:").assertDoesNotExist()
    }

    @Test
    fun `says which Part becomes which, when their names differ`() {
        val removed = superset("Preacher + Hammer", "Preacher curl", "Hammer")
        show(removed, superset("Preacher curl + Hammer curl", "Preacher", "Hammer"))

        app.onNodeWithText("Preacher curl → Preacher").assertIsDisplayed()
        app.onNodeWithText("Hammer → Hammer").assertIsDisplayed()
    }

    @Test
    fun `does not say it when only the spelling differs`() {
        val removed = superset("Preacher + Hammer", "Preacher", "Hammer")
        show(removed, superset("Preacher curl + Hammer curl", "preacher", "HAMMER"))

        app.onNodeWithText("The parts stay in their order:").assertDoesNotExist()
    }

    @Test
    fun `the second tap of a double tap on an Exercise does not confirm it`() {
        app.mainClock.autoAdvance = false
        setContent(exercise("Barbell squat"), exercise("Back squat"))
        waitByHand("Merge")

        app.onNodeWithText("Merge").performClick()
        app.mainClock.advanceTimeBy(100)
        assertEquals(0, confirmed)

        app.mainClock.advanceTimeBy(1_000)
        app.onNodeWithText("Merge").performClick()
        app.mainClock.advanceTimeBy(100)
        assertEquals(1, confirmed)
    }

    @Test
    fun `gives the right reason for each problem, in English`() = assertReasons(
        "Can’t be merged: it has a different exercise type.",
        "Can’t be merged: the types of its parts, or their order, are different.",
        "Can’t be merged: it has a different number of parts.",
        "Can’t be merged: only one of the two uses the same weight for all parts.",
        "Can’t be merged: parts with the same name are in a different order.",
        "A workout with this exercise has a change that is not final yet. " +
            "Check the calendar, then try again.",
        "A change to a routine with this exercise could not be saved. " +
            "Open the routine, then try again."
    )

    @Test
    @Config(qualifiers = "ko")
    fun `gives the right reason for each problem, in Korean`() = assertReasons(
        "기록 방식이 달라 합칠 수 없습니다.",
        "동작의 기록 방식이나 순서가 달라 합칠 수 없습니다.",
        "동작 수가 달라 합칠 수 없습니다.",
        "한쪽만 모든 동작에 같은 무게를 쓰기 때문에 합칠 수 없습니다.",
        "이름이 같은 동작의 순서가 달라 합칠 수 없습니다.",
        "이 운동이 들어 있는 기록에 아직 확정되지 않은 변경 내용이 있습니다. " +
            "캘린더를 확인한 뒤 다시 시도해 주세요.",
        "이 운동이 들어 있는 루틴에 저장하지 못한 변경 내용이 있습니다. " +
            "루틴을 연 뒤 다시 시도해 주세요."
    )

    private fun assertReasons(vararg reasons: String) {
        val squat = exercise("Back squat")
        val curls = superset("Preacher curl + Hammer curl", "Preacher", "Hammer")
        val refusals = listOf(
            MergeResult.DoesNotFit(MergeProblem.Types) to squat,
            MergeResult.DoesNotFit(MergeProblem.Types) to curls,
            MergeResult.DoesNotFit(MergeProblem.PartCount) to curls,
            MergeResult.DoesNotFit(MergeProblem.SharedWeight) to curls,
            MergeResult.DoesNotFit(MergeProblem.PartOrder) to curls,
            MergeResult.WorkoutNotSaved to squat,
            MergeResult.RoutineNotSaved to squat
        )
        assertEquals(refusals.size, reasons.size)
        refusals.zip(reasons.toList()) { (refusal, exercise), reason ->
            app.runOnUiThread {
                app.activity.setContent { MergeRefusedDialog(refusal, exercise, onClose = {}) }
            }
            app.waitUntilExactlyOneExists(hasText(reason), WAIT_LIMIT)
        }
    }

    @Test
    fun `a double tap on Merge does not close the refusal unread`() {
        var closed = 0
        app.mainClock.autoAdvance = false
        app.runOnUiThread {
            app.activity.setContent {
                val exercise = exercise("Back squat")
                MergeRefusedDialog(MergeResult.WorkoutNotSaved, exercise, onClose = { closed++ })
            }
        }
        waitByHand("OK")

        app.onNodeWithText("OK").performClick()
        app.mainClock.advanceTimeBy(100)
        assertEquals(0, closed)

        app.mainClock.advanceTimeBy(1_000)
        tapOutside()
        app.mainClock.advanceTimeBy(100)
        assertEquals(0, closed)

        app.onNodeWithText("OK").performClick()
        app.mainClock.advanceTimeBy(100)
        assertEquals(1, closed)
    }

    /** On the screen behind the dialog. */
    private fun tapOutside() = app.runOnUiThread {
        val dialog = ShadowDialog.getLatestDialog()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach {
            dialog.onTouchEvent(MotionEvent.obtain(0, 0, it, -100f, -100f, 0))
        }
    }

    /** Nothing else moves the clock when it does not go on by itself. */
    private fun waitByHand(text: String) {
        val node = app.onAllNodes(hasText(text))
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeByFrame()
            node.fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun show(removed: Exercise, into: Exercise) {
        setContent(removed, into)
        app.waitUntilExactlyOneExists(hasText("Merge"), WAIT_LIMIT)
    }

    private fun setContent(removed: Exercise, into: Exercise) = app.runOnUiThread {
        app.activity.setContent {
            MergeExerciseDialog(removed, into, onConfirm = { confirmed++ }, onClose = {})
        }
    }

    private fun exercise(name: String) =
        newExercise(name, ExerciseType.WeightAndReps, WeightUnit.Kg)

    private fun superset(name: String, vararg parts: String) =
        newSuperset(name, parts.map { partOf(ExerciseType.WeightAndReps, WeightUnit.Kg, it) })
}
