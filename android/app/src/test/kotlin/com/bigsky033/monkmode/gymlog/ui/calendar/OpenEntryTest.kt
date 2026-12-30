package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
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
        val menu = hasContentDescription(text(R.string.logging_more_of_entry, "Hip thrust"))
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

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
