package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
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
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the open entry shows besides its Sets. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class OpenEntryTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val hipThrust = newExercise("Hip thrust", ExerciseType.WeightAndReps, WeightUnit.Kg)
        .copy(fixedNote = "벤치 낮은 쪽\n")
    private val airSquat = newExercise("Air squat", ExerciseType.Reps, WeightUnit.Kg)
    private val calendar by lazy { CalendarOnScreen(app, hipThrust, airSquat) }
    private val entries = listOf(hipThrust, airSquat).map {
        val set = WorkoutSet("Set of ${it.name}", listOf(PartValues(reps = 12)))
        WorkoutEntry(it.name, it.id, listOf(set))
    }.toTypedArray()

    @Test
    fun `the note of an entry is saved while it is typed, and only the open entry shows it`() {
        calendar.show(*entries)
        val menu = hasContentDescription(text(R.string.menu_of, "Hip thrust"))
        app.onNode(menu).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        val field = hasSetTextAction() and hasText(text(R.string.logging_note))
        waitFor(field)

        app.onNode(field).performTextInput("출장지\n헬스장")
        assertEquals(listOf("출장지\n헬스장", ""), calendar.saved().entries.map { it.note })
        app.onNode(hasContentDescription(text(R.string.close))).performClick()
        app.waitUntilDoesNotExist(field, WAIT_LIMIT)

        val note = hasText("출장지\n헬스장")
        app.onNode(note).assertExists()
        app.onNode(hasText("Air squat")).performClick()
        app.onNode(note).assertDoesNotExist()
        app.onNode(hasText("Hip thrust")).performClick()
        app.onNode(menu).performClick()
        waitFor(field)
        app.onNode(field).assertTextContains("출장지\n헬스장")
    }

    @Test
    fun `an open entry shows the Fixed Note of its Exercise`() {
        calendar.show(*entries)

        app.onNode(hasText("벤치 낮은 쪽")).assertExists()

        app.onNode(hasText("Air squat")).performClick()
        app.onNode(hasText("벤치 낮은 쪽")).assertDoesNotExist()
    }

    @Test
    fun `the Workout stays where it was when the user comes back from another screen`() {
        val sets = List(5) { WorkoutSet("Set $it", listOf(PartValues(reps = 25))) }
        calendar.show(entries.first(), WorkoutEntry("Air squat", airSquat.id, sets))
        app.onNode(hasText("Air squat")).performClick()
        app.waitForIdle()
        val end = scrolled()
        // Now the end of the card is below the screen
        app.onNode(workout).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -20f) }
        app.waitForIdle()
        val place = scrolled()
        assertTrue(place in 1f..<end, "$place of $end")

        // The screen is built anew then, too
        calendar.endAndRestart(minutes = 0)

        assertEquals(place, scrolled())
    }

    @Test
    fun `an entry that opens is in view, also when Android has ended the app in between`() {
        fun entry(exercise: Exercise, sets: Int) = WorkoutEntry(
            id = "${exercise.name} of yesterday",
            exerciseId = exercise.id,
            sets = List(sets) { set ->
                val values = listOf(PartValues(reps = 12))
                WorkoutSet("${exercise.name} $set", values, performed = true)
            }
        )
        val yesterday = calendar.today.minusDays(1)
        val finished = Workout(
            date = yesterday,
            entries = listOf(entry(hipThrust, sets = 8), entry(airSquat, sets = 2)),
            finished = true
        )
        calendar.show(entries.first(), others = listOf(finished))
        calendar.goTo(yesterday)
        app.runOnIdle {
            calendar.viewModel.edit()
            // So that this entry is the one to go on with
            calendar.viewModel.untick("Hip thrust 0")
        }
        app.onNode(hasText("Air squat")).performScrollTo().performClick()

        // After this time, today is shown first
        calendar.endAndRestart(minutes = 6)
        calendar.goTo(yesterday)
        app.onNode(hasText("Air squat")).performScrollTo().performClick()

        app.onNode(hasText("Air squat") and isHeading()).assertIsDisplayed()
    }

    @Test
    fun `the next entry is in view when it takes the place of a removed one`() {
        fun squats(id: String, sets: Int) = WorkoutEntry(
            id = id,
            exerciseId = airSquat.id,
            sets = List(sets) { WorkoutSet("$id $it", listOf(PartValues(reps = 12))) }
        )
        val first = entries.first().run { copy(sets = sets.map { it.copy(performed = true) }) }
        calendar.show(first, squats("short", sets = 1), squats("long", sets = 6))
        assertEquals(0f, scrolled())

        app.runOnIdle { calendar.viewModel.removeEntry("short") }
        app.waitForIdle()

        // The end of its card was below the screen
        assertTrue(scrolled() > 0f)
    }

    private val workout get() = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy) and
        hasAnyDescendant(hasContentDescription(text(R.string.menu_of, "Air squat")))

    private fun scrolled(): Float = app.onNode(workout).fetchSemanticsNode()
        .config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
