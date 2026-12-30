package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsProperties.HideFromAccessibility
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.text.TextLayoutResult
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
import kotlin.test.assertFalse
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
        toWeek = "switch to week view",
        toMonth = "switch to month view",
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
        toWeek = "주간 보기로 전환",
        toMonth = "월간 보기로 전환",
        dates = listOf("12월 28일 월요일", "1월 3일 일요일", "1월 4일 월요일")
    )

    private fun assertControls(
        names: Map<String, String>,
        december: String,
        january: String,
        views: Pair<String, String>,
        toWeek: String,
        toMonth: String,
        dates: List<String>
    ) {
        showCalendar()
        fun button(name: String) = hasContentDescription(names.getValue(name))
        val today = hasText(names.getValue("today"))
        val (month, week) = views.toList()
        // In the week, the new date is said, and a new month comes only with one
        val inMonth = hasStateDescription(month) and isSaidWhenItChanges and doesOnTap(toWeek)
        val inWeek = hasStateDescription(week) and isSaidWhenItChanges.not() and doesOnTap(toMonth)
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

    /** What a screen reader says after "double tap to". */
    private fun doesOnTap(what: String) = SemanticsMatcher("does on a tap: $what") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == what
    }

    @Test
    @Config(qualifiers = "+en")
    fun `a screen reader does not read the weekdays, because every day says its own`() {
        showCalendar()
        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach {
            waitFor(hasText(it) and SemanticsMatcher.keyIsDefined(HideFromAccessibility))
        }
    }

    @Test
    @Config(qualifiers = "+en")
    fun `a screen reader says for each day what can be seen, in English`() = assertSays(
        "Friday, January 1, 2027",
        "Saturday, January 2, 2027, workout",
        "Sunday, January 3, 2027",
        "Monday, January 4, 2027, today, workout"
    )

    @Test
    @Config(qualifiers = "+ko")
    fun `a screen reader says for each day what can be seen, in Korean`() = assertSays(
        "2027년 1월 1일 금요일",
        "2027년 1월 2일 토요일, 운동 기록 있음",
        "2027년 1월 3일 일요일",
        "2027년 1월 4일 월요일, 오늘, 운동 기록 있음"
    )

    private fun assertSays(friday: String, saturday: String, sunday: String, monday: String) {
        listOf(this.monday, this.sunday.minusDays(1)).forEach {
            save(Workout(it).add(legPress).copy(finished = true))
        }
        showCalendar()
        waitFor(hasContentDescription(monday) and isSelected())
        tap(hasContentDescription(sunday))
        waitFor(hasContentDescription(sunday) and isSelected())
        // It says nothing about being selected for all the others
        listOf(friday, saturday, monday).forEach {
            app.onNode(hasContentDescription(it) and hasClickAction()).assert(isSelectable().not())
        }
    }

    @Test
    fun `the second tap of a double tap selects nothing where the days have changed`() {
        showCalendar()
        // At the edge of January. In December, another date is at its place.
        val date = LocalDate.of(2026, 12, 30)
        waitFor(isDay(date))
        val place = app.onNode(isDay(date)).fetchSemanticsNode().boundsInRoot.center
        doubleTap(place, until = isDay(date.withDayOfMonth(15)))

        app.onNode(isDay(date)).assert(isSelected())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "+en", fontScale = 1.3f)
    fun `the second tap of a double tap on Today does not switch the view`() {
        val viewModel = showCalendar()
        waitFor(isDay(monday) and isSelected())
        app.runOnUiThread { viewModel.goTo(sunday) }
        waitFor(isDay(sunday) and isSelected())
        settle()
        // Without the button, there is room for the long name of the month
        waitFor(hasText("Jan 2027"))
        val long = hasText("January 2027") and hasClickAction()
        val button = app.onNode(hasText("Today")).fetchSemanticsNode().boundsInRoot
        val place = button.centerLeft + Offset(8f, 0f)
        doubleTap(place, until = long)

        assertTrue(place in app.onNode(long).fetchSemanticsNode().boundsInRoot)
        app.onNode(long).assert(hasStateDescription("Month view"))
    }

    /** The second tap comes as soon as [until] is on screen. */
    private fun doubleTap(place: Offset, until: SemanticsMatcher) {
        app.mainClock.autoAdvance = false
        app.onRoot().performTouchInput { click(place) }
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeByFrame()
            app.onAllNodes(until).fetchSemanticsNodes().isNotEmpty()
        }
        app.onRoot().performTouchInput { click(place) }
        app.mainClock.autoAdvance = true
        app.waitForIdle()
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
        assertStartsAtTop(isFinished = false, "+ Add exercise", before = "Monday, December 28")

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
        val ids = listOf(
            "Monday, January 4",
            "Sunday, January 3",
            "Saturday, January 2"
        ).map { date ->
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
        assertEverythingFits("Previous week", "Next week", "Today", "Finish", "Menu", " days ago")

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "+ko", fontScale = 2f)
    fun `everything fits next to a Workout in progress, in large Korean`() =
        assertEverythingFits("이전 주", "다음 주", "오늘", "완료", "메뉴", "일 전")

    private fun assertEverythingFits(
        previous: String,
        next: String,
        today: String,
        finish: String,
        menu: String,
        distance: String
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
        val below = hasText(distance, substring = true)
        val rows = listOf(
            listOf(month, hasText(today)) + listOf(previous, next).map(::hasContentDescription),
            date.week.map(::isDay),
            listOf(title, hasText(finish), hasContentDescription(menu)),
            listOf(below, hasText(finish))
        )

        rows.forEach { row ->
            val places = row.map {
                app.onNode(it).assertIsDisplayed().fetchSemanticsNode().touchBoundsInRoot
            }
            assertEquals(places.sortedBy { it.left }, places)
            places.zipWithNext { one, next -> assertTrue(one.right <= next.left, "$places") }
            assertTrue(places.all { it.left >= 0 && it.right <= 360 && it.width >= 48 }, "$places")
            assertTrue(places.all { it.height >= 48 || row[0] in listOf(title, below) }, "$places")
        }
        assertNotCut(hasText("2026", substring = true))
        assertNotCut(title)
        assertNotCut(below)
        date.week.forEach { assertNotCut(hasAnyAncestor(isDay(it))) }
    }

    /** Neither at an edge nor inside a word. */
    private fun assertNotCut(text: SemanticsMatcher) {
        val layouts = mutableListOf<TextLayoutResult>()
        val isText = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)
        app.onNode(isText and text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val lines = (0 until layout.lineCount).map {
            layout.layoutInput.text.substring(layout.getLineStart(it), layout.getLineEnd(it))
        }
        // The width says nothing, because Compose compares it with the room and not with the text
        assertFalse(layout.didOverflowHeight, "$lines")
        assertTrue(lines.dropLast(1).all { it.endsWith(' ') }, "$lines")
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
        activity.setup().get().setContent { CalendarScreen(onHistory = {}, viewModel) }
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
