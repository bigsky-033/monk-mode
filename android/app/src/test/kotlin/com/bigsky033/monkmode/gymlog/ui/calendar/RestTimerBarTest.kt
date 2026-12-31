package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.app.theme.MonkModeTheme
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.setKeyboard
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class RestTimerBarTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val backSquat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val calendar by lazy { CalendarOnScreen(app, backSquat) }

    @Test
    @Config(qualifiers = "+en")
    fun `it counts from Start to Stop, and says what it is, in English`() = startAndStop(
        start = "Start" to "Start rest timer",
        stop = "Stop" to "Stop rest timer",
        times = listOf(
            "Rest timer: 0 seconds",
            "Rest timer: 1 second",
            "Rest timer: 1 minute 2 seconds"
        )
    )

    @Test
    @Config(qualifiers = "+ko")
    fun `it counts from Start to Stop, and says what it is, in Korean`() = startAndStop(
        start = "시작" to "휴식 타이머 시작",
        stop = "정지" to "휴식 타이머 정지",
        times = listOf("휴식 타이머 0초", "휴식 타이머 1초", "휴식 타이머 1분 2초")
    )

    private fun startAndStop(
        start: Pair<String, String>,
        stop: Pair<String, String>,
        times: List<String>
    ) {
        calendar.show(entry())
        val (zero, second, minute) = times
        val startButton = hasText(start.first) and hasContentDescription(start.second)
        val stopButton = hasText(stop.first) and hasContentDescription(stop.second)
        waitFor(hasText(zero))
        settle()
        app.onNode(startButton).assertHeightIsAtLeast(48.dp).performClick()

        waitFor(stopButton)
        waitFor(hasText(zero))
        calendar.pass(seconds = 1)
        waitFor(hasText(second))
        calendar.pass(seconds = 61)
        waitFor(hasText(minute))

        settle()
        app.onNode(stopButton).assertHeightIsAtLeast(48.dp).performClick()
        waitFor(hasText(zero))
        waitFor(startButton)
    }

    /** TalkBack says a new description or state each time, also while the user listens to something else on it. */
    @Test
    fun `a screen reader is not interrupted each second`() {
        calendar.show(entry())
        start()
        calendar.pass(seconds = 5)

        val time = app.onNode(hasText(spokenTime(5))).fetchSemanticsNode()

        val loud = listOf(
            SemanticsProperties.LiveRegion,
            SemanticsProperties.ContentDescription,
            SemanticsProperties.StateDescription
        )
        val nodes = generateSequence(time) { it.parent }
        assertEquals(
            emptyList(),
            nodes.flatMap { node ->
                loud.filter { it in node.config }
            }.toList()
        )
    }

    @Test
    fun `it is there for a Workout in progress on any date, and for nothing else`() {
        val yesterday = calendar.today.minusDays(1)
        val finished = calendar.today.minusDays(2)
        calendar.show(
            entry(),
            others = listOf(
                noted(yesterday),
                Workout(finished, listOf(entry("b")), finished = true)
            )
        )
        waitFor(startButton)

        calendar.goTo(yesterday)
        waitFor(startButton)
        listOf(finished, calendar.today.minusDays(3), calendar.today.plusDays(1)).forEach {
            calendar.goTo(it)
            app.waitUntilDoesNotExist(startButton, WAIT_LIMIT)
        }
    }

    @Test
    fun `there is one for all dates, and it goes on after a restart`() {
        val yesterday = calendar.today.minusDays(1)
        calendar.show(entry(), others = listOf(noted(yesterday)))
        start()
        calendar.goTo(yesterday)
        calendar.pass(seconds = 7)
        waitFor(hasText(spokenTime(7)))

        calendar.endAndRestart(minutes = 0)

        waitFor(stopButton)
        waitFor(hasText(spokenTime(7)))
    }

    @Test
    fun `the second tap of a double tap does not stop it`() {
        calendar.show(entry())
        waitFor(startButton)
        settle()
        app.mainClock.autoAdvance = false
        app.onNode(startButton).performClick()
        advanceUntil(stopButton)

        app.onNode(stopButton).performClick()
        app.mainClock.autoAdvance = true
        calendar.pass(seconds = 3)
        waitFor(hasText(spokenTime(3)))

        settle()
        app.onNode(stopButton).performClick()
        waitFor(startButton)
    }

    @Test
    fun `the next rest can start right after Stop`() {
        calendar.show(entry())
        start()
        settle()
        app.mainClock.autoAdvance = false
        app.onNode(stopButton).performClick()
        advanceUntil(startButton)

        // A bit longer than a double tap
        app.mainClock.advanceTimeBy(400)
        app.onNode(startButton).performClick()

        app.mainClock.autoAdvance = true
        waitFor(stopButton)
    }

    /** The message was where the button is now. */
    @Test
    fun `the second tap of a double tap on Undo does not stop it`() {
        calendar.show(entry())
        start()
        app.runOnIdle { calendar.viewModel.finish() }
        val undo = hasText(text(R.string.undo))
        waitFor(undo)
        settle()
        app.mainClock.autoAdvance = false
        app.onNode(undo).performClick()
        advanceUntil(stopButton)

        app.onNode(stopButton).performClick()

        app.mainClock.autoAdvance = true
        calendar.pass(seconds = 3)
        waitFor(hasText(spokenTime(3)))
    }

    @Test
    fun `a tap right after the keyboard has closed does not stop it`() {
        calendar.show(entry())
        start()
        app.setKeyboard(isOpen = true)
        settle()
        app.mainClock.autoAdvance = false
        app.setKeyboard(isOpen = false)
        app.mainClock.advanceTimeBy(200)

        app.onNode(stopButton).performClick()

        app.mainClock.autoAdvance = true
        calendar.pass(seconds = 3)
        waitFor(hasText(spokenTime(3)))
    }

    private fun advanceUntil(matcher: SemanticsMatcher) = app.waitUntil(WAIT_LIMIT) {
        app.mainClock.advanceTimeByFrame()
        app.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `it covers neither the note of the day nor a message`() = assertNothingCovered()

    @Test
    @Config(fontScale = 2f)
    fun `it covers nothing with the largest text either`() = assertNothingCovered()

    @Test
    @Config(qualifiers = "+w640dp-h300dp-land")
    fun `it covers nothing on a low screen either`() = assertNothingCovered()

    private fun assertNothingCovered() {
        calendar.show(entry(sets = 5))
        waitFor(startButton)
        val bar = app.onNode(startButton).fetchSemanticsNode().boundsInRoot
        val note = hasSetTextAction() and hasText(text(R.string.logging_note_of_day))
        app.onNode(note).performScrollTo().assertIsDisplayed()
        assertTrue(app.onNode(note).fetchSemanticsNode().boundsInRoot.bottom <= bar.top)

        app.runOnIdle { calendar.viewModel.deleteSet("a 4") }
        val undo = hasText(text(R.string.undo))
        waitFor(undo)
        assertTrue(app.onNode(undo).fetchSemanticsNode().boundsInRoot.bottom <= bar.top)
        assertEquals(bar, app.onNode(startButton).fetchSemanticsNode().boundsInRoot)
        app.onNode(startButton).assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `it is soft blue only while it runs, in the light theme`() = assertColors(darkTheme = false)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `it is soft blue only while it runs, in the dark theme`() = assertColors(darkTheme = true)

    private fun assertColors(darkTheme: Boolean) {
        lateinit var colors: ColorScheme
        calendar.show(entry())
        calendar.showAgain { content ->
            MonkModeTheme(darkTheme) {
                colors = MaterialTheme.colorScheme
                content()
            }
        }
        waitFor(startButton)
        assertEquals(colors.surfaceContainer, cornerOfBar())
        start()
        assertEquals(colors.primaryContainer, cornerOfBar())
        settle()
        app.onNode(stopButton).performClick()
        waitFor(startButton)
        assertEquals(colors.surfaceContainer, cornerOfBar())
    }

    /** The bar is the last thing on the screen. */
    private fun cornerOfBar() = app.onRoot().captureToImage().toPixelMap().let {
        it[0, it.height - 1]
    }

    @Test
    fun `it stays above the keyboard of an upright phone`() {
        startInWholeApp()

        app.setKeyboard(isOpen = true)

        val bar = app.onNode(startButton).assertIsDisplayed().fetchSemanticsNode()
        assertTrue(bar.boundsInRoot.bottom <= 640 - 300)
    }

    @Test
    @Config(qualifiers = "+w640dp-h400dp-land")
    fun `it makes room for the number above the keyboard of a phone on its side`() {
        startInWholeApp()
        app.onNode(startButton).assertIsDisplayed()

        app.setKeyboard(isOpen = true)
        app.onNode(startButton).assertDoesNotExist()

        app.setKeyboard(isOpen = false)
        app.onNode(startButton).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "+h180dp")
    fun `it is also there in a small window`() {
        calendar.show(entry())
        waitFor(startButton)
        app.onNode(startButton).assertIsDisplayed()
        app.onNode(hasText(text(R.string.finish))).assertIsDisplayed()
    }

    /** Only there, the keyboard takes its room away from the screen. */
    private fun startInWholeApp() {
        val start = hasText(text(R.string.calendar_start_empty))
        waitFor(start)
        app.onNode(start).performScrollTo().performClick()
        val search = hasSetTextAction() and hasText(text(R.string.exercises_search))
        waitFor(search)
        app.onNode(search).performTextReplacement("Back squat")
        val create = hasText(text(R.string.exercises_create, "Back squat"))
        waitFor(create)
        app.onNode(create).performClick()
        app.onNode(hasText(text(R.string.create_exercise_create))).performScrollTo().performClick()
        app.waitUntilDoesNotExist(search, WAIT_LIMIT)
        waitFor(startButton)
    }

    private fun entry(id: String = "a", sets: Int = 1) = WorkoutEntry(
        id = id,
        exerciseId = backSquat.id,
        sets = List(sets) {
            WorkoutSet("$id $it", listOf(PartValues(6_250, WeightUnit.Kg, 5)), performed = true)
        }
    )

    /** With only a note, it stays in progress, although it was forgotten. */
    private fun noted(date: LocalDate) = Workout(date, note = "출장지 헬스장")

    private val startButton get() = hasContentDescription(text(R.string.rest_timer_start_spoken))
    private val stopButton get() = hasContentDescription(text(R.string.rest_timer_stop_spoken))

    private fun start() {
        waitFor(startButton)
        settle()
        app.onNode(startButton).performClick()
        waitFor(stopButton)
    }

    private fun spokenTime(seconds: Int): String {
        val time = app.activity.resources.getQuantityString(
            R.plurals.spoken_seconds,
            seconds,
            seconds
        )
        return text(R.string.rest_timer_time, time)
    }

    /** Longer than a double tap. */
    private fun settle() {
        app.waitForIdle()
        app.mainClock.advanceTimeBy(1_000)
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
