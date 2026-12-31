package com.bigsky033.monkmode.gymlog.ui.history

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndReps
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Shows only the history, with a database that already has Workouts. The width of a text is real here. */
@OptIn(ExperimentalTestApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class HistoryScreenTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val monday = LocalDate.of(2027, 1, 4)
    private val squat = newExercise("Back squat", WeightAndReps, Kg)
    private val superset = newSuperset(
        "Leg extension + Back squat",
        listOf(partOf(WeightAndReps, Lb, "Leg extension"), partOf(WeightAndReps, Kg, "Back squat"))
    )
    private var savedScreen = SaveableStateRegistry(restoredValues = null) { true }
    private lateinit var screen: @Composable () -> Unit
    private var timesBack = 0

    private fun showSquats() = show(
        squat,
        monday.minusDays(7) to listOf(set(PartValues(10_000, Lb, reps = 5))),
        monday to listOf(
            set(PartValues(4_250, Kg, reps = 5)).copy(warmUp = true),
            set(PartValues(6_250, Kg, reps = 5)).copy(label = "와이드", note = "벨트 없이"),
            set(PartValues(null, Kg, reps = 4))
        ),
        noteOfEntry = "출장지 헬스장"
    )

    @Test
    fun `shows the newest date first and each date once, in English`() {
        showSquats()

        assertRows(
            listOf("Jan 4, 2027", "42.5 kg", "5", "W · 출장지 헬스장"),
            listOf("", "62.5 kg", "5", "와이드 · 벨트 없이"),
            listOf("", "", "4", ""),
            listOf("Dec 28, 2026", "100 lb", "5", "출장지 헬스장")
        )
    }

    @Test
    @Config(qualifiers = "+ko")
    fun `shows the newest date first and each date once, in Korean`() {
        showSquats()

        assertRows(
            listOf("27.01.04", "42.5 kg", "5", "W · 출장지 헬스장"),
            listOf("", "62.5 kg", "5", "와이드 · 벨트 없이"),
            listOf("", "", "4", ""),
            listOf("26.12.28", "100 lb", "5", "출장지 헬스장")
        )
    }

    @Test
    fun `an Exercise that is just done says so in each row, in English`() = assertDone("Done")

    @Test
    @Config(qualifiers = "+ko")
    fun `an Exercise that is just done says so in each row, in Korean`() = assertDone("완료")

    private fun assertDone(done: String) {
        val stretching = newExercise("Stretching", ExerciseType.Done, Kg)
        show(stretching, monday to List(2) { set(PartValues()) }, noteOfEntry = "출장지 헬스장")

        val expected = listOf("$done · 출장지 헬스장", done)
        app.waitUntil(WAIT_LIMIT) { cells().map { it.last() } == expected }
        assertEquals(done, rows().last().config[SemanticsProperties.ContentDescription].single())
    }

    @Test
    fun `a screen reader hears each Set as one thing, with its units`() {
        showSquats()

        assertSpoken(
            "Monday, January 4, 2027, Warm-up set, 42.5 kilograms, 5 reps, 출장지 헬스장",
            "와이드, 62.5 kilograms, 5 reps, 벨트 없이",
            "4 reps",
            "Monday, December 28, 2026, 100 pounds, 5 reps, 출장지 헬스장"
        )
    }

    @Test
    fun `a tap on the name of a column sorts by it, and the next one reverses the order`() {
        showSquats()
        tap("Weight")
        // Now each row has its date and the note of its entry
        assertRows(
            listOf("Jan 4, 2027", "62.5 kg", "5", "와이드 · 벨트 없이 · 출장지 헬스장"),
            listOf("Dec 28, 2026", "100 lb", "5", "출장지 헬스장"),
            listOf("Jan 4, 2027", "42.5 kg", "5", "W · 출장지 헬스장"),
            listOf("Jan 4, 2027", "", "4", "출장지 헬스장")
        )
        assertSorting("Weight" to "largest first")

        tap("Weight")
        // The order first, because the rows come with it, and some look the same in both
        assertSorting("Weight" to "smallest first")
        assertColumn(1, "42.5 kg", "100 lb", "62.5 kg", "")

        tap("Reps")
        assertSorting("Reps" to "largest first")
        assertColumn(2, "5", "5", "5", "4")

        tap("Date")
        assertSorting("Date" to "newest first")
        assertColumn(0, "Jan 4, 2027", "", "", "Dec 28, 2026")

        tap("Date")
        assertSorting("Date" to "oldest first")
        assertColumn(0, "Dec 28, 2026", "Jan 4, 2027", "", "")
    }

    @Test
    fun `another order starts at the top, but the place stays when the screen is built anew`() {
        val sets = List(100) { set(PartValues(6_250, Kg, reps = it)) }
        show(squat, monday to sets)
        app.waitUntilExactlyOneExists(hasScrollToIndexAction(), WAIT_LIMIT)
        val list = app.onNode(hasScrollToIndexAction())

        list.performScrollToIndex(50)
        app.waitForIdle()
        assertEquals("50", cells().first()[2])
        buildAnew()
        assertEquals("50", cells().first()[2])

        tap("Reps")
        app.waitUntil(WAIT_LIMIT) { cells().first()[2] == "99" }
    }

    @Test
    fun `a wide table scrolls sideways with its names, and the date stays`() {
        val values = arrayOf(PartValues(6_500, Lb, reps = 20), PartValues(6_250, Kg, reps = 5))
        show(superset, monday to listOf(set(*values)))
        assertRows(listOf("Jan 4, 2027", "65 lb", "20", "62.5 kg", "5", "출장지"))
        val names = listOf("Leg extension\nWeight", "Back squat\nReps")
        val placesBefore = (names + "65 lb").map(::left)
        val dateBefore = left("Jan 4, 2027")

        app.onRoot().performTouchInput { swipeLeft() }
        app.waitForIdle()

        val moved = placesBefore.zip((names + "65 lb").map(::left)) { before, now -> before - now }
        assertTrue(moved.first() > 50, "$moved")
        assertEquals(1, moved.distinct().size, "$moved")
        assertEquals(dateBefore, left("Jan 4, 2027"))
        assertEquals(dateBefore, left("Date"))
    }

    @Test
    fun `in a wide table, the mark of a Warm-up Set stays in sight together with the date`() {
        val values = arrayOf(PartValues(6_500, Lb, reps = 20), PartValues(6_250, Kg, reps = 5))
        show(superset, monday to List(2) { set(*values).copy(warmUp = true) }, noteOfEntry = "")
        assertRows(
            listOf("Jan 4, 2027", "W", "65 lb", "20", "62.5 kg", "5", ""),
            listOf("", "W", "65 lb", "20", "62.5 kg", "5", "")
        )
        fun marks() = app.onAllNodesWithText("W", useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }
        val before = marks()

        app.onRoot().performTouchInput { swipeLeft() }
        app.waitForIdle()

        assertEquals(2, before.size)
        assertEquals(before, marks())
    }

    @Test
    @Config(qualifiers = "en-w640dp-h240dp")
    fun `with the phone on its side, the names make room for the rows`() {
        show(squat, monday to List(20) { set(PartValues(6_250, Kg, reps = 5)) })

        app.waitUntilExactlyOneExists(isColumn("Weight"), WAIT_LIMIT)
        app.onNode(hasScrollToIndexAction()).performScrollToIndex(10)
        app.onNode(isColumn("Weight")).assertDoesNotExist()
    }

    @Test
    fun `says so when there is no performed Set`() {
        show(squat, monday to listOf(set(PartValues(6_250, Kg, reps = 5)).copy(performed = false)))

        app.waitUntilExactlyOneExists(hasText(text(R.string.history_empty)), WAIT_LIMIT)
        app.onNodeWithText("Date").assertDoesNotExist()
    }

    @Test
    fun `closes when there is no such Exercise any more`() {
        show(squat, exerciseId = "unknown")

        app.waitUntil(WAIT_LIMIT) { timesBack == 1 }
    }

    private fun show(
        exercise: Exercise,
        vararg sets: Pair<LocalDate, List<WorkoutSet>>,
        noteOfEntry: String = "출장지",
        exerciseId: String = exercise.id
    ) {
        runBlocking {
            catalog.save(exercise).getOrThrow()
            sets.forEach { (date, sets) ->
                val entry = WorkoutEntry("Entry of $date", exercise.id, sets, noteOfEntry)
                workouts.edit(date) { Workout(date, listOf(entry)) }.getOrThrow()
            }
        }
        val viewModel = HistoryViewModel(exerciseId, SavedStateHandle(), workouts, catalog)
        screen = { HistoryScreen(exerciseId, onBack = { timesBack++ }, viewModel) }
        showScreen()
    }

    private fun showScreen() = app.runOnUiThread {
        app.activity.setContent {
            CompositionLocalProvider(LocalSaveableStateRegistry provides savedScreen, screen)
        }
    }

    /** As when the phone is turned. */
    private fun buildAnew() {
        app.runOnIdle {
            savedScreen = SaveableStateRegistry(savedScreen.performSave()) { true }
            app.activity.setContent { }
        }
        app.waitForIdle()
        showScreen()
    }

    private var numberOfSets = 0

    private fun set(vararg values: PartValues) =
        WorkoutSet("Set ${numberOfSets++}", values.toList(), performed = true)

    private fun rows(): List<SemanticsNode> {
        val isRow = hasAnyAncestor(hasScrollToIndexAction()) and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)
        return app.onAllNodes(isRow, useUnmergedTree = true).fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.y }
    }

    /** What is in the cells of each row, from left to right. */
    private fun cells(): List<List<String>> = rows().map { row ->
        row.andItsChildren().sortedBy { it.positionInRoot.x }
            .mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.single()?.text }.toList()
    }

    private fun SemanticsNode.andItsChildren(): Sequence<SemanticsNode> =
        sequenceOf(this) + children.asSequence().flatMap { it.andItsChildren() }

    /** The rows are sorted on another thread. Until they are here, the screen shows the old order, also after a tap. */
    private fun <T> assertSoon(expected: T, actual: () -> T) = try {
        app.waitUntil(WAIT_LIMIT) { actual() == expected }
    } catch (_: ComposeTimeoutException) {
        assertEquals(expected, actual())
    }

    private fun assertRows(vararg expected: List<String>) =
        assertSoon(expected.toList()) { cells() }

    private fun assertColumn(index: Int, vararg expected: String) =
        assertSoon(expected.toList()) { cells().map { it[index] } }

    private fun tap(column: String) {
        app.waitUntilExactlyOneExists(isColumn(column), WAIT_LIMIT)
        app.onNode(isColumn(column))
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
    }

    /** Only the name of one column says how the rows are sorted. */
    private fun assertSorting(expected: Pair<String, String>) = assertSoon(listOf(expected)) {
        val saysOrder = SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription)
        app.onAllNodes(saysOrder and hasClickAction()).fetchSemanticsNodes().map { it.config }.map {
            val column = it[SemanticsProperties.ContentDescription].single()
            column to it[SemanticsProperties.StateDescription]
        }
    }

    private fun isColumn(name: String) = hasContentDescription(name) and hasClickAction()

    private fun assertSpoken(vararg expected: String) = assertSoon(expected.toList()) {
        rows().map { it.config[SemanticsProperties.ContentDescription].single() }
    }

    private fun left(text: String): Float =
        app.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x

    private fun text(@StringRes id: Int) = app.activity.getString(id)
}
