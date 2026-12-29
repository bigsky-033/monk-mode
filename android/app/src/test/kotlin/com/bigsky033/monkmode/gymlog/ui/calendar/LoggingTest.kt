package com.bigsky033.monkmode.gymlog.ui.calendar

import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.StringRes
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Runs the whole app, with its real database and clock. */
@OptIn(ExperimentalTestApi::class)
// The size of a small phone. The default is so low that entries are often out of view.
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class LoggingTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "+en")
    fun `logs a Workout with several Exercises, in English`() = logWorkout("Start empty")

    @Test
    @Config(qualifiers = "+ko")
    fun `logs a Workout with several Exercises, in Korean`() = logWorkout("빈 기록으로 시작")

    private fun logWorkout(startEmpty: String) {
        waitFor(startEmpty)
        app.onNodeWithText(startEmpty).performClick()
        create("Leg Press")

        // Without reps, the tick only moves the cursor to them
        weight(1).performTextInput("7,5")
        tick(1).performClick()
        tick(1).assertIsOff()
        reps(1).assertIsFocused()
        reps(1).performTextInput("12")
        tick(1).performClick()
        tick(1).assertIsOn()

        // The new row has the values of the one above. Typing replaces them.
        app.onNodeWithText(text(R.string.logging_add_set)).performClick()
        weight(2).assert(hasText("7.5"))
        tick(2).assertIsOff()
        reps(2).performClick()
        reps(2).performTextInput("10")
        reps(2).performImeAction()
        tick(2).assertIsOn()

        // A new and a known Exercise. The entry before is one line.
        tapAdd()
        create("Leg Curl")
        waitFor("2/2 ✓")
        reps(1).performTextInput("15")
        tapAdd()
        rowOf("Leg Press").performClick()
        waitForSheetToClose()
        waitFor("0/1")

        // A ticked value can still be changed, and everything is there when the entry opens again
        app.onNodeWithText("2/2 ✓").performClick()
        weight(1).performClick()
        weight(1).performTextInput("100")
        app.onAllNodesWithText("0/1").assertCountEquals(2)[0].performClick()
        reps(1).assert(hasText("15"))
        app.onNodeWithText("2/2 ✓").performClick()
        weight(1).assert(hasText("100"))
        reps(1).assert(hasText("12"))
        weight(2).assert(hasText("7.5"))
        reps(2).assert(hasText("10"))
    }

    @Test
    fun `a half-typed number stays as it is, and is tidy when the user leaves it`() {
        startWith("Leg Press")

        weight(1).performTextInput("7.")
        weight(1).assert(hasText("7."))
        reps(1).performClick()
        weight(1).assert(hasText("7.").not())
        weight(1).assert(hasText("7"))

        weight(1).performTextReplacement("7,5")
        weight(1).assert(hasText("7,5"))
        reps(1).performClick()
        weight(1).assert(hasText("7.5"))
    }

    @Test
    fun `what was typed last is saved, also when its field disappears in the same moment`() {
        startWith("Leg Press")
        tapAdd()
        create("Leg Curl")

        val type = weight(1).fetchSemanticsNode().config[SemanticsActions.InsertTextAtCursor]
        val add = app.onNodeWithText(text(R.string.logging_add_set))
            .fetchSemanticsNode().config[SemanticsActions.OnClick]
        val open = app.onNodeWithText("Leg Press")
            .fetchSemanticsNode().config[SemanticsActions.OnClick]
        app.runOnUiThread {
            "102.5".forEach { type.action?.invoke(AnnotatedString("$it")) }
            add.action?.invoke()
            type.action?.invoke(AnnotatedString("5"))
            open.action?.invoke()
        }

        waitFor("0/2")
        app.onNodeWithText("0/2").performClick()
        weight(1).assert(hasText("102.55"))
        weight(2).assert(hasText("102.5"))
    }

    @Test
    @Config(fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the longest number fits into its field at the largest text size`() {
        startWith("Leg Press")
        listOf("102.55", "1002.5", "1002.55").forEach {
            weight(1).performTextReplacement(it)
            weight(1).assert(hasText(it))

            val field = weight(1).fetchSemanticsNode()
            val texts = mutableListOf<TextLayoutResult>()
            field.config[SemanticsActions.GetTextLayoutResult].action?.invoke(texts)
            val space = field.size.width - with(app.density) { 8.dp.toPx() }
            val needed = texts.single().size.width
            assertTrue(needed <= space, "$it needs $needed of $space")
        }
    }

    @Test
    fun `a tick, the Done key and Add set close the keyboard`() {
        startWith("Leg Press")
        reps(1).performTextInput("12")
        reps(1).assertIsFocused()
        tick(1).performClick()
        reps(1).assertIsNotFocused()

        reps(1).performClick()
        reps(1).assertIsFocused()
        reps(1).performImeAction()
        reps(1).assertIsNotFocused()

        weight(1).performClick()
        weight(1).assertIsFocused()
        app.onNodeWithText(text(R.string.logging_add_set)).performClick()
        weight(1).assertIsNotFocused()
    }

    @Test
    fun `a screen reader finds the fields of a Set, and says the name and the number`() {
        startWith("Leg Press")
        weight(1).performTextInput("7.5")

        listOf(
            weight(1) to listOf("7.5", text(R.string.logging_weight_of_set, 1)),
            reps(1) to listOf("", text(R.string.logging_reps_of_set, 1))
        ).forEach { (field, expected) ->
            val node = field.fetchSemanticsNode()
            val forAndroid = node.asAndroidGetsIt()
            // It reads the texts inside of the field too, as long as they are not found on their own
            val texts = app.onAllNodes(hasParent(hasId(node.id)), useUnmergedTree = true)
                .fetchSemanticsNodes().map { it.asAndroidGetsIt() }
                .filter { it.text != null && !it.isScreenReaderFocusable && !it.isFocusable }

            assertEquals(expected, (listOf(forAndroid) + texts).map { "${it.text}" })
            assertEquals("android.widget.EditText", forAndroid.className)
            assertTrue(forAndroid.isScreenReaderFocusable)
        }
    }

    @Test
    fun `a double tap adds an Exercise only once`() {
        startWith("Leg Press")
        tapAdd()

        val tap = rowOf("Leg Press").fetchSemanticsNode().config[SemanticsActions.OnClick]
        app.runOnUiThread { repeat(2) { tap.action?.invoke() } }

        waitForSheetToClose()
        app.onAllNodesWithText("Leg Press").assertCountEquals(2)
    }

    @Test
    fun `turning the phone while the sheet closes adds a new Exercise only once`() {
        tapStart()
        openCreate("Leg Press")

        turnWhileSheetCloses(app.onNodeWithText(text(R.string.create_exercise_create)))

        waitForSheetToClose()
        waitFor(text(R.string.logging_add_set))
        app.onAllNodesWithText("Leg Press").assertCountEquals(1)
    }

    @Test
    fun `turning the phone while the sheet closes adds a known Exercise only once`() {
        startWith("Leg Press")
        tapAdd()

        turnWhileSheetCloses(rowOf("Leg Press"))

        waitForSheetToClose()
        waitFor("0/1")
        app.onAllNodesWithText("Leg Press").assertCountEquals(2)
    }

    /** Taps [button], and lets Android create the screen again in the middle of the animation that follows. */
    private fun turnWhileSheetCloses(button: SemanticsNodeInteraction) {
        val top = button.top()
        app.mainClock.autoAdvance = false
        button.performClick()
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeByFrame()
            button.top() > top
        }
        app.activityRule.scenario.recreate()
        app.mainClock.autoAdvance = true
    }

    private fun SemanticsNodeInteraction.top() = fetchSemanticsNode().positionInRoot.y

    @Test
    @Config(qualifiers = "+h320dp")
    fun `what the user needs next is in view, also in the little space above a keyboard`() {
        startWith("Leg Press")
        val addSet = app.onNodeWithText(text(R.string.logging_add_set))
        repeat(4) { addSet.performClick() }
        addSet.assertIsDisplayed()

        app.onNodeWithText("Leg Press").performScrollTo()
        weight(4).assertIsNotDisplayed()
        weight(3).requestFocus()
        weight(4).assertIsDisplayed()

        tapAdd()
        create("Leg Curl")
        app.onNodeWithText("Leg Press").performScrollTo().performClick()
        // The five Sets above it disappear, so it moves far up
        app.onNodeWithText("Leg Curl").performScrollTo().performClick()
        app.onNodeWithText("Leg Curl").assertIsDisplayed()
    }

    private fun startWith(exercise: String) {
        tapStart()
        create(exercise)
    }

    private fun tapStart() {
        waitFor(text(R.string.calendar_start_empty))
        app.onNodeWithText(text(R.string.calendar_start_empty)).performClick()
    }

    private fun weight(set: Int) =
        app.onNode(hasSetTextAction() and hasText(text(R.string.logging_weight_of_set, set)))

    private fun reps(set: Int) =
        app.onNode(hasSetTextAction() and hasText(text(R.string.logging_reps_of_set, set)))

    private fun tick(set: Int) =
        app.onNodeWithContentDescription(text(R.string.logging_tick_of_set, set))

    private fun hasId(id: Int) = SemanticsMatcher("has the id $id") { it.id == id }

    /** The tree of Compose, which the other tests see, is not the one that Android gets. */
    private fun SemanticsNode.asAndroidGetsIt(): AccessibilityNodeInfo {
        val provider = (root as ViewRootForTest).view.accessibilityNodeProvider
        return checkNotNull(provider.createAccessibilityNodeInfo(id))
    }

    private fun tapAdd() {
        app.onNodeWithText(text(R.string.logging_add_exercise_button))
            .performScrollTo().performClick()
        waitFor(text(R.string.logging_add_exercise))
    }

    /** The row of an Exercise in the search, as soon as the list is there. */
    private fun rowOf(name: String): SemanticsNodeInteraction {
        val row = hasText(name) and hasText(text(R.string.exercise_type_weight_and_reps))
        app.waitUntilExactlyOneExists(row, WAIT_LIMIT)
        return app.onNode(row)
    }

    /** Creates an Exercise from the search that is open. */
    private fun create(name: String) {
        openCreate(name)
        app.onNodeWithText(text(R.string.create_exercise_create)).performClick()
        waitForSheetToClose()
        waitFor(name)
    }

    private fun openCreate(name: String) {
        waitFor(text(R.string.exercises_search))
        app.onNode(hasSetTextAction() and hasText(text(R.string.exercises_search)))
            .performTextReplacement(name)
        waitFor(text(R.string.exercises_create, name))
        app.onNodeWithText(text(R.string.exercises_create, name)).performClick()
        waitFor(text(R.string.create_exercise_create))
    }

    private fun waitForSheetToClose() =
        app.waitUntilDoesNotExist(hasText(text(R.string.logging_add_exercise)), WAIT_LIMIT)

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
