package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class RoutineNameSheetTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val draft = RoutineNameDraft(SavedStateHandle())

    @Test
    fun `typing replaces a name that is only a suggestion`() {
        draft.start("Jan 4")

        show(suggestion = "Jan 4").performTextInput("Squat day")

        assertEquals("Squat day", draft.state.value?.text)
    }

    @Test
    fun `typing goes on after a name that the user has typed`() {
        draft.start("Jan 4")
        draft.change("Squat")

        // Such as after the phone was turned
        show(suggestion = "Jan 4").performTextInput(" day")

        assertEquals("Squat day", draft.state.value?.text)
    }

    @Test
    fun `typing goes on after the name that a Routine has already`() {
        draft.start("Squat")

        show(suggestion = null).performTextInput(" day")

        assertEquals("Squat day", draft.state.value?.text)
    }

    @Test
    fun `the field takes no key from Save on, until the name could not be saved`() {
        draft.start("Squat")
        val field = show(suggestion = null)

        draft.startSaving()
        field.performTextInput(" day")
        field.assertTextEquals("Name", "Squat")

        draft.markNotSaved()
        field.performTextInput(" day")
        field.assertTextEquals("Name", "Squat day")
        assertEquals(RoutineNameState("Squat day"), draft.state.value)
    }

    /** Returns the field, which has the focus then. */
    private fun show(suggestion: String?): SemanticsNodeInteraction {
        app.runOnUiThread {
            app.activity.setContent {
                RoutineNameSheet(draft, "Name", "Save", onSave = { }, suggestion = suggestion)
            }
        }
        app.waitUntilExactlyOneExists(hasSetTextAction(), WAIT_LIMIT)
        app.waitForIdle()
        return app.onNode(hasSetTextAction()).assertIsFocused()
    }
}
