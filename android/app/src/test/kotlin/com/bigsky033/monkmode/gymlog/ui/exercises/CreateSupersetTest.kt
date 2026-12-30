package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.endAndRestart
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with its real database, from the first tap to the numbers in the log. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class CreateSupersetTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    @Test
    @Config(qualifiers = "+en")
    fun `one weight and two rep counts, also after a restart, in English`() = logSharedWeight()

    @Test
    @Config(qualifiers = "+ko")
    fun `one weight and two rep counts, also after a restart, in Korean`() = logSharedWeight()

    private fun logSharedWeight() {
        startCreating("Preacher curl + Hammer curl")
        nameParts("Preacher", "Hammer")
        choose("lb")

        restart()

        waitFor(hasText("lb"))
        app.onNodeWithText("lb").assertIsSelected()
        app.onNodeWithText(text(R.string.create_exercise_same_weight)).assertIsSelected()
        app.onNode(partName(1)).assert(hasText("Preacher"))
        app.onNode(partName(2)).assert(hasText("Hammer"))
        create()
        val weight = text(R.string.logging_weight_of_set, 1)
        val reps = text(R.string.logging_reps_of_set, 1)
        type(weight to "9", "Preacher, $reps" to "11", "Hammer, $reps" to "12")
        tick.performClick()

        restart()

        waitFor(hasContentDescription(text(R.string.logging_tick_of_set, 1)))
        tick.assertIsOn()
        assertEquals(listOf("9", "11", "12"), shownNumbers())
    }

    @Test
    @Config(qualifiers = "+en")
    fun `reps only for two Parts, next to the single Exercise with its own Sets`() {
        startCreating("Box jump")
        choose(text(R.string.exercise_type_reps))
        create()
        type("Reps of set 1" to "9")
        tick.performClick()

        openPicker()
        search("Box jump + Burpee")
        tap(text(R.string.exercises_create, "Box jump + Burpee"))
        choose(text(R.string.exercise_type_superset))
        nameParts("Box jump", "Burpee")
        // The first one is the type of the Exercise itself
        listOf(1, 2).forEach { part ->
            val reps = app.onAllNodes(hasText("Reps") and isSelectable())[part]
            reps.performScrollTo().performClick()
        }
        app.onNodeWithText("Same weight for all parts").assertDoesNotExist()
        app.onNodeWithText("Default unit").assertDoesNotExist()
        create()
        type("Box jump, Reps of set 1" to "10", "Burpee, Reps of set 1" to "8")
        assertEquals(listOf("10", "8"), shownNumbers())

        // The other one still has only its own number, and the search finds both
        app.onAllNodes(hasText("Box jump")).onFirst().performScrollTo().performClick()
        waitFor(hasSetTextAction() and hasText("Reps of set 1"))
        assertEquals(listOf("9"), shownNumbers())
        openPicker()
        search("Box jump")
        val found = hasText("Box jump", substring = true) and hasText("Reps", substring = true)
        app.waitUntil(WAIT_LIMIT) { app.onAllNodes(found).fetchSemanticsNodes().size >= 2 }
    }

    @Test
    @Config(qualifiers = "+en")
    fun `a third Part, separate weights, and no name twice`() {
        startCreating("Curls")
        app.onNodeWithContentDescription("Remove part 1").assertDoesNotExist()
        app.onNode(partName(2)).performScrollTo().performClick().assertIsFocused()
        choose("+ Add part")
        app.onNode(partName(2)).assertIsNotFocused()
        nameParts("Preacher", "Hammer", "hammer")
        app.onAllNodes(hasText("Default unit")).assertCountEquals(1)
        choose("Same weight for all parts")
        app.onAllNodes(hasText("Default unit")).assertCountEquals(3)

        app.onNodeWithText("Create").performScrollTo().performClick()

        waitFor(partName(3) and hasText("Another part already has this name."))
        app.onNodeWithContentDescription("Remove part 2").performScrollTo().performClick()
        app.onNodeWithText("Another part already has this name.").assertDoesNotExist()
        app.onNode(partName(2)).assert(hasText("hammer"))
        app.onAllNodes(hasText("lb")).onLast().performScrollTo().performClick()
        create()

        val fields = listOf("Weight of set 1", "Reps of set 1")
        type(
            "Preacher, ${fields[0]}" to "9",
            "Preacher, ${fields[1]}" to "12",
            "hammer, ${fields[0]}" to "20",
            "hammer, ${fields[1]}" to "11"
        )
        assertEquals(listOf("9", "12", "20", "11"), shownNumbers())
        app.onNodeWithContentDescription("Preacher, Weight unit").assert(hasText("kg"))
        app.onNodeWithContentDescription("hammer, Weight unit").assert(hasText("lb"))
    }

    private fun startCreating(name: String) {
        activity.setup()
        tap(text(R.string.calendar_start_empty))
        waitFor(hasText(text(R.string.logging_add_exercise)))
        search(name)
        tap(text(R.string.exercises_create, name))
        if (name != "Box jump") choose(text(R.string.exercise_type_superset))
    }

    private fun nameParts(vararg names: String) = names.forEachIndexed { index, name ->
        app.onNodeWithText(text(R.string.create_exercise_create)).assertIsNotEnabled()
        app.onNode(partName(index + 1)).performScrollTo().performTextReplacement(name)
    }

    private fun partName(number: Int) =
        hasSetTextAction() and hasText(text(R.string.create_exercise_part_name, number))

    private fun create() {
        app.onNodeWithText(text(R.string.create_exercise_create)).performScrollTo()
            .assertIsEnabled().performClick()
        app.waitUntilDoesNotExist(hasText(text(R.string.logging_add_exercise)), WAIT_LIMIT)
    }

    private fun openPicker() = tap(text(R.string.logging_add_exercise_button))

    private fun search(name: String) {
        val field = hasSetTextAction() and hasText(text(R.string.exercises_search))
        waitFor(field)
        app.onNode(field).performTextReplacement(name)
    }

    private fun choose(option: String) {
        app.onNodeWithText(option).performScrollTo().performClick()
    }

    /** Types each number into the field with its label. */
    private fun type(vararg numbers: Pair<String, String>) = numbers.forEach { (label, number) ->
        val field = hasSetTextAction() and hasText(label)
        waitFor(field)
        app.onNode(field).performTextInput(number)
    }

    private fun shownNumbers(): List<String> {
        app.waitForIdle()
        return app.onAllNodes(hasSetTextAction()).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.EditableText].text }
    }

    private val tick
        get() = app.onNodeWithContentDescription(text(R.string.logging_tick_of_set, 1))

    private fun restart() {
        app.waitForIdle()
        activity = activity.endAndRestart()
        app.waitForIdle()
    }

    private fun tap(text: String) {
        waitFor(hasText(text))
        app.onNodeWithText(text).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        activity.get().getString(id, *arguments)
}
