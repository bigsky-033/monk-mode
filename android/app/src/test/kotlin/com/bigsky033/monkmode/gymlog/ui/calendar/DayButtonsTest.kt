package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.endAndRestart
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class DayButtonsTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    private val monday = LocalDate.of(2027, 1, 4)
    private val sunday = monday.minusDays(1)
    private val legPress = newExercise("Leg Press", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val legCurl = newExercise("Leg Curl", ExerciseType.WeightAndReps, WeightUnit.Kg)

    // Lazy, because a test with the whole app does not need them
    private val database by lazy { inMemoryDatabase() }
    private val writes = WriteQueue()
    private val clock = TestClock(monday.atTime(18, 0))
    private val workouts by lazy { WorkoutStore(database, writes, clock) }

    @Test
    @Config(qualifiers = "+en")
    fun `the buttons lead to the next dates and back to today, in English`() = assertButtons(
        previous = "Previous day",
        next = "Next day",
        today = "Today",
        dates = listOf("Sunday, January 3", "Monday, January 4", "Tuesday, January 5")
    )

    @Test
    @Config(qualifiers = "+ko")
    fun `the buttons lead to the next dates and back to today, in Korean`() = assertButtons(
        previous = "이전 날짜",
        next = "다음 날짜",
        today = "오늘",
        dates = listOf("1월 3일 일요일", "1월 4일 월요일", "1월 5일 화요일")
    )

    private fun assertButtons(previous: String, next: String, today: String, dates: List<String>) {
        showCalendar()
        val (before, now, after) = dates.map(::hasText)
        waitFor(now)
        app.onNode(hasText(today)).assertDoesNotExist()

        tap(hasContentDescription(previous))
        waitFor(before)
        tap(hasContentDescription(next))
        waitFor(now)
        app.onNode(hasText(today)).assertDoesNotExist()
        tap(hasContentDescription(next))
        waitFor(after)

        tap(hasText(today))
        waitFor(now)
    }

    @Test
    @Config(qualifiers = "+en")
    fun `says in English how far away the date is`() = assertDistances(
        -1L to "Yesterday",
        -7L to "7 days ago",
        1L to "Tomorrow",
        7L to "In 7 days"
    )

    @Test
    @Config(qualifiers = "+ko")
    fun `says in Korean how far away the date is`() = assertDistances(
        -1L to "어제",
        -7L to "7일 전",
        1L to "내일",
        7L to "7일 후"
    )

    @Test
    @Config(qualifiers = "+fr")
    fun `says it in English on a phone in any other language`() =
        assertDistances(-1L to "Yesterday")

    private fun assertDistances(vararg texts: Pair<Long, String>) {
        val viewModel = showCalendar()
        waitFor(isHeading())
        texts.forEach { (days, text) ->
            app.runOnUiThread { viewModel.goTo(monday.plusDays(days)) }
            waitFor(hasText(text))
        }
    }

    @Test
    @Config(qualifiers = "+en")
    fun `a number that is being typed is there again when the user comes back`() {
        save(Workout(monday).add(legPress))
        showCalendar()
        val reps = hasSetTextAction() and hasText("Reps of set 1")
        tap(reps)
        app.onNode(reps).performTextInput("12")
        app.onNode(reps).assertIsFocused()

        tap(hasContentDescription("Previous day"))
        waitFor(hasText("Start empty"))
        tap(hasText("Today"))

        waitFor(reps and hasText("12"))
    }

    @Test
    @Config(qualifiers = "+en")
    fun `every date starts at its top, however far the one before was scrolled`() =
        assertStartsAtTop(isFinished = true, "Delete", before = "Sunday, January 3")

    @Test
    @Config(qualifiers = "+en")
    fun `the same is true for Workouts in progress`() =
        assertStartsAtTop(isFinished = false, "+ Add exercise", before = "Sun, Jan 3")

    private fun assertStartsAtTop(isFinished: Boolean, lastButton: String, before: String) {
        listOf(sunday, monday).forEach { date ->
            val first = Workout(date).add(legPress)
            val long = (1..12).fold(first) { workout, _ -> workout.add(legCurl) }
            save(long.copy(finished = isFinished))
        }
        showCalendar()
        waitFor(hasText(lastButton))
        app.onNode(hasText(lastButton)).performScrollTo()

        tap(hasContentDescription("Previous day"))

        waitFor(hasText(before))
        app.onNode(hasText("Leg Press", substring = true)).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "+en")
    fun `a screen reader says the new date, whatever that date shows`() {
        save(Workout(sunday).add(legPress).copy(finished = true))
        save(Workout(monday).add(legPress))
        showCalendar()

        // Only when it is the same title does the screen reader notice that it has changed
        val ids = listOf("Mon, Jan 4", "Sunday, January 3", "Saturday, January 2").map { date ->
            val title = isHeading() and hasText(date) and isSaidWhenItChanges
            waitFor(title)
            val id = app.onNode(title).fetchSemanticsNode().id
            tap(hasContentDescription("Previous day"))
            id
        }
        assertEquals(1, ids.distinct().size)
    }

    private val isSaidWhenItChanges =
        SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "+en", fontScale = 2f)
    fun `every button fits next to a Workout in progress, in large English`() =
        assertEverythingFits("Finish", "More", "Yesterday", "Today", "Previous day", "Next day")

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "+ko", fontScale = 2f)
    fun `every button fits next to a Workout in progress, in large Korean`() =
        assertEverythingFits("완료", "더 보기", "어제", "오늘", "이전 날짜", "다음 날짜")

    private fun assertEverythingFits(
        finish: String,
        more: String,
        distance: String,
        today: String,
        vararg arrows: String
    ) {
        // It was changed just now, so the app opens on it, and not on today
        save(Workout(sunday).add(legPress))
        showCalendar()
        waitFor(hasText(finish))
        val date = isHeading() and hasText("Leg Press").not()
        val rows = listOf(
            listOf(hasText(distance), hasText(today)) + arrows.map(::hasContentDescription),
            listOf(date, hasText(finish), hasContentDescription(more))
        )

        rows.forEach { row ->
            val places = row.map {
                app.onNode(it).assertIsDisplayed().fetchSemanticsNode().touchBoundsInRoot
            }
            assertEquals(places.sortedBy { it.left }, places)
            places.zipWithNext { one, next -> assertTrue(one.right <= next.left, "$places") }
            assertTrue(places.all { it.left >= 0 && it.right <= 360 && it.width >= 48 }, "$places")
        }
    }

    @Test
    fun `the date stays when the phone is turned, and when Android has ended the app`() {
        activity.setup()
        val today = dateOnScreen()
        tap(hasContentDescription("Previous day"))
        app.waitUntil(WAIT_LIMIT) { dateOnScreen() != today }
        val yesterday = dateOnScreen()

        activity.recreate()
        assertEquals(yesterday, dateOnScreen())

        activity = activity.endAndRestart()
        assertEquals(yesterday, dateOnScreen())
    }

    private fun dateOnScreen(): String {
        waitFor(isHeading())
        val texts = app.onNode(isHeading()).fetchSemanticsNode().config[SemanticsProperties.Text]
        return texts.single().text
    }

    private fun save(workout: Workout) = runBlocking {
        val catalog = CatalogStore(database, writes)
        listOf(legPress, legCurl).forEach { catalog.save(it) }
        workouts.edit(workout.date) { workout }.getOrThrow()
    }

    private fun showCalendar(): CalendarViewModel {
        val catalog = CatalogStore(database, writes)
        val viewModel = CalendarViewModel(SavedStateHandle(), workouts, catalog, clock)
        activity.setup().get().setContent { CalendarScreen(viewModel) }
        return viewModel
    }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)
}
