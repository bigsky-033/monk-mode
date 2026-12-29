package com.bigsky033.monkmode.gymlog.ui

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.activity.compose.setContent
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.requestFocus
import com.bigsky033.monkmode.app.MainActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Talks to a [NumberInput] as a keyboard does. Each keyboard has its own way to send a number. */
@RunWith(RobolectricTestRunner::class)
class KeyboardConnectionTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun `the same number typed again counts, however the keyboard sends it`() {
        val ways = mapOf<String, InputConnection.() -> Unit>(
            "as a key" to { press(KeyEvent.KEYCODE_5) },
            "as a text" to { commitText("5", 1) },
            "as a text that can still change" to { setComposingText("5", 1) },
            "together with something else" to {
                beginBatchEdit()
                commitText("5", 1)
                finishComposingText()
                endBatchEdit()
            }
        )
        show("5")
        ways.forEach { (way, type) -> assertEquals(listOf("5"), changes(type), way) }
    }

    @Test
    fun `the same number typed again counts also in the newer ways to send it`() {
        val ways = mapOf<String, InputConnection.() -> Unit>(
            "as a text" to { commitText("5", 1, null) },
            "as a text that can still change" to { setComposingText("5", 1, null) },
            "in place of the old one" to { replaceText(0, 1, "5", 1, null) }
        )
        show("5")
        ways.forEach { (way, type) -> assertEquals(listOf("5"), changes(type), way) }
    }

    @Test
    fun `moving the cursor is not typing`() {
        show("5")

        assertEquals(emptyList(), changes { setSelection(1, 1) })
        val changes = changes {
            commitText("6", 1)
            setSelection(0, 0)
        }
        assertEquals(listOf("6"), changes)
    }

    @Test
    fun `several characters at once are one number`() {
        show("100")

        assertEquals(listOf("47.5"), changes { commitText("47.5", 1) })
    }

    /** Gboard sends digits as keys, but a decimal point as a text. */
    @Test
    fun `characters stay in the order in which the keyboard sends them`() {
        show("100")

        val changes = changes {
            press(KeyEvent.KEYCODE_4)
            press(KeyEvent.KEYCODE_7)
            commitText(".", 1)
            press(KeyEvent.KEYCODE_2)
            press(KeyEvent.KEYCODE_DEL)
            commitText("5", 1)
        }

        assertEquals(listOf("4", "47", "47.", "47.2", "47.", "47.5"), changes)
        field.assertTextEquals("47.5", "Weight")
    }

    @Test
    fun `characters stay in order also when the keyboard sends them together`() {
        show("100")

        val changes = changes {
            repeat(2) { beginBatchEdit() }
            commitText("4", 1)
            press(KeyEvent.KEYCODE_7)
            commitText(".", 1)
            press(KeyEvent.KEYCODE_5)
            commitText("0", 1)
            repeat(2) { endBatchEdit() }
        }

        assertEquals("47.50", changes.last())
    }

    private val field get() = app.onNode(hasSetTextAction())
    private lateinit var focus: FocusManager
    private val heard = mutableListOf<String>()

    /** A field that goes back to [number] when it loses the focus. */
    private fun show(number: String) = app.runOnUiThread {
        app.activity.setContent {
            focus = LocalFocusManager.current
            NumberInput(rememberTextInput(number, onChange = heard::add), "Weight")
        }
    }

    /** What the field reports when [type] happens all at once, right after it got the focus. */
    private fun changes(type: InputConnection.() -> Unit): List<String> {
        app.runOnIdle { focus.clearFocus() }
        app.waitForIdle()
        heard.clear()
        field.requestFocus()
        app.runOnIdle { keyboardConnection().type() }
        app.waitForIdle()
        return heard.toList()
    }

    private fun keyboardConnection(): InputConnection =
        app.activity.window.decorView.andItsChildren()
            .firstNotNullOf { it.onCreateInputConnection(EditorInfo()) }

    private fun View.andItsChildren(): Sequence<View> = sequence {
        yield(this@andItsChildren)
        val group = this@andItsChildren as? ViewGroup ?: return@sequence
        for (i in 0 until group.childCount) yieldAll(group.getChildAt(i).andItsChildren())
    }

    private fun InputConnection.press(key: Int) {
        sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }
}
