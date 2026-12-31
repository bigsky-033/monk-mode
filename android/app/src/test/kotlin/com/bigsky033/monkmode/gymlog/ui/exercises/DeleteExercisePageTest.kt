package com.bigsky033.monkmode.gymlog.ui.exercises

import android.view.MotionEvent
import androidx.activity.ComponentDialog
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.RoutineStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.data.tables
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.addSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Deletes an Exercise that is used from its page, with a real database. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class DeleteExercisePageTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val routines = RoutineStore(database, writes)
    private val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val shrug = newExercise("덤벨 슈러그", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val monday = LocalDate.of(2027, 1, 4)
    private var timesClosed = 0

    @Test
    @Config(qualifiers = "en")
    fun `once in a Workout and a Routine, in English`() = assertDeletes(
        times = 1,
        "This also deletes its sets and notes from every workout, " +
            "and removes it from every routine.",
        "2 sets in 1 workout will be deleted.",
        "It will be removed from 1 routine.",
        "A hidden exercise keeps its sets and routines."
    )

    @Test
    @Config(qualifiers = "ko")
    fun `three times each, in Korean`() = assertDeletes(
        times = 3,
        "이 운동의 세트와 메모가 모든 기록에서 삭제되고, 루틴에서도 빠집니다.",
        "기록 3개에서 세트 6개가 삭제됩니다.",
        "루틴 3개에서 빠집니다.",
        "숨기면 세트와 루틴이 그대로 남습니다."
    )

    private fun assertDeletes(times: Int, explanation: String, vararg question: String) {
        use(times)
        val before = tables()
        show()

        app.waitUntilExactlyOneExists(hasText(explanation), WAIT_LIMIT)
        listOf({ tap(R.string.cancel) }, ::goBack, ::tapOutside).forEach { close ->
            ask()
            question.forEach { app.onNode(hasText(it) and isInDialog).assertExists() }
            close()
            app.waitUntilDoesNotExist(isInDialog, WAIT_LIMIT)
        }
        assertEquals(before, tables())
        assertEquals(0, timesClosed)

        ask()
        tap(R.string.exercise_delete)
        app.waitUntilDoesNotExist(hasText(squat.name), WAIT_LIMIT)
        app.waitForIdle()
        assertEquals(1, timesClosed)
        runBlocking {
            assertEquals(listOf(shrug), catalog.observeAll().first())
            assertEquals(times, workouts.observeDates().first().size)
            assertEquals(times, routines.observeAll().first().size)
        }
    }

    private val isInDialog = hasAnyAncestor(isDialog())

    private fun ask() {
        app.onNode(hasText(text(R.string.exercise_delete))).performScrollTo().performClick()
        app.waitUntilExactlyOneExists(hasText(text(R.string.cancel)), WAIT_LIMIT)
        // Until then, it could be the second tap of a double tap
        app.mainClock.advanceTimeBy(1_000)
    }

    private fun tap(@StringRes button: Int) {
        app.onNode(hasText(text(button)) and isInDialog).performClick()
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

    /** With two Sets in each Workout, and always together with the [shrug]. */
    private fun use(times: Int) = runBlocking {
        listOf(squat, shrug).forEach { catalog.save(it).getOrThrow() }
        repeat(times) { index ->
            val date = monday.plusDays(index.toLong())
            val workout = Workout(date).add(squat).add(shrug)
                .let { it.addSet(it.entries.first().id) }
            workouts.edit(date) { workout }.getOrThrow()
            routines.add(newRoutine("스쿼트 데이 $index").add(squat).add(shrug)).getOrThrow()
        }
    }

    private fun show() {
        val viewModel = ExerciseViewModel(squat.id, SavedStateHandle(), catalog)
        app.runOnUiThread {
            app.activity.setContent {
                ExerciseScreen(squat.id, {}, onMerged = {}, onBack = { timesClosed++ }, viewModel)
            }
        }
    }

    private fun tables() = runBlocking {
        writes.run { }
        database.tables()
    }

    private fun text(@StringRes id: Int) = app.activity.getString(id)
}
