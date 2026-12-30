package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.test.waitUntilNodeCount
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class SetMenuTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val airSquat = newExercise("Air squat", ExerciseType.Reps, WeightUnit.Kg)
    private val legExtension = partOf(ExerciseType.WeightAndReps, WeightUnit.Lb, "Leg extension")
    private val backSquat = partOf(ExerciseType.WeightAndReps, WeightUnit.Kg, "Back squat")

    /** With four values, each Part has a line of its own. */
    private val superset =
        newSuperset("Leg extension + Back squat", listOf(legExtension, backSquat))
    private val calendar by lazy { CalendarOnScreen(app, airSquat, superset) }

    /** One Set for each of the [reps]. */
    private fun entry(vararg reps: Int, id: String = "a", exercise: Exercise = airSquat) =
        WorkoutEntry(
            id,
            exercise.id,
            reps.mapIndexed { index, it ->
                WorkoutSet("$id$index", exercise.parts.map { _ -> PartValues(reps = it) })
            }
        )

    @Test
    fun `the menu takes the focus from a number, so that it has the room of the keyboard`() {
        calendar.show(entry(25))
        val reps = app.onNode(hasText(text(R.string.logging_reps_of_set, 1)))
        reps.performClick().assertIsFocused()

        openMenu(1)

        reps.assertIsNotFocused()
    }

    @Test
    fun `the menu ends when another date is shown, and does not come back with its Workout`() {
        val tomorrow = calendar.today.plusDays(1)
        calendar.show(entry(25), others = listOf(Workout(tomorrow)))
        openMenu(1)

        calendar.goTo(tomorrow)
        note.assertDoesNotExist()

        calendar.goTo(calendar.today)
        menu(1).assertExists()
        note.assertDoesNotExist()
    }

    @Test
    fun `after a restart, the menu is only there on the same date, and does not wait for it`() {
        val tomorrow = calendar.today.plusDays(1)
        val other = Workout(tomorrow, listOf(entry(22, id = "b")))
        calendar.show(others = listOf(other))
        // So the logging view is not there when the app starts on this date
        app.runOnIdle { calendar.viewModel.delete(calendar.today) }
        calendar.goTo(tomorrow)
        openMenu(1)

        // The date that the user has chosen stays for 5 minutes
        calendar.endAndRestart(minutes = 4)
        note.assertExists()

        calendar.endAndRestart(minutes = 6)
        waitFor(hasText(text(R.string.calendar_start_empty)))
        note.assertDoesNotExist()
        calendar.goTo(tomorrow)
        menu(1).assertExists()
        note.assertDoesNotExist()
    }

    @Test
    fun `a note is saved while it is typed, and stands below its Set`() {
        calendar.show(entry(25, 22))

        openMenu(2)
        note.performTextInput("벨트 없이")
        assertEquals(listOf("", "벨트 없이"), calendar.savedSets.map { it.note })
        note.performTextInput("\n천천히 내려가기")
        close()

        val note = "벨트 없이\n천천히 내려가기"
        assertEquals(listOf("", note), calendar.savedSets.map { it.note })
        val line = app.onNode(hasText(note)).fetchSemanticsNode().boundsInRoot
        assertTrue(line.top >= menu(2).fetchSemanticsNode().boundsInRoot.bottom)
        openMenu(2)
        this.note.assertTextContains(note).performTextReplacement(" ")
        close()
        app.onNode(hasText(note)).assertDoesNotExist()
        assertEquals(listOf("", ""), calendar.savedSets.map { it.note })
    }

    @Test
    fun `the menu marks a Warm-up Set, and is named after it`() {
        calendar.show(entry(25, 22))
        val chip = hasText(text(R.string.logging_warm_up_set))
        fun title(number: Int) = "Air squat · " + text(R.string.logging_warm_up_number, number)

        openMenu(1)
        app.onNode(chip).performClick()
        waitFor(chip and isSelected())
        app.onNode(hasText(title(1))).assertExists()
        close()
        assertEquals(listOf(true, false), calendar.savedSets.map { it.warmUp })

        // The second one is the first that is no Warm-up Set now
        openMenu(1)
        app.onNode(chip).performClick()
        waitFor(chip and isSelected())
        app.onNode(hasText(title(2))).assertExists()
    }

    @Test
    fun `a deleted Set comes back at its place with Undo`() {
        calendar.show(entry(25, 22, 20))
        val before = calendar.savedSets

        openMenu(2)
        app.onNode(hasText(text(R.string.logging_delete_set))).performClick()
        waitFor(hasText(text(R.string.logging_set_deleted)))
        app.onNode(hasText(text(R.string.logging_delete_set))).assertDoesNotExist()
        assertEquals(before - before[1], calendar.savedSets)
        menu(3).assertDoesNotExist()

        app.onNode(hasText(text(R.string.undo))).performClick()
        waitFor(hasContentDescription(text(R.string.menu_of, text(R.string.logging_set_number, 3))))
        assertEquals(before, calendar.savedSets)
    }

    @Test
    fun `a Set that comes back with Undo is on screen as a whole, and so is an added one`() {
        calendar.show(entry(20, 20, 20, 20, 20, id = "b", exercise = superset))
        val addSet = app.onNode(hasText(text(R.string.logging_add_set)))
        addSet.performScrollTo()
        waitForWhole(set = 5)

        // After both, there are as many Sets as when the entry was opened
        delete(5)
        app.onNode(hasText(text(R.string.undo))).performClick()
        waitForWhole(set = 5)
        delete(5)
        addSet.performClick()
        waitForWhole(set = 5)

        menu(1).performScrollTo()
        delete(1)
        app.onNode(hasText(text(R.string.undo))).performClick()
        waitForWhole(set = 1)
    }

    private fun delete(set: Int) {
        openMenu(set)
        app.onNode(hasText(text(R.string.logging_delete_set))).performClick()
        waitFor(hasText(text(R.string.logging_set_deleted)))
    }

    /** Both Parts of the Superset, with nothing cut off. */
    private fun waitForWhole(set: Int) = app.waitUntil(WAIT_LIMIT) {
        app.waitForIdle()
        val labels = listOf(R.string.logging_weight_of_set, R.string.logging_reps_of_set)
        val fields = labels.flatMap {
            app.onAllNodes(hasText(text(it, set), substring = true)).fetchSemanticsNodes()
        }
        fields.size == 4 && fields.all { it.boundsInRoot.height == it.size.height.toFloat() }
    }

    @Test
    fun `a Superset with a line for each Part has one menu, large enough to tap`() {
        calendar.show(entry(20, id = "b", exercise = superset))
        menu(1).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)

        openMenu(1)
        note.performTextInput("천천히 내려가기")

        assertEquals("천천히 내려가기", calendar.savedSets.single().note)
    }

    /** [sets] with these labels, in a Workout from some days ago. */
    private fun earlier(days: Long, exercise: Exercise, vararg labels: String): Workout {
        val sets = labels.mapIndexed { index, it ->
            WorkoutSet("$days$index", listOf(PartValues(reps = 25)), performed = true, label = it)
        }
        val entry = WorkoutEntry("$days", exercise.id, sets)
        return Workout(calendar.today.minusDays(days), listOf(entry), finished = true)
    }

    @Test
    fun `a tap on a label replaces the one that is being typed, which is not offered itself`() {
        calendar.show(entry(25, 22), others = listOf(earlier(9, airSquat, "와이드")))
        openMenu(1)
        label.performTextInput("내로우")
        assertEquals("내로우", calendar.savedSets.first().label)
        assertOffered("와이드")

        app.onNode(hasText("와이드")).performClick()

        waitFor(hasText("와이드") and isSelected())
        label.assertTextContains("와이드")
        assertEquals("와이드", calendar.savedSets.first().label)
    }

    @Test
    fun `offers the labels of this Exercise in all Workouts, and also takes a new one`() {
        val wallSit = newExercise("Wall sit", ExerciseType.Time, WeightUnit.Kg)
        val calendar = CalendarOnScreen(app, airSquat, wallSit)
        calendar.show(
            entry(25, 22, 20),
            others = listOf(earlier(9, airSquat, "와이드", "내로우"), earlier(2, wallSit, "본운동"))
        )
        fun labels() = calendar.savedSets.map { it.label }

        openMenu(1)
        assertOffered("내로우", "와이드")
        app.onNode(hasText("와이드") and isSelectable()).performClick()
        label.assertTextContains("와이드")
        close()
        app.onNode(hasText("와이드")).assertExists()

        // Not only what is saved is offered, but also what is on screen
        openMenu(2)
        assertOffered("와이드", "내로우")
        label.performTextInput("정리")
        close()
        openMenu(3)
        assertOffered("정리", "와이드", "내로우")
        assertEquals(listOf("와이드", "정리", ""), labels())

        app.onNode(hasText("정리") and isSelectable()).performClick()
        waitFor(hasText("정리") and isSelected())
        assertEquals("정리", labels().last())
        app.onNode(hasText("정리") and isSelectable()).performClick()
        label.assertTextContains("")
        assertEquals("", labels().last())
    }

    @Test
    fun `a typed label gets the spelling of the other Sets, but not under the hands of the user`() {
        calendar.show(entry(25, 22), others = listOf(earlier(9, airSquat, "본운동")))
        openMenu(1)
        waitFor(hasText("본운동"))

        label.performTextInput("본 운동")
        label.assertTextContains("본 운동")
        waitFor(hasText("본운동") and isSelected())
        assertEquals("본운동", calendar.savedSets.first().label)

        note.performClick()
        label.assertTextContains("본운동")
        note.performTextInput("천천히 내려가기")
        close()
        app.onNode(hasText("본운동 · 천천히 내려가기")).assertExists()
    }

    /** The labels to choose from, in their order. */
    private fun assertOffered(vararg labels: String) {
        val isLabel = isSelectable() and hasText(text(R.string.logging_warm_up_set)).not() and
            hasAnyAncestor(isDialog())
        app.waitUntilNodeCount(isLabel, labels.size, WAIT_LIMIT)
        val offered = app.onAllNodes(isLabel).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].single().text }
        assertEquals(labels.toList(), offered)
    }

    private val label
        get() = app.onNode(hasSetTextAction() and hasText(text(R.string.logging_label)))

    private val note
        get() = app.onNode(hasSetTextAction() and hasText(text(R.string.logging_note)))

    private fun menu(set: Int) = app.onNode(
        hasContentDescription(text(R.string.menu_of, text(R.string.logging_set_number, set)))
    )

    private fun openMenu(set: Int) {
        menu(set).performClick()
        waitFor(hasText(text(R.string.logging_note)))
    }

    private fun close() {
        val close = hasContentDescription(text(R.string.close))
        app.onNode(close).performClick()
        app.waitUntilDoesNotExist(close, WAIT_LIMIT)
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
