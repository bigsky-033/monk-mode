package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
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
import com.bigsky033.monkmode.gymlog.domain.week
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
class CalendarCardTest {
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
    fun `every control does what it says, in English`() = assertControls(
        names = mapOf(
            "previousMonth" to "Previous month",
            "nextMonth" to "Next month",
            "previousWeek" to "Previous week",
            "nextWeek" to "Next week",
            "today" to "Today"
        ),
        december = "December 2026",
        january = "January 2027",
        views = "Month view" to "Week view",
        dates = listOf("Monday, December 28", "Sunday, January 3", "Monday, January 4")
    )

    @Test
    @Config(qualifiers = "+ko")
    fun `every control does what it says, in Korean`() = assertControls(
        names = mapOf(
            "previousMonth" to "이전 달",
            "nextMonth" to "다음 달",
            "previousWeek" to "이전 주",
            "nextWeek" to "다음 주",
            "today" to "오늘"
        ),
        december = "2026년 12월",
        january = "2027년 1월",
        views = "월간 보기" to "주간 보기",
        dates = listOf("12월 28일 월요일", "1월 3일 일요일", "1월 4일 월요일")
    )

    private fun assertControls(
        names: Map<String, String>,
        december: String,
        january: String,
        views: Pair<String, String>,
        dates: List<String>
    ) {
        showCalendar()
        fun button(name: String) = hasContentDescription(names.getValue(name))
        val today = hasText(names.getValue("today"))
        val (inMonth, inWeek) = views.toList().map(::hasStateDescription)
        val (lastWeek, yesterday, now) = dates.map(::hasText)
        waitFor(now)
        waitFor(hasText(january) and inMonth)
        app.onNode(today).assertDoesNotExist()

        // Another month selects nothing
        tap(button("previousMonth"))
        waitFor(hasText(december) and inMonth)
        waitFor(now)
        tap(button("nextMonth"))
        waitFor(hasText(january))
        app.onNode(today).assertDoesNotExist()
        tap(button("previousMonth"))
        tap(today)
        waitFor(hasText(january))

        // The day before
        tap(isDay(sunday))
        waitFor(yesterday)
        tap(today)
        waitFor(now)

        tap(hasText(january))
        waitFor(hasText(january) and inWeek)
        app.onNode(isDay(sunday)).assertDoesNotExist()
        // The same weekday
        tap(button("previousWeek"))
        waitFor(lastWeek)
        waitFor(hasText(december) and inWeek)
        tap(button("nextWeek"))
        waitFor(now)
        tap(hasText(january))
        waitFor(hasText(january) and inMonth)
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

        tap(hasContentDescription("Previous week"))
        waitFor(hasText("Start empty"))
        tap(hasText("Today"))

        waitFor(reps and hasText("12"))
    }

    @Test
    @Config(qualifiers = "+en")
    fun `every date starts at its top, however far the one before was scrolled`() =
        assertStartsAtTop(isFinished = true, "Delete", before = "Monday, December 28")

    @Test
    @Config(qualifiers = "+en")
    fun `the same is true for Workouts in progress`() =
        assertStartsAtTop(isFinished = false, "+ Add exercise", before = "Mon, Dec 28")

    private fun assertStartsAtTop(isFinished: Boolean, lastButton: String, before: String) {
        val lastWeek = monday.minusWeeks(1)
        listOf(lastWeek, monday).forEach { date ->
            val first = Workout(date).add(legPress)
            val long = (1..12).fold(first) { workout, _ -> workout.add(legCurl) }
            save(long.copy(finished = isFinished))
        }
        val viewModel = showCalendar()
        waitFor(hasText(lastButton))
        app.onNode(hasText(lastButton)).performScrollTo()

        app.runOnUiThread { viewModel.goTo(lastWeek) }

        waitFor(hasText(before))
        app.onNode(hasText("Leg Press", substring = true)).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "+en")
    fun `a screen reader says the new date, whatever that date shows`() {
        save(Workout(sunday).add(legPress).copy(finished = true))
        save(Workout(monday).add(legPress))
        val viewModel = showCalendar()
        val days = generateSequence(sunday) { it.minusDays(1) }.iterator()

        // Only when it is the same title does the screen reader notice that it has changed
        val ids = listOf("Mon, Jan 4", "Sunday, January 3", "Saturday, January 2").map { date ->
            val title = isHeading() and hasText(date) and isSaidWhenItChanges
            waitFor(title)
            val id = app.onNode(title).fetchSemanticsNode().id
            app.runOnUiThread { viewModel.goTo(days.next()) }
            id
        }
        assertEquals(1, ids.distinct().size)
    }

    private val isSaidWhenItChanges =
        SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "+en", fontScale = 2f)
    fun `everything fits next to a Workout in progress, in large English`() =
        assertEverythingFits("Previous week", "Next week", "Today", "Finish", "Menu")

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "+ko", fontScale = 2f)
    fun `everything fits next to a Workout in progress, in large Korean`() =
        assertEverythingFits("이전 주", "다음 주", "오늘", "완료", "메뉴")

    private fun assertEverythingFits(
        previous: String,
        next: String,
        today: String,
        finish: String,
        menu: String
    ) {
        // The longest name of a month and of a day
        val date = LocalDate.of(2026, 9, 30)
        save(Workout(date).add(legPress))
        val viewModel = showCalendar()
        waitFor(isHeading())
        app.runOnUiThread { viewModel.goTo(date) }
        waitFor(hasText(finish))
        val month = hasClickAction() and hasText("2026", substring = true)
        val title = isHeading() and hasText("Leg Press").not()
        val rows = listOf(
            listOf(month, hasText(today)) + listOf(previous, next).map(::hasContentDescription),
            date.week.map(::isDay),
            listOf(title, hasText(finish), hasContentDescription(menu))
        )

        rows.forEach { row ->
            val places = row.map {
                app.onNode(it).assertIsDisplayed().fetchSemanticsNode().touchBoundsInRoot
            }
            assertEquals(places.sortedBy { it.left }, places)
            places.zipWithNext { one, next -> assertTrue(one.right <= next.left, "$places") }
            assertTrue(places.all { it.left >= 0 && it.right <= 360 && it.width >= 48 }, "$places")
            assertTrue(places.all { it.height >= 48 || row[0] == title }, "$places")
        }
    }

    @Test
    fun `the date stays when the phone is turned, and when Android has ended the app`() {
        activity.setup()
        val today = dateOnScreen()
        tap(hasContentDescription("Previous month"))
        settle()
        tap(isDay(LocalDate.now().minusMonths(1).withDayOfMonth(15)))
        app.waitUntil(WAIT_LIMIT) { dateOnScreen() != today }
        val chosen = dateOnScreen()

        activity.recreate()
        assertEquals(chosen, dateOnScreen())

        activity = activity.endAndRestart()
        assertEquals(chosen, dateOnScreen())
    }

    /** Until a tap is not the second one of a double tap any more. */
    private fun settle() {
        app.waitForIdle()
        app.mainClock.advanceTimeBy(1_000)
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

    private fun isDay(date: LocalDate) = activity.get().isDay(date)

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)
}
