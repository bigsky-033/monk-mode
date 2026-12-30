package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasNoClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.Message
import com.bigsky033.monkmode.gymlog.ui.MessageBar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class ReadingViewTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val entries = listOf(
        entry("Stretching", ExerciseType.Done, PartValues()),
        entry(
            "Bench press",
            ExerciseType.WeightAndReps,
            PartValues(10_500, WeightUnit.Lb, 5),
            PartValues(null, WeightUnit.Kg, 1),
            PartValues(4_750, WeightUnit.Kg, 5)
        ),
        entry("Air squat", ExerciseType.Reps, PartValues(reps = 25), PartValues(reps = 1)),
        entry(
            "Wall sit",
            ExerciseType.Time,
            PartValues(seconds = 45),
            PartValues(seconds = 130),
            PartValues(seconds = 0)
        ),
        entry(
            "Elliptical",
            ExerciseType.Cardio,
            PartValues(speed = 850, seconds = 720, incline = 400),
            PartValues(seconds = 738, incline = 0),
            PartValues(speed = 600, seconds = 60)
        )
    )

    @Test
    @Config(qualifiers = "en")
    fun `shows the Sets of every type, in English`() = assertShows(
        "Stretching" to "Stretching",
        "Bench press kg" to "Bench press",
        "105 lb × 5" to "Set 1: 105 pounds, 5 reps",
        "1 rep" to "Set 2: 1 rep",
        "47.5 × 5" to "Set 3: 47.5 kilograms, 5 reps",
        "Air squat" to "Air squat",
        "25 reps" to "Set 1: 25 reps",
        "1 rep" to "Set 2: 1 rep",
        "Wall sit" to "Wall sit",
        "45 sec" to "Set 1: 45 seconds",
        "130 sec (2:10)" to "Set 2: 2 minutes 10 seconds",
        "0 sec" to "Set 3: 0 seconds",
        "Elliptical" to "Elliptical",
        "8.5 km/h · 12 min · 4%" to
            "Set 1: 8.5 kilometers per hour, 12 minutes, incline 4 percent",
        "12.3 min (12:18) · 0%" to "Set 2: 12 minutes 18 seconds, incline 0 percent",
        "6 km/h · 1 min" to "Set 3: 6 kilometers per hour, 1 minute"
    )

    @Test
    @Config(qualifiers = "ko")
    fun `shows the Sets of every type, in Korean`() = assertShows(
        "Stretching" to "Stretching",
        "Bench press kg" to "Bench press",
        "105 lb × 5" to "1세트: 105 파운드, 5회",
        "1회" to "2세트: 1회",
        "47.5 × 5" to "3세트: 47.5 킬로그램, 5회",
        "Air squat" to "Air squat",
        "25회" to "1세트: 25회",
        "1회" to "2세트: 1회",
        "Wall sit" to "Wall sit",
        "45초" to "1세트: 45초",
        "130초 (2:10)" to "2세트: 2분 10초",
        "0초" to "3세트: 0초",
        "Elliptical" to "Elliptical",
        "8.5 km/h · 12분 · 4%" to "1세트: 시속 8.5킬로미터, 12분, 경사 4퍼센트",
        "12.3분 (12:18) · 0%" to "2세트: 12분 18초, 경사 0퍼센트",
        "6 km/h · 1분" to "3세트: 시속 6킬로미터, 1분"
    )

    /** Compares the texts, and what a screen reader says for each of them. */
    private fun assertShows(vararg expected: Pair<String, String>) {
        show(entries)

        val texts = app.onAllNodes(hasText and hasNoClickAction()).fetchSemanticsNodes().map {
            it.config
        }.map {
            it[SemanticsProperties.Text].single().text to
                it[SemanticsProperties.ContentDescription].single()
        }
        assertEquals(expected.toList(), texts)
    }

    @Test
    fun `without any weight, the name has no unit`() {
        val pullUps = PartValues(null, WeightUnit.Kg, 8)
        show(listOf(entry("Pull-up", ExerciseType.WeightAndReps, pullUps)))

        val name = app.onNode(isHeading()).fetchSemanticsNode().config[SemanticsProperties.Text]
        assertEquals("Pull-up", name.single().text)
    }

    @Test
    fun `a screen reader can go from one Exercise to the next`() {
        show(entries)

        val headings = app.onAllNodes(isHeading()).fetchSemanticsNodes()
        assertEquals(
            entries.map { it.exercise.name },
            headings.map { it.config[SemanticsProperties.ContentDescription].single() }
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp", fontScale = 2f)
    fun `a message does not hide the last button`() {
        app.runOnUiThread {
            app.activity.setContent {
                Box(Modifier.fillMaxSize()) {
                    ReadingView(entries + entries, onEdit = { })
                    // Two lines
                    MessageBar(
                        message = Message(R.string.finish_number_missing),
                        onUndo = { },
                        onTimeout = { },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
        repeat(5) { app.onNode(hasScrollAction()).performTouchInput { swipeUp() } }

        val edit = app.onNodeWithText(app.activity.getString(R.string.workout_edit))
        val message = app.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
        val top = message.fetchSemanticsNode().boundsInRoot.top
        val bottom = edit.fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(bottom <= top, "The button ends at $bottom, and the message starts at $top")
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "ko")
    fun `the Sets of one line are on the same line in Korean, too`() {
        val sets =
            arrayOf(PartValues(null, WeightUnit.Kg, 12), PartValues(3_500, WeightUnit.Kg, 12))
        show(listOf(entry("Bench press", ExerciseType.WeightAndReps, *sets)))

        val lines = listOf("12회", "35 × 12").map { text ->
            val node = app.onNodeWithText(text).fetchSemanticsNode()
            val layout = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layout)
            node.boundsInRoot.top + layout.single().firstBaseline
        }
        assertEquals(lines.first(), lines.last(), absoluteTolerance = 1f)
    }

    private val hasText = SemanticsMatcher("has a text") {
        it.config.getOrNull(SemanticsProperties.Text) != null
    }

    private fun show(entries: List<EntryState>) {
        app.runOnUiThread { app.activity.setContent { ReadingView(entries, onEdit = { }) } }
        app.waitForIdle()
    }

    private fun entry(name: String, type: ExerciseType, vararg sets: PartValues): EntryState {
        val exercise = newExercise(name, type, WeightUnit.Kg)
        val finished = sets.mapIndexed { index, it ->
            WorkoutSet("$name $index", listOf(it), performed = true)
        }
        return EntryState(WorkoutEntry(name, exercise.id, finished), exercise, isOpen = false)
    }
}
