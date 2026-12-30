package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class MarkWarmUpTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val backSquat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val calendar by lazy { CalendarOnScreen(app, backSquat) }

    private fun showSets(vararg values: PartValues) {
        val sets = values.mapIndexed { index, it -> WorkoutSet("$index", listOf(it)) }
        calendar.show(WorkoutEntry("a", backSquat.id, sets))
    }

    private fun showThreeSets() = showSets(
        PartValues(2_500, WeightUnit.Kg, 8),
        PartValues(4_250, WeightUnit.Kg, 5),
        PartValues(6_250, WeightUnit.Kg, 5)
    )

    @Test
    fun `a tap on the number marks a Warm-up Set, and the others are numbered from 1`() {
        showThreeSets()
        assertNumbers("1", "2", "3")

        number(1).performClick()
        assertNumbers("W", "1", "2")
        number(1).performClick()
        assertNumbers("W", "W", "1")
        assertEquals(listOf(true, true, false), calendar.savedSets.map { it.warmUp })

        app.onNodeWithText(text(R.string.logging_add_set)).performClick()
        assertNumbers("W", "W", "1", "2")

        app.onNode(isWarmUp).performClick()
        assertNumbers("1", "W", "2", "3")
    }

    @Test
    @Config(qualifiers = "+en")
    fun `a screen reader hears that it is a Warm-up Set, and what a tap does, in English`() =
        assertSpoken(
            listOf("Set 1", "mark as a warm-up set"),
            listOf("Warm-up set 1", "remove the warm-up mark"),
            listOf("Warm-up set 1: Weight", "Warm-up set 1: Reps", "Warm-up set 1: Done")
        )

    @Test
    @Config(qualifiers = "+ko")
    fun `a screen reader hears that it is a Warm-up Set, and what a tap does, in Korean`() =
        assertSpoken(
            listOf("1세트", "워밍업 세트로 표시"),
            listOf("워밍업 세트 1", "워밍업 표시 해제"),
            listOf("워밍업 세트 1: 무게", "워밍업 세트 1: 횟수", "워밍업 세트 1: 완료")
        )

    /** Compares the name of the number, and then what a tap on it does. */
    private fun assertSpoken(before: List<String>, after: List<String>, inRow: List<String>) {
        showSets(PartValues(2_500, WeightUnit.Kg, 8))
        assertEquals(before, spoken())
        number(1).assertIsOff().performClick()

        assertEquals(after, spoken())
        app.onNode(isWarmUp).assertIsOn()
        val (weight, reps, tick) = inRow
        listOf(weight, reps).forEach {
            app.onNode(hasSetTextAction() and hasText(it)).assertExists()
        }
        app.onNode(hasContentDescription(tick)).performClick()
        assertEquals(listOf(true), calendar.savedSets.map { it.performed })
    }

    private fun spoken(): List<String?> {
        app.waitForIdle()
        val number = app.onAllNodes(isToggleable()).fetchSemanticsNodes().first().config
        return number[SemanticsProperties.ContentDescription] +
            number[SemanticsActions.OnClick].label
    }

    @Test
    fun `the number is large enough to tap, and the keyboard still goes to the next value`() {
        showThreeSets()
        number(1).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)

        val weight = app.onNode(hasText(text(R.string.logging_weight_of_set, 2)))
        weight.performClick()
        number(2).performClick()

        val inWarmUp = text(R.string.logging_of_warm_up, 1, text(R.string.logging_weight))
        app.onNode(hasText(inWarmUp)).assertIsFocused().performImeAction()
        val reps = text(R.string.logging_of_warm_up, 1, text(R.string.logging_reps))
        app.onNode(hasText(reps)).assertIsFocused()
    }

    private val isWarmUp get() = hasContentDescription(text(R.string.logging_warm_up_number, 1))

    private fun number(number: Int) =
        app.onNode(hasContentDescription(text(R.string.logging_set_number, number)))

    private fun assertNumbers(vararg expected: String) {
        app.waitForIdle()
        val ticksAndNumbers = app.onAllNodes(isToggleable()).fetchSemanticsNodes()
        val numbers = ticksAndNumbers.filter { SemanticsProperties.Text in it.config }
        assertEquals(
            expected.toList(),
            numbers.map { it.config[SemanticsProperties.Text].single().text }
        )
    }

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
