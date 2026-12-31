package com.bigsky033.monkmode.gymlog.ui.history

import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Reps
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndReps
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndTime
import com.bigsky033.monkmode.gymlog.domain.HistoryRow
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.SortOrder
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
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

/** With real widths of texts. On this screen, one dp is one pixel. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en")
@RunWith(RobolectricTestRunner::class)
class HistoryColumnsTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val squat = newExercise("Back squat", WeightAndReps, Kg)
    private val superset = newSuperset(
        "Leg extension + Air squat",
        listOf(partOf(WeightAndReps, Kg, "Leg extension"), partOf(Reps, Kg, "Air squat"))
    )
    private val curls = newSuperset(
        "Preacher curl + Hammer curl",
        listOf("Preacher", "Hammer").map { partOf(WeightAndReps, Kg, it) },
        sharedWeight = true
    )
    private val longNote = "천천히 내려가기 ".repeat(20)

    @Test
    fun `the label and note get what is left of the screen`() {
        val widths = widths(squat, note = "벨트 없이")

        assertEquals(4, widths.size)
        assertEquals(360, widths.sum())
        assertTrue(widths.all { it >= 48 }, "$widths")
        assertEquals(widths.dropLast(1), widths(squat, note = "").dropLast(1))
    }

    @Test
    fun `a long note gets more lines, and only without room for them a wider table`() {
        assertEquals(360, widths(squat, longNote).sum())

        val wide = widths(superset, longNote)
        assertTrue(wide.sum() > 360, "$wide")
        assertEquals(16 + 9 * 15, wide.last())
    }

    @Test
    fun `a name with several words gets several lines, but no word is cut`() {
        val (_, weight, reps) = widths(superset, note = "")
        val (_, oneWord) = widths(superset("Extension"), note = "")

        assertEquals(weight, reps)
        assertEquals(maxOf(oneWord, 5 * 14 + 14), weight)
    }

    @Test
    fun `the names say the Part, and what is meant by its number`() {
        assertEquals(listOf("Weight", "Reps"), names(squat))
        assertEquals(
            listOf("Leg extension\nWeight", "Leg extension\nReps", "Air squat"),
            names(superset)
        )
        assertEquals(listOf("Weight", "Preacher", "Hammer"), names(curls))
        assertEquals(listOf("Weight", "Sec"), names(newExercise("Plank", WeightAndTime, Kg)))
        val withTime = listOf(
            partOf(WeightAndReps, Kg, "Shrug"),
            partOf(WeightAndTime, Kg, "Wall sit")
        )
        assertEquals(
            listOf("Weight", "Shrug", "Wall sit\nSec"),
            names(newSuperset("Shrug + Wall sit", withTime, sharedWeight = true))
        )
    }

    private fun superset(part: String) = newSuperset(
        "Superset",
        listOf(partOf(WeightAndReps, Kg, part), partOf(Reps, Kg, "Air squat"))
    )

    private fun names(exercise: Exercise): List<String> {
        lateinit var names: List<String>
        app.runOnUiThread {
            app.activity.setContent { names = exercise.columns.map { exercise.nameAbove(it) } }
        }
        return app.runOnIdle { names }
    }

    private fun widths(exercise: Exercise, note: String): List<Int> {
        val values = exercise.parts.map { PartValues(6_250, Kg, reps = 5) }
        val set = WorkoutSet("a", values, performed = true, note = note)
        val rows = listOf(HistoryRow(LocalDate.of(2027, 1, 4), "a", noteOfEntry = "", set))
        val state = HistoryState.Shown(
            exercise,
            rows,
            Sorting(column = null, SortOrder.Descending),
            widestTexts(rows, exercise.columns)
        )
        lateinit var widths: List<Int>
        app.runOnUiThread {
            app.activity.setContent { widths = columnWidths(state, available = 360) }
        }
        return app.runOnIdle { widths }
    }
}
