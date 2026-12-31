package com.bigsky033.monkmode.gymlog.ui

import androidx.activity.compose.setContent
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

    @Test
    fun `the page stays where it is while the user types a note`() {
        app.runOnUiThread {
            app.activity.setContent {
                ScrollingPage(sides = 16.dp) {
                    repeat(20) { NoteInput(note = "", label = "Note", onChange = {}) }
                }
            }
        }
        val note = app.onAllNodes(hasSetTextAction())[5]
        note.performScrollTo().performClick()
        val places = "Slow".map {
            note.performTextInput("$it")
            note.assertIsDisplayed().fetchSemanticsNode().positionInRoot.y
        }

        assertEquals(1, places.toSet().size, "$places")
    }
}
