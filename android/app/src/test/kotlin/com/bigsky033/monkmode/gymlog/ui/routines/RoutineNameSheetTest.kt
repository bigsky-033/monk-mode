package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.activity.ComponentDialog
import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class RoutineNameSheetTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val draft = RoutineNameDraft(SavedStateHandle())
    private val savedAs = mutableListOf<String>()
    private val closeButton by lazy {
        hasContentDescription(app.activity.getString(R.string.close))
    }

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

    @Test
    fun `the sheet stays until the answer, and then it closes and tells it`() {
        draft.start("Squat day")
        show(suggestion = null)

        draft.startSaving()
        app.onNode(closeButton).assertIsNotEnabled()
        goBack()
        app.mainClock.advanceTimeBy(1_000)
        app.onNode(closeButton).assertIsDisplayed()

        draft.markSaved("1")
        app.waitUntilDoesNotExist(closeButton, WAIT_LIMIT)
        assertEquals(listOf("1"), savedAs)
    }

    @Test
    fun `a name that could not be saved can be thrown away`() {
        listOf({ app.onNode(closeButton).performClick() }, ::goBack).forEach { close ->
            draft.start("Squat day")
            show(suggestion = null)

            draft.startSaving()
            app.waitForIdle()
            draft.markNotSaved()
            app.onNode(closeButton).assertIsEnabled()
            close()

            app.waitUntilDoesNotExist(closeButton, WAIT_LIMIT)
            assertNull(draft.state.value)
        }
        assertEquals(emptyList(), savedAs)
    }

    @Test
    fun `a sheet that moves out when Save comes still tells the answer`() {
        closeAndSaveAtOnce()

        draft.markSaved("1")

        app.waitUntil(WAIT_LIMIT) { savedAs == listOf("1") }
        assertNull(draft.state.value)
    }

    @Test
    fun `a sheet that moves out when Save comes does not stay behind when it fails`() {
        closeAndSaveAtOnce()

        draft.markNotSaved()

        assertNull(draft.state.value)
        app.waitUntilDoesNotExist(closeButton, WAIT_LIMIT)
        assertEquals(emptyList(), savedAs)
    }

    /** Such as with the Done key, while the sheet still moves out. */
    private fun closeAndSaveAtOnce() {
        draft.start("Squat day")
        show(suggestion = null)
        app.mainClock.autoAdvance = false
        app.onNode(closeButton).performClick()
        app.mainClock.advanceTimeByFrame()
        assertEquals("Squat day", draft.startSaving())
        app.mainClock.autoAdvance = true
        app.waitForIdle()
    }

    private fun goBack() = app.runOnUiThread {
        val sheet = ShadowDialog.getLatestDialog() as ComponentDialog
        sheet.onBackPressedDispatcher.onBackPressed()
    }

    /** Returns the field, which has the focus then. */
    private fun show(suggestion: String?): SemanticsNodeInteraction {
        app.runOnUiThread {
            app.activity.setContent {
                RoutineNameSheet(draft, "Name", "Save", { }, suggestion, onSaved = savedAs::add)
            }
        }
        app.waitUntilExactlyOneExists(hasSetTextAction(), WAIT_LIMIT)
        app.waitForIdle()
        return app.onNode(hasSetTextAction()).assertIsFocused()
    }
}
