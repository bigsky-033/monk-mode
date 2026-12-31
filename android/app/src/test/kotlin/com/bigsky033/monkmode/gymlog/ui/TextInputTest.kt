package com.bigsky033.monkmode.gymlog.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.bigsky033.monkmode.app.MainActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class TextInputTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val field get() = app.onNode(hasSetTextAction())

    @Test
    fun `gives every change, but not the text it starts with`() {
        val changes = mutableListOf<String>()
        show { TextInput(rememberTextInput("40", onChange = changes::add), "Weight") }
        app.waitForIdle()
        assertEquals(emptyList(), changes)

        field.performTextReplacement("42")
        app.waitForIdle()
        field.performTextReplacement("40")
        app.waitForIdle()

        assertEquals(listOf("42", "40"), changes)
    }

    @Test
    fun `gives a change at once, also when the field disappears in the same moment`() {
        var isShown by mutableStateOf(true)
        val changes = mutableListOf<String>()
        show { if (isShown) TextInput(rememberTextInput("", onChange = changes::add), "Weight") }

        val type = field.fetchSemanticsNode().config[SemanticsActions.InsertTextAtCursor]
        app.runOnUiThread {
            type.action?.invoke(AnnotatedString("4"))
            type.action?.invoke(AnnotatedString("2"))
            assertEquals(listOf("4", "42"), changes)
            isShown = false
        }

        field.assertDoesNotExist()
        assertEquals(listOf("4", "42"), changes)
    }

    @Test
    fun `gives the text also after an undo, which some keyboards offer`() {
        val changes = mutableListOf<String>()
        lateinit var input: TextInputState
        show {
            input = rememberTextInput("40", onChange = changes::add)
            TextInput(input, "Weight")
        }
        field.performTextReplacement("42")

        app.runOnIdle { input.text.undoState.undo() }

        field.assertTextEquals("Weight", "40")
        assertEquals(listOf("42", "40"), changes)
    }

    @Test
    fun `follows the saved value, but not while the user types`() {
        var saved by mutableStateOf("100")
        val changes = mutableListOf<String>()
        lateinit var focus: FocusManager
        show {
            focus = LocalFocusManager.current
            TextInput(rememberTextInput(saved, onChange = changes::add), "Weight")
        }
        saved = "45"
        field.assertTextEquals("Weight", "45")

        field.requestFocus()
        saved = "50"
        field.assertTextEquals("Weight", "45")
        field.performTextReplacement("7.")
        saved = "7"
        field.assertTextEquals("Weight", "7.")

        app.runOnIdle { focus.clearFocus() }
        field.assertTextEquals("Weight", "7")
        assertEquals(listOf("7."), changes)
    }

    @Test
    fun `gives the same text again when the user types it again`() {
        val changes = mutableListOf<String>()
        show { NumberInput(rememberTextInput("", onChange = changes::add), "Weight") }

        field.performTextInput("8")
        field.performTextInputSelection(TextRange(0, 1))
        field.performTextInput("8")
        field.performTextReplacement("8")

        assertEquals(listOf("8", "8", "8"), changes)
    }

    @Test
    fun `gives a text again that was typed over a newer saved value`() {
        var saved by mutableStateOf("100")
        val changes = mutableListOf<String>()
        show { TextInput(rememberTextInput(saved, onChange = changes::add), "Weight") }
        saved = "45"
        app.waitForIdle()

        field.performTextReplacement("100")

        assertEquals(listOf("100"), changes)
    }

    @Test
    fun `a field that scrolls back into view shows the newer value and writes nothing`() {
        var saved by mutableStateOf("40")
        val changes = mutableListOf<String>()
        val list = LazyListState()
        lateinit var focus: FocusManager
        show {
            focus = LocalFocusManager.current
            LazyColumn(Modifier.height(200.dp), list) {
                item { TextInput(rememberTextInput(saved, onChange = changes::add), "Weight") }
                items(50) { Text("Row $it") }
            }
        }
        field.performTextReplacement("42")
        app.runOnIdle { focus.clearFocus() }

        app.runOnIdle { runBlocking { list.scrollToItem(40) } }
        field.assertDoesNotExist()
        saved = "45"
        app.runOnIdle { runBlocking { list.scrollToItem(0) } }

        field.assertTextEquals("Weight", "45")
        assertEquals(listOf("42"), changes)
    }

    @Test
    fun `typing replaces the number that was tapped`() {
        val changes = mutableListOf<String>()
        show { NumberInput(rememberTextInput("100", onChange = changes::add), "Weight") }

        field.performClick()
        field.performTextInput("4")
        field.performTextInput("2")

        assertEquals(listOf("4", "42"), changes)
    }

    @Test
    fun `typing replaces the number also when the first key comes right with the focus`() {
        val changes = mutableListOf<String>()
        show { NumberInput(rememberTextInput("100", onChange = changes::add), "Weight") }

        val actions = field.fetchSemanticsNode().config
        app.runOnUiThread {
            actions[SemanticsActions.RequestFocus].action?.invoke()
            actions[SemanticsActions.InsertTextAtCursor].action?.invoke(AnnotatedString("4"))
        }
        field.performTextInput("2")

        assertEquals(listOf("4", "42"), changes)
    }

    @Test
    fun `a second tap places the cursor while the keyboard is open`() {
        val changes = mutableListOf<String>()
        show { NumberInput(rememberTextInput("100", onChange = changes::add), "Weight") }

        field.performClick()
        app.setKeyboard(isOpen = true)
        tapAtTheEnd()
        field.performTextInput("5")

        assertEquals(listOf("1005"), changes)
    }

    @Test
    fun `typing replaces the number after the keyboard was closed`() {
        val changes = mutableListOf<String>()
        show { NumberInput(rememberTextInput("100", onChange = changes::add), "Weight") }
        field.performClick()
        app.setKeyboard(isOpen = true)
        field.performTextInput("9")

        app.setKeyboard(isOpen = false)
        tapAtTheEnd()
        field.performTextInput("10")

        assertEquals(listOf("9", "10"), changes)
    }

    @Test
    fun `typing replaces the number after the user comes back to the app`() {
        val changes = mutableListOf<String>()
        show { NumberInput(rememberTextInput("100", onChange = changes::add), "Weight") }
        field.performClick()
        field.performTextInput("9")

        app.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        app.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        tapAtTheEnd()
        field.performTextInput("10")

        assertEquals(listOf("9", "10"), changes)
    }

    private fun tapAtTheEnd() {
        // Otherwise it would be a double tap, which selects a word
        app.mainClock.advanceTimeBy(1_000)
        field.performTouchInput { click(centerRight) }
    }

    @Test
    fun `what a field does not accept cannot be typed`() {
        val changes = mutableListOf<String>()
        show {
            val input = rememberTextInput("", accepts = { "x" !in it }, onChange = changes::add)
            NumberInput(input, "Weight")
        }

        field.performTextInput("4")
        field.performTextInput("x")
        field.performTextInput("2")

        assertEquals(listOf("4", "42"), changes)
        field.assertTextEquals("Weight", "42")
    }

    @Test
    fun `a number shows the text below it, and a screen reader says the whole word`() {
        val unit = SmallText("lb", "pounds")
        show { NumberInput(rememberTextInput("100") {}, "Weight", smallText = unit) }

        field.assertTextEquals("100", "lb", "Weight")
        field.assertContentDescriptionEquals("pounds")
    }

    @Test
    fun `the Search key closes the keyboard`() {
        var isClosed = false
        val keyboard = object : SoftwareKeyboardController {
            override fun show() = Unit
            override fun hide() {
                isClosed = true
            }
        }
        show {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                TextInput(rememberTextInput("") {}, "Search", imeAction = ImeAction.Search)
            }
        }

        field.performImeAction()

        app.runOnIdle { assertTrue(isClosed) }
    }

    /** On two lines, it would hide the text. */
    @Test
    @Config(fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `with a large text size, the name above a text stays on one line`() {
        var width by mutableStateOf(300.dp)
        show {
            TextInput(
                rememberTextInput("20–25", onChange = {
                }),
                "Reps or time",
                Modifier.width(width)
            )
        }
        assertEquals("Reps or time" to 1, nameOfField())

        width = 120.dp

        assertEquals("Reps or time" to 1, nameOfField())
    }

    /** The text, and on how many lines it is. */
    private fun nameOfField(): Pair<String, Int> {
        val layouts = mutableListOf<TextLayoutResult>()
        app.onNodeWithText("Reps or time", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        return layout.layoutInput.text.text to layout.lineCount
    }

    private fun show(content: @Composable () -> Unit) =
        app.runOnUiThread { app.activity.setContent(content = content) }
}
