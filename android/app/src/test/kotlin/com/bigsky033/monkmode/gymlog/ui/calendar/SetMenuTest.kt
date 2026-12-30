package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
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
        openMenu(1)

        val warmUp = text(R.string.logging_warm_up_set)
        app.onNode(hasText(warmUp)).performClick()

        waitFor(hasText(warmUp) and isSelected())
        app.onNode(hasText("Air squat · $warmUp")).assertExists()
        assertEquals(listOf(true, false), calendar.savedSets.map { it.warmUp })
    }

    @Test
    fun `a Superset with a line for each Part has one menu, large enough to tap`() {
        calendar.show(entry(20, id = "b", exercise = superset))
        menu(1).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)

        openMenu(1)
        note.performTextInput("천천히 내려가기")

        assertEquals("천천히 내려가기", calendar.savedSets.single().note)
    }

    private val note
        get() = app.onNode(hasSetTextAction() and hasText(text(R.string.logging_note)))

    private fun menu(set: Int) =
        app.onNode(hasContentDescription(text(R.string.logging_more_of_set, set)))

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
