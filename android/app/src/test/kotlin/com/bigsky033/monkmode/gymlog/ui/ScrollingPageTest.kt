package com.bigsky033.monkmode.gymlog.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.app.MainActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class ScrollingPageTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    /** Of the page. The keyboard takes away a part of it. */
    private var height by mutableStateOf(600.dp)

    @Test
    fun `the page stays where it is while the user types a note`() {
        showNotes()
        val note = app.onAllNodes(hasSetTextAction())[5]
        note.performScrollTo().performClick()
        val places = "Slow".map {
            note.performTextInput("$it")
            note.assertIsDisplayed().fetchSemanticsNode().positionInRoot.y
        }

        assertEquals(1, places.toSet().size, "$places")
    }

    @Test
    fun `the last field stays in view when the keyboard opens and when it grows`() {
        // Shorter than the screen, a bit longer, and much longer
        listOf(6, 7, 20).forEach { count ->
            height = 600.dp
            showNotes(count)
            val note = app.onAllNodes(hasSetTextAction())[count - 1]
            note.performScrollTo().performClick()
            note.assertIsWhole()
            height = 300.dp
            note.assertIsWhole()

            repeat(3) {
                note.performTextInput("\n")
                note.assertIsWhole()
            }
        }
    }

    private fun showNotes(count: Int = 20) = app.runOnUiThread {
        app.activity.setContent {
            ScrollingPage(sides = 16.dp, modifier = Modifier.height(height)) {
                repeat(count) { NoteInput(note = "", label = "Note", onChange = {}) }
            }
        }
    }

    private fun SemanticsNodeInteraction.assertIsWhole() {
        val node = assertIsDisplayed().fetchSemanticsNode()
        assertEquals(node.size.height.toFloat(), node.boundsInRoot.height)
    }
}
