package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.unit.IntOffset
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.app.theme.MonkModeTheme
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** On a screen with xxhdpi. */
private const val PIXELS_OF_DP = 3

/** What nobody could see any more if it had the wrong color. It says nothing about the exact picture. */
@OptIn(ExperimentalTestApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// With fewer pixels, no part of a thin number has its full color
@Config(qualifiers = "+en-xxhdpi")
@RunWith(RobolectricTestRunner::class)
class CalendarColorsTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val calendar by lazy { CalendarOnScreen(app) }
    private val today get() = calendar.today
    private val friday = LocalDate.of(2027, 1, 1)
    private val saturday = friday.plusDays(1)
    private val sunday = friday.plusDays(2)
    private lateinit var colors: ColorScheme

    @Test
    fun `there is a dot below every date with a Workout, and below no other date`() {
        show(selected = sunday)
        assertEquals(listOf(saturday, today), datesWithDot(friday, saturday, sunday, today))

        // Also below the full circle
        calendar.goTo(saturday)
        waitForSelected(saturday)
        assertEquals(listOf(saturday, today), datesWithDot(friday, saturday, sunday, today))
    }

    private fun datesWithDot(vararg dates: LocalDate) = dates.filter { accent(it).dot.isNotEmpty() }

    @Test
    fun `the selected date is a full circle, and today has a ring, also when it is selected`() {
        show(selected = sunday)
        val full = accent(sunday).circle
        val ring = accent(today).circle
        assertEquals(emptySet(), accent(saturday).circle)

        calendar.goTo(today)
        waitForSelected(today)
        val both = accent(today).circle
        assertEquals(emptySet(), accent(sunday).circle)

        // The gap inside of the ring takes some of the full circle
        assertTrue(ring.isNotEmpty())
        assertTrue(ring.size < both.size, "${ring.size} and ${both.size}")
        assertTrue(both.size < full.size * 0.95, "${both.size} and ${full.size}")
        // All of them are equally wide, apart from their soft edges
        val widths = listOf(full, ring, both).map { it.size().x }
        assertTrue(widths.max() - widths.min() <= 3, "$widths")
    }

    @Test
    fun `the dates of another month are grey`() {
        show(selected = sunday)
        val outside = pixels(LocalDate.of(2026, 12, 29)).values
        val inside = pixels(LocalDate.of(2027, 1, 12)).values

        assertTrue(colors.onSurfaceVariant in outside)
        assertTrue(colors.onSurface !in outside)
        assertTrue(colors.onSurface in inside)
    }

    @Test
    @Config(fontScale = 2f)
    fun `with the largest text, the circle is still round, and fits between two others`() {
        show(selected = sunday)
        // It has no dot
        val size = accent(sunday).run { circle + dot }.size()

        // Its edge is soft, and so a little less than the full color
        assertEquals(size.x.toFloat(), size.y.toFloat(), absoluteTolerance = 3f)
        // 48 dp are a seventh of the narrowest phone
        assertTrue(size.x <= 44 * PIXELS_OF_DP, "$size")
    }

    /** The month, with a Workout in progress today, and a finished one on Saturday. */
    private fun show(selected: LocalDate) {
        calendar.show(others = listOf(Workout(saturday, finished = true)))
        calendar.showAgain { content ->
            MonkModeTheme(darkTheme = false) {
                colors = MaterialTheme.colorScheme
                content()
            }
        }
        app.runOnIdle { calendar.viewModel.switchCalendar() }
        calendar.goTo(selected)
        waitForSelected(selected)
    }

    private fun waitForSelected(date: LocalDate) =
        app.waitUntilExactlyOneExists(app.activity.isDay(date) and isSelected(), WAIT_LIMIT)

    private class Accent(val circle: Set<IntOffset>, val dot: Set<IntOffset>)

    /** Where a [date] has the accent color. With a normal text size, the dot begins 16 dp below the middle. */
    private fun accent(date: LocalDate): Accent {
        val pixels = pixels(date)
        val middle = (pixels.keys.maxOf { it.y } + 1) / 2
        val (dot, circle) = pixels.filterValues { it == colors.primary }.keys
            .partition { it.y > middle + 15 * PIXELS_OF_DP }
        return Accent(circle.toSet(), dot.toSet())
    }

    private fun pixels(date: LocalDate): Map<IntOffset, Color> {
        val pixels = app.onNode(app.activity.isDay(date)).captureToImage().toPixelMap()
        return (0 until pixels.width).flatMap { x ->
            (0 until pixels.height).map { y -> IntOffset(x, y) to pixels[x, y] }
        }.toMap()
    }

    private fun Set<IntOffset>.size() =
        IntOffset(maxOf { it.x } - minOf { it.x } + 1, maxOf { it.y } - minOf { it.y } + 1)
}
