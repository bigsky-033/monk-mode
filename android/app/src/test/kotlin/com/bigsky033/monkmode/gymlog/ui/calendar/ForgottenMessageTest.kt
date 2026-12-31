package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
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
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.tick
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
        finish = "Finish"
    )

    @Test
    @Config(qualifiers = "ko")
    fun `says in Korean that it is finished, and Undo opens it again`() = assertUndo(
        ticked,
        message = "지난 운동을 자동으로 완료했습니다",
        undo = "되돌리기",
        finish = "완료"
    )

    @Test
    @Config(qualifiers = "en")
    fun `says in English that it is deleted, and Undo brings it back`() = assertUndo(
        nothingTicked,
        message = "Earlier workout without ticks deleted",
        undo = "Undo",
        finish = "Finish"
    )

    @Test
    @Config(qualifiers = "ko")
    fun `says in Korean that it is deleted, and Undo brings it back`() = assertUndo(
        nothingTicked,
        message = "완료한 세트가 없는 지난 기록을 삭제했습니다",
        undo = "되돌리기",
        finish = "완료"
    )

    @Test
    @Config(qualifiers = "en")
    fun `says in English that a changed one stays as it is`() = assertStays(
        message = "Earlier workout finished automatically",
        undo = "Undo",
        answer = "Can’t undo edited workouts"
    )

    @Test
    @Config(qualifiers = "ko")
    fun `says in Korean that a changed one stays as it is`() = assertStays(
        message = "지난 운동을 자동으로 완료했습니다",
        undo = "되돌리기",
        answer = "그사이 수정한 기록은 되돌리지 못했습니다"
    )

    private fun assertUndo(workout: Workout, message: String, undo: String, finish: String) {
        openWith(workout)

        waitFor(hasText(message))
        tap(hasText(undo))
        app.onNode(hasText(message)).assertDoesNotExist()

        tap(app.activity.isDay(monday))
        waitFor(hasText(finish))
        waitFor(hasText("Plank"))
    }

    private fun assertStays(message: String, undo: String, answer: String) {
        openWith(ticked)
        waitFor(hasText(message))
        val changed = ticked.finish().changeNote("출장지 헬스장")
        runBlocking { workouts.edit(monday) { changed }.getOrThrow() }

        tap(hasText(undo))

        waitFor(hasText(answer))
        app.onNode(hasText(undo)).assertDoesNotExist()
        assertEquals(changed, runBlocking { workouts.observe(monday).first() })
    }

    /** Opens the app on Tuesday, with the [workout] from Monday. */
    private fun openWith(workout: Workout) {
        val catalog = CatalogStore(database, writes)
        runBlocking {
            catalog.save(plank).getOrThrow()
            workouts.edit(monday) { workout }.getOrThrow()
        }
        clock.time = monday.plusDays(1).atTime(10, 0)
        val viewModel = newCalendarViewModel(database, writes, clock)
        app.runOnUiThread { app.activity.setContent { CalendarScreen(onHistory = {}, viewModel) } }
    }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)
}
