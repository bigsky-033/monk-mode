package com.bigsky033.monkmode.gymlog.ui.exercises

import android.view.MotionEvent
import androidx.activity.ComponentDialog
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.ExerciseUse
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
class DeleteExerciseDialogTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private var use by mutableStateOf(many)
    private var confirmed = 0
    private var closed = 0

    @Test
    fun `says how much goes, in English`() = assertSays(
        many to listOf(
            "Delete “백 스쿼트”?",
            "24 sets in 5 workouts will be deleted.",
            "2 workouts have nothing else and will be deleted completely.",
            "It will be removed from 3 routines.",
            "You cannot undo this.",
            "A hidden exercise keeps its sets and routines.",
            "Cancel",
            "Delete"
        ),
        one to listOf(
            "Delete “백 스쿼트”?",
            "1 set in 1 workout will be deleted.",
            "1 workout has nothing else and will be deleted completely.",
            "It will be removed from 1 routine.",
            "You cannot undo this.",
            "A hidden exercise keeps its sets and routines.",
            "Cancel",
            "Delete"
        )
    )

    @Test
    @Config(qualifiers = "ko")
    fun `says how much goes, in Korean`() = assertSays(
        many to listOf(
            "“백 스쿼트” 운동을 삭제할까요?",
            "기록 5개에서 세트 24개가 삭제됩니다.",
            "다른 내용이 없는 기록 2개는 통째로 삭제됩니다.",
            "루틴 3개에서 빠집니다.",
            "삭제한 운동은 되돌릴 수 없습니다.",
            "숨기면 세트와 루틴이 그대로 남습니다.",
            "취소",
            "삭제"
        ),
        one to listOf(
            "“백 스쿼트” 운동을 삭제할까요?",
            "기록 1개에서 세트 1개가 삭제됩니다.",
            "다른 내용이 없는 기록 1개는 통째로 삭제됩니다.",
            "루틴 1개에서 빠집니다.",
            "삭제한 운동은 되돌릴 수 없습니다.",
            "숨기면 세트와 루틴이 그대로 남습니다.",
            "취소",
            "삭제"
        )
    )

    @Test
    fun `leaves out what is zero`() = assertSays(
        ExerciseUse(workouts = 5, sets = 24) to listOf(
            "Delete “백 스쿼트”?",
            "24 sets in 5 workouts will be deleted.",
            "You cannot undo this.",
            "A hidden exercise keeps its sets and routines.",
            "Cancel",
            "Delete"
        ),
        ExerciseUse(routines = 3) to listOf(
            "Delete “백 스쿼트”?",
            "It will be removed from 3 routines.",
            "You cannot undo this.",
            "A hidden exercise keeps its sets and routines.",
            "Cancel",
            "Delete"
        ),
        ExerciseUse() to
            listOf("Delete “백 스쿼트”?", "You cannot undo this.", "Cancel", "Delete")
    )

    /** All texts, so that nothing else is there. */
    private fun assertSays(vararg expected: Pair<ExerciseUse, List<String>>) {
        show()
        expected.forEach { (use, texts) ->
            this.use = use
            val inDialog = hasText("", substring = true) and hasAnyAncestor(isDialog())
            app.waitUntil(WAIT_LIMIT) {
                app.onAllNodes(inDialog, useUnmergedTree = true).fetchSemanticsNodes().size ==
                    texts.size
            }
            texts.forEach { app.onNode(hasText(it) and hasAnyAncestor(isDialog())).assertExists() }
        }
    }

    @Test
    fun `only the button deletes, and the second tap of a double tap answers nothing`() {
        app.mainClock.autoAdvance = false
        show()
        waitByHand("Delete")

        listOf<() -> Unit>({ tap("Delete") }, { tap("Cancel") }, ::tapOutside, ::goBack).forEach {
            it()
            app.mainClock.advanceTimeByFrame()
        }
        assertEquals(0 to 0, confirmed to closed)

        app.mainClock.advanceTimeBy(1_000)
        listOf<() -> Unit>({ tap("Cancel") }, ::tapOutside, ::goBack).forEach {
            it()
            app.mainClock.advanceTimeBy(100)
        }
        assertEquals(0 to 3, confirmed to closed)
        tap("Delete")
        app.mainClock.advanceTimeBy(100)
        assertEquals(1 to 3, confirmed to closed)
    }

    @Test
    fun `new numbers have to be read before they can be confirmed`() {
        app.mainClock.autoAdvance = false
        show()
        waitByHand("Delete")
        app.mainClock.advanceTimeBy(1_000)

        app.runOnUiThread { use = one }
        waitByHand("1 set in 1 workout will be deleted.")
        tap("Delete")
        app.mainClock.advanceTimeBy(100)
        assertEquals(0, confirmed)

        app.mainClock.advanceTimeBy(1_000)
        tap("Delete")
        app.mainClock.advanceTimeBy(100)
        assertEquals(1, confirmed)
    }

    private fun show() = app.runOnUiThread {
        app.activity.setContent {
            DeleteExerciseDialog("백 스쿼트", use, { confirmed++ }, { closed++ })
        }
    }

    /** Nothing else moves the clock when it does not go on by itself. */
    private fun waitByHand(text: String) = app.waitUntil(WAIT_LIMIT) {
        app.mainClock.advanceTimeByFrame()
        app.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(button: String) {
        app.onNode(hasText(button) and hasClickAction()).performClick()
    }

    private fun goBack() = app.runOnUiThread {
        (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
    }

    /** On the screen behind the dialog. */
    private fun tapOutside() = app.runOnUiThread {
        val dialog = ShadowDialog.getLatestDialog()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach {
            dialog.onTouchEvent(MotionEvent.obtain(0, 0, it, -100f, -100f, 0))
        }
    }

    private companion object {
        val many = ExerciseUse(workouts = 5, sets = 24, lostWorkouts = 2, routines = 3)
        val one = ExerciseUse(workouts = 1, sets = 1, lostWorkouts = 1, routines = 1)
    }
}
