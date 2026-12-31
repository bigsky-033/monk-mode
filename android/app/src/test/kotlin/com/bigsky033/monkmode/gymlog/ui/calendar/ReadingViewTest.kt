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
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Cardio
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Done
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Reps
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Time
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndReps
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndTime
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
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
            "Plank",
            ExerciseType.WeightAndTime,
            PartValues(1_500, WeightUnit.Lb, seconds = 45),
            PartValues(null, WeightUnit.Kg, seconds = 60),
            PartValues(750, WeightUnit.Kg, seconds = 130)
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
        "Plank kg" to "Plank",
        "15 lb × 45 sec" to "Set 1: 15 pounds, 45 seconds",
        "60 sec (1:00)" to "Set 2: 1 minute",
        "7.5 × 130 sec (2:10)" to "Set 3: 7.5 kilograms, 2 minutes 10 seconds",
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
        "Plank kg" to "Plank",
        "15 lb × 45초" to "1세트: 15 파운드, 45초",
        "60초 (1:00)" to "2세트: 1분",
        "7.5 × 130초 (2:10)" to "3세트: 7.5 킬로그램, 2분 10초",
        "Elliptical" to "Elliptical",
        "8.5 km/h · 12분 · 4%" to "1세트: 시속 8.5킬로미터, 12분, 경사 4퍼센트",
        "12.3분 (12:18) · 0%" to "2세트: 12분 18초, 경사 0퍼센트",
        "6 km/h · 1분" to "3세트: 시속 6킬로미터, 1분"
    )

    private val curls = newSuperset(
        "Preacher curl + Hammer curl",
        listOf("Preacher", "Hammer").map { partOf(WeightAndReps, Kg, it) },
        sharedWeight = true
    )
    private val squats = newSuperset(
        "Leg extension + Back squat",
        listOf(partOf(WeightAndReps, Lb, "Leg extension"), partOf(WeightAndReps, Kg, "Back squat"))
    )
    private val supersets = listOf(
        entry(
            curls,
            listOf(PartValues(2_000, Lb, reps = 12), PartValues(2_000, Lb, reps = 12)),
            listOf(PartValues(null, Kg, reps = 10), PartValues(null, Kg, reps = 11)),
            listOf(PartValues(900, Kg, reps = 11), PartValues(900, Kg, reps = 12))
        ),
        entry(squats, listOf(PartValues(6_500, Lb, reps = 20), PartValues(6_250, Kg, reps = 5))),
        entry(
            superset(Reps to "Box jump", Reps to "Burpee"),
            listOf(PartValues(reps = 10), PartValues(reps = 8))
        ),
        entry(
            superset(Done to "Stretching", Reps to "Air squat"),
            listOf(PartValues(), PartValues(reps = 25))
        ),
        entry(
            superset(Cardio to "Elliptical", Time to "Wall sit"),
            listOf(PartValues(speed = 850, seconds = 720, incline = 400), PartValues(seconds = 60))
        ),
        entry(
            newSuperset(
                "Shrug + Wall sit",
                listOf(partOf(WeightAndReps, Kg, "Shrug"), partOf(WeightAndTime, Kg, "Wall sit")),
                sharedWeight = true
            ),
            listOf(PartValues(2_200, Kg, reps = 15), PartValues(2_200, Kg, seconds = 45))
        )
    )

    @Test
    @Config(qualifiers = "en")
    fun `shows a Superset, in English`() = assertShows(
        "Preacher curl + Hammer curl kg" to "Preacher curl + Hammer curl",
        "20 lb × 12 / 12" to "Set 1: 20 pounds, Preacher, 12 reps, Hammer, 12 reps",
        "10 / 11" to "Set 2: Preacher, 10 reps, Hammer, 11 reps",
        "9 × 11 / 12" to "Set 3: 9 kilograms, Preacher, 11 reps, Hammer, 12 reps",
        "Leg extension + Back squat" to "Leg extension + Back squat",
        "65 lb × 20 / 62.5 kg × 5" to "Set 1: Leg extension, 65 pounds, 20 reps, " +
            "Back squat, 62.5 kilograms, 5 reps",
        "Box jump + Burpee" to "Box jump + Burpee",
        "10 / 8" to "Set 1: Box jump, 10 reps, Burpee, 8 reps",
        "Stretching + Air squat" to "Stretching + Air squat",
        "25 reps" to "Set 1: Air squat, 25 reps",
        "Elliptical + Wall sit" to "Elliptical + Wall sit",
        "8.5 km/h · 12 min · 4% / 60 sec (1:00)" to "Set 1: Elliptical, " +
            "8.5 kilometers per hour, 12 minutes, incline 4 percent, Wall sit, 1 minute",
        "Shrug + Wall sit kg" to "Shrug + Wall sit",
        "22 × 15 / 45 sec" to "Set 1: 22 kilograms, Shrug, 15 reps, Wall sit, 45 seconds",
        entries = supersets
    )

    @Test
    @Config(qualifiers = "ko")
    fun `shows a Superset, in Korean`() = assertShows(
        "Preacher curl + Hammer curl kg" to "Preacher curl + Hammer curl",
        "20 lb × 12 / 12" to "1세트: 20 파운드, Preacher, 12회, Hammer, 12회",
        "10 / 11" to "2세트: Preacher, 10회, Hammer, 11회",
        "9 × 11 / 12" to "3세트: 9 킬로그램, Preacher, 11회, Hammer, 12회",
        "Leg extension + Back squat" to "Leg extension + Back squat",
        "65 lb × 20 / 62.5 kg × 5" to
            "1세트: Leg extension, 65 파운드, 20회, Back squat, 62.5 킬로그램, 5회",
        "Box jump + Burpee" to "Box jump + Burpee",
        "10 / 8" to "1세트: Box jump, 10회, Burpee, 8회",
        "Stretching + Air squat" to "Stretching + Air squat",
        "25회" to "1세트: Air squat, 25회",
        "Elliptical + Wall sit" to "Elliptical + Wall sit",
        "8.5 km/h · 12분 · 4% / 60초 (1:00)" to
            "1세트: Elliptical, 시속 8.5킬로미터, 12분, 경사 4퍼센트, Wall sit, 1분",
        "Shrug + Wall sit kg" to "Shrug + Wall sit",
        "22 × 15 / 45초" to "1세트: 22 킬로그램, Shrug, 15회, Wall sit, 45초",
        entries = supersets
    )

    @Test
    fun `the unit is next to the name as soon as all Parts have the same last one`() {
        show(
            listOf(
                entry(
                    squats,
                    listOf(PartValues(6_500, Lb, reps = 20), PartValues(6_250, Kg, reps = 5)),
                    listOf(PartValues(3_000, Kg, reps = 18), PartValues(6_250, Kg, reps = 4))
                )
            )
        )

        listOf("${squats.name} kg", "65 lb × 20 / 62.5 × 5", "30 × 18 / 62.5 × 4").forEach {
            app.onNodeWithText(it).assertExists()
        }
    }

    private val withNotes = listOf(
        entry("Stretching", Done, PartValues()).with { it.copy(note = "천천히 내려가기") },
        entry("Burpee", Done, PartValues()).with { it.copy(warmUp = true) },
        entry(
            "Back squat",
            WeightAndReps,
            PartValues(2_500, Kg, 8),
            PartValues(6_250, Kg, 5),
            PartValues(6_250, Kg, 4)
        ).with {
            when (it.id.last()) {
                '0' -> it.copy(warmUp = true)
                '1' -> it.copy(label = "와이드")
                else -> it.copy(label = "내로우", note = "벨트 없이\n천천히 내려가기")
            }
        }.let { it.copy(entry = it.entry.copy(note = "출장지 헬스장")) }
    )

    private fun EntryState.with(change: (WorkoutSet) -> WorkoutSet) =
        copy(entry = entry.copy(sets = entry.sets.map(change)))

    @Test
    @Config(qualifiers = "en")
    fun `shows warm-ups, labels and notes, in English`() = assertShows(
        "Stretching" to "Stretching",
        "천천히 내려가기" to "Set 1: 천천히 내려가기",
        "Burpee" to "Burpee",
        "W" to "Warm-up set 1",
        "Back squat kg" to "Back squat",
        "출장지 헬스장" to null,
        "25 × 8 W" to "Warm-up set 1: 25 kilograms, 8 reps",
        "와이드 62.5 × 5" to "Set 1: 와이드, 62.5 kilograms, 5 reps",
        "내로우 62.5 × 4 벨트 없이\n천천히 내려가기" to
            "Set 2: 내로우, 62.5 kilograms, 4 reps, 벨트 없이\n천천히 내려가기",
        "벤치 낮은 쪽" to null,
        entries = withNotes,
        note = "벤치 낮은 쪽"
    )

    @Test
    @Config(qualifiers = "ko")
    fun `shows warm-ups, labels and notes, in Korean`() = assertShows(
        "Stretching" to "Stretching",
        "천천히 내려가기" to "1세트: 천천히 내려가기",
        "Burpee" to "Burpee",
        "W" to "워밍업 세트 1",
        "Back squat kg" to "Back squat",
        "출장지 헬스장" to null,
        "25 × 8 W" to "워밍업 세트 1: 25 킬로그램, 8회",
        "와이드 62.5 × 5" to "1세트: 와이드, 62.5 킬로그램, 5회",
        "내로우 62.5 × 4 벨트 없이\n천천히 내려가기" to
            "2세트: 내로우, 62.5 킬로그램, 4회, 벨트 없이\n천천히 내려가기",
        "벤치 낮은 쪽" to null,
        entries = withNotes,
        note = "벤치 낮은 쪽"
    )

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a Set with a note has a line of its own`() {
        show(listOf(withNotes.last()))

        val (warmUp, first, noted) = listOf("25 × 8 W", "와이드 62.5 × 5", "내로우 62.5 × 4")
            .map { app.onNodeWithText(it, substring = true).fetchSemanticsNode().boundsInRoot }
        assertTrue(warmUp.bottom > first.top && warmUp.right <= first.left)
        assertTrue(noted.top >= first.bottom)
    }

    private fun superset(vararg parts: Pair<ExerciseType, String>) = newSuperset(
        parts.joinToString(" + ") { (_, name) -> name },
        parts.map { (type, name) -> partOf(type, Kg, name) }
    )

    /** Compares the texts, and what a screen reader says for each of them, unless that is the text. */
    private fun assertShows(
        vararg expected: Pair<String, String?>,
        entries: List<EntryState> = this.entries,
        note: String = ""
    ) {
        show(entries, note)

        val texts = app.onAllNodes(hasText and (isHeading() or hasNoClickAction()))
            .fetchSemanticsNodes().map {
                it.config
            }.map {
                it[SemanticsProperties.Text].single().text to
                    it.getOrNull(SemanticsProperties.ContentDescription)?.single()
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
                    ReadingView(entries + entries, note = "", { }, { }, { }, { })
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

        val last = app.onNodeWithText(app.activity.getString(R.string.workout_delete))
        val message = app.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
        val top = message.fetchSemanticsNode().boundsInRoot.top
        val bottom = last.fetchSemanticsNode().boundsInRoot.bottom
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

    @Test
    @Config(qualifiers = "en")
    fun `only a Workout with entries can become a Routine`() {
        show(entries)
        app.onNodeWithText("Save as new routine").assertExists()

        show(emptyList(), note = "출장지 헬스장")
        app.onNodeWithText("Save as new routine").assertDoesNotExist()
        app.onNodeWithText("Edit").assertExists()
    }

    private val hasText = SemanticsMatcher("has a text") {
        it.config.getOrNull(SemanticsProperties.Text) != null
    }

    private fun show(entries: List<EntryState>, note: String = "") {
        app.runOnUiThread {
            app.activity.setContent { ReadingView(entries, note, { }, { }, { }, { }) }
        }
        app.waitForIdle()
    }

    private fun entry(name: String, type: ExerciseType, vararg sets: PartValues) =
        entry(newExercise(name, type, WeightUnit.Kg), *sets.map(::listOf).toTypedArray())

    /** Each of the [sets] has the values of all Parts. */
    private fun entry(exercise: Exercise, vararg sets: List<PartValues>): EntryState {
        val name = exercise.name
        val finished = sets.mapIndexed { index, it ->
            WorkoutSet("$name $index", it, performed = true)
        }
        return EntryState(WorkoutEntry(name, exercise.id, finished), exercise, isOpen = false)
    }
}
