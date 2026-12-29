package com.bigsky033.monkmode.gymlog.ui.exercises

import android.os.Bundle
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Android can end the app while it is in the background, and later start it again with what it saved. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class ExercisesRestoreTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    @Test
    fun `keeps the search`() {
        openExercises()
        search("Leg Press")
        waitFor("+ Create exercise “Leg Press”")

        endAndRestart()

        app.onNode(hasSetTextAction() and hasText("Leg Press")).assertExists()
        waitFor("+ Create exercise “Leg Press”")
    }

    @Test
    fun `keeps what was entered for a new Exercise`() {
        openExercises()
        search("Leg")
        waitFor("+ Create exercise “Leg”")
        app.onNodeWithText("+ Create exercise “Leg”").performClick()
        app.onNode(hasSetTextAction() and hasText("Name")).performTextReplacement("Leg Press")
        app.onNodeWithText("lb").performClick()

        endAndRestart()

        app.onNodeWithText("lb").assertIsSelected()
        app.onNode(hasSetTextAction() and hasText("Name")).assert(hasText("Leg Press"))
        app.onNodeWithText("Time").performClick()

        endAndRestart()

        app.onNodeWithText("Time").assertIsSelected()
        app.onNodeWithText("Create").performClick()
        waitFor("Leg Press")
    }

    private fun openExercises() {
        activity.setup()
        app.onNode(hasText("Exercises") and isSelectable()).performClick()
    }

    /** A new Activity from the saved state alone. The ViewModels of the old one are gone. */
    private fun endAndRestart() {
        app.waitForIdle()
        val saved = Bundle()
        activity.pause().stop().saveInstanceState(saved).destroy()
        activity = Robolectric.buildActivity(MainActivity::class.java).setup(saved)
        app.waitForIdle()
    }

    private fun search(name: String) = app.onNode(hasSetTextAction()).performTextReplacement(name)

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)
}
