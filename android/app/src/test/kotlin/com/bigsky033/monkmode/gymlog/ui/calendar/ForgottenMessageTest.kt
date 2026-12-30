package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.Test
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** On Tuesday, the user opens the app after a Workout that was forgotten on Monday. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ForgottenMessageTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val monday = LocalDate.of(2027, 1, 4)
    private val clock = TestClock(monday.atTime(18, 0))
    private val workouts = WorkoutStore(database, writes, clock)
    private val plank = newExercise("Plank", ExerciseType.Time, WeightUnit.Kg)

    private val nothingTicked = Workout(monday).add(plank)
    private val ticked = nothingTicked.entries.single().sets.single().let {
        nothingTicked.changeValue(it.id, plank.columns.single(), 60).tick(it.id, plank)
    }

    @Test
    @Config(qualifiers = "en")
    fun `says in English that it is finished, and Undo opens it again`() = assertUndo(
        ticked,
        message = "Earlier workout finished automatically",
        undo = "Undo",
        previous = "Previous day",
        finish = "Finish"
    )

    @Test
    @Config(qualifiers = "ko")
    fun `says in Korean that it is finished, and Undo opens it again`() = assertUndo(
        ticked,
        message = "지난 운동을 자동으로 완료했습니다",
        undo = "되돌리기",
        previous = "이전 날짜",
        finish = "완료"
    )

    @Test
    @Config(qualifiers = "en")
    fun `says in English that it is deleted, and Undo brings it back`() = assertUndo(
        nothingTicked,
        message = "Earlier workout without ticks deleted",
        undo = "Undo",
        previous = "Previous day",
        finish = "Finish"
    )

    @Test
    @Config(qualifiers = "ko")
    fun `says in Korean that it is deleted, and Undo brings it back`() = assertUndo(
        nothingTicked,
        message = "완료한 세트가 없는 지난 기록을 삭제했습니다",
        undo = "되돌리기",
        previous = "이전 날짜",
        finish = "완료"
    )

    private fun assertUndo(
        workout: Workout,
        message: String,
        undo: String,
        previous: String,
        finish: String
    ) {
        val catalog = CatalogStore(database, writes)
        runBlocking {
            catalog.save(plank).getOrThrow()
            workouts.edit(monday) { workout }.getOrThrow()
        }
        clock.time = monday.plusDays(1).atTime(10, 0)
        val viewModel = CalendarViewModel(SavedStateHandle(), workouts, catalog, clock)
        app.runOnUiThread { app.activity.setContent { CalendarScreen(viewModel) } }

        waitFor(hasText(message))
        tap(hasText(undo))
        app.onNode(hasText(message)).assertDoesNotExist()

        tap(hasContentDescription(previous))
        waitFor(hasText(finish))
        waitFor(hasText("Plank"))
    }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)
}
