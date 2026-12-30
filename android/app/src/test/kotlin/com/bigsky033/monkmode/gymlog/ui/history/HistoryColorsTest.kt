package com.bigsky033.monkmode.gymlog.ui.history

import androidx.activity.compose.setContent
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.app.theme.MonkModeTheme
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndReps
import com.bigsky033.monkmode.gymlog.domain.HistoryRow
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.SortOrder
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What only the picture of a history shows. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// With fewer pixels, no part of a thin number has its full color
@Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
@RunWith(RobolectricTestRunner::class)
class HistoryColorsTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val squat = newExercise("Back squat", WeightAndReps, Kg)
    private val warmUp = PartValues(4_250, Kg, reps = 5)
    private val heavy = PartValues(6_250, Kg, reps = 5)
    private lateinit var colors: ColorScheme

    @Test
    fun `Warm-up Sets are grey`() {
        show(squat, row(warmUp).copy(isWarmUp = true), row(heavy))

        val grey = colorsOf("42.5 kg")
        assertTrue(colors.onSurfaceVariant in grey)
        assertTrue(colors.onBackground !in grey)
        assertTrue(colors.onBackground in colorsOf("62.5 kg"))
    }

    @Test
    fun `the date is grey only when it belongs to nothing but a Warm-up Set`() {
        fun showWarmUp(sorting: Sorting) {
            show(squat, row(warmUp).copy(isWarmUp = true), row(heavy), sorting = sorting)
        }
        val date = "Jan 4, 2027"
        showWarmUp(Sorting(column = null, SortOrder.Descending))
        assertTrue(colors.onBackground in colorsOf(date))

        showWarmUp(Sorting(squat.columns.first(), SortOrder.Ascending))
        assertTrue(colors.onBackground !in colorsOf(date, index = 0))
        assertTrue(colors.onBackground in colorsOf(date, index = 1))
    }

    @Test
    fun `the arrow points down for the largest first, and up for the smallest first`() {
        assertEquals(true, isArrowWideAbove(SortOrder.Descending))
        assertEquals(false, isArrowWideAbove(SortOrder.Ascending))
    }

    /** Whether the arrow next to "Weight" has its long side above. It is the last thing there with the accent color. */
    private fun isArrowWideAbove(order: SortOrder): Boolean {
        show(squat, row(heavy), sorting = Sorting(squat.columns.first(), order))
        val name = hasContentDescription("Weight") and hasClickAction()
        val pixels = app.onNode(name).captureToImage().toPixelMap()
        fun hasAccent(x: Int, y: Int) = pixels[x, y] == colors.primary
        val right = (0 until pixels.width).last { x ->
            (0 until pixels.height).any { y -> hasAccent(x, y) }
        }
        // 8 of its 12 dp are filled
        val arrow = (right - 7 * PIXELS_OF_DP)..right
        val widths = (0 until pixels.height).map { y -> arrow.count { x -> hasAccent(x, y) } }
            .filter { it > 0 }
        return widths.first() > widths.last()
    }

    @Test
    fun `the right edge shows that there are more columns, until the last one is in sight`() {
        val superset = newSuperset(
            "Leg extension + Back squat",
            listOf(
                partOf(WeightAndReps, Lb, "Leg extension"),
                partOf(WeightAndReps, Kg, "Back squat")
            )
        )
        show(superset, row(PartValues(6_500, Lb, reps = 20), heavy))
        assertTrue(edge() != colors.background)

        app.onRoot().performTouchInput { swipeLeft() }
        app.waitForIdle()
        assertEquals(colors.background, edge())

        show(squat, row(heavy))
        assertEquals(colors.background, edge())
    }

    /** At the right edge of the screen, far below the row. */
    private fun edge(): Color = app.onRoot().captureToImage().toPixelMap()
        .let { it[it.width - 1, it.height / 2] }

    private fun colorsOf(text: String, index: Int = 0): Set<Color> =
        app.onAllNodesWithText(text, useUnmergedTree = true)[index]
            .captureToImage().toPixelMap().colors()

    private fun PixelMap.colors() =
        (0 until width).flatMap { x -> (0 until height).map { y -> this[x, y] } }.toSet()

    private fun row(vararg values: PartValues) = HistoryRow(
        date = LocalDate.of(2027, 1, 4),
        entryId = "entry",
        noteOfEntry = "",
        set = WorkoutSet("Set", values.toList(), performed = true)
    )

    private fun HistoryRow.copy(isWarmUp: Boolean) = copy(set = set.copy(warmUp = isWarmUp))

    private fun show(
        exercise: Exercise,
        vararg rows: HistoryRow,
        sorting: Sorting = Sorting(column = null, SortOrder.Descending)
    ) {
        val widestTexts = widestTexts(rows.toList(), exercise.columns)
        val state = HistoryState.Shown(exercise, rows.toList(), sorting, widestTexts)
        app.runOnUiThread {
            app.activity.setContent {
                MonkModeTheme(darkTheme = false) {
                    colors = MaterialTheme.colorScheme
                    HistoryTable(state, onSort = {})
                }
            }
        }
        app.waitForIdle()
    }
}

/** On a screen with xxhdpi. */
private const val PIXELS_OF_DP = 3
